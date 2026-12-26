package com.betermux.features

import android.content.Context
import android.net.Uri
import com.termux.shared.termux.TermuxConstants
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Safe backup and restore helpers for BeTermux.
 *
 * Guarantees:
 * - Output/input streams are validated before spawning `tar` so processes are never leaked.
 * - Both stdout and stderr are drained concurrently into bounded buffers before `waitFor()`.
 * - Temp restore files are always deleted in `finally`.
 * - Restore archives are inspected with Commons Compress before extraction to reject path
 *   traversal, drive prefixes, null bytes, and unsafe symlinks/hardlinks, and to detect
 *   `home`-only vs `home + usr` layout safely.
 * - Active `tar` processes are tracked for clean cancellation and destroyed in `finally`.
 */
object BackupRestoreManager {
    const val DEFAULT_MAX_OUTPUT_BYTES = 64 * 1024
    private const val COPY_BUFFER_BYTES = 16 * 1024
    private const val READER_JOIN_TIMEOUT_MS = 5_000L
    private const val RESTORE_TEMP_FILENAME = "restore_tmp.tar.gz"
    private val FULL_ARCHIVE_ROOTS = setOf("home", "usr")

    enum class ArchiveLayout {
        HOME_ONLY,
        HOME_AND_USR,
    }

    data class ArchiveInspection(
        val layout: ArchiveLayout,
        val entryCount: Int,
    )

    sealed class InspectionResult {
        data class Safe(val inspection: ArchiveInspection) : InspectionResult()
        data class Unsafe(val reason: String) : InspectionResult()
    }

    sealed class LinkCheckResult {
        data class Valid(val resolvedTopLevel: String?, val resolvedEmpty: Boolean) : LinkCheckResult()
        data class Invalid(val reason: String) : LinkCheckResult()
    }

    data class ProcessResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
    )

    /** Tracks an active backup/restore operation and destroys its `tar` process on cancel. */
    class OperationHandle {
        val cancelled = AtomicBoolean(false)

        @Volatile
        private var activeProcess: Process? = null

        fun attachProcess(process: Process) {
            activeProcess = process
            if (cancelled.get()) {
                destroyQuietly(process)
            }
        }

        fun clearProcess(process: Process) {
            if (activeProcess === process) {
                activeProcess = null
            }
        }

        fun cancel() {
            cancelled.set(true)
            activeProcess?.let { destroyQuietly(it) }
        }
    }

    fun getTarBinary(): String? {
        val termuxTar = File(TermuxConstants.TERMUX_PREFIX_DIR_PATH, "bin/tar")
        if (termuxTar.exists() && termuxTar.canExecute()) return termuxTar.absolutePath
        val systemTar = File("/system/bin/tar")
        if (systemTar.exists() && systemTar.canExecute()) return systemTar.absolutePath
        return null
    }

    fun runBackup(
        context: Context,
        uri: Uri,
        full: Boolean,
        handle: OperationHandle? = null,
    ): String? {
        if (handle?.cancelled?.get() == true) return "Backup cancelled"

        val tar = getTarBinary() ?: return "tar binary not found"

        val outputStream = try {
            context.contentResolver.openOutputStream(uri)
        } catch (e: Exception) {
            return e.message?.takeIf { it.isNotBlank() } ?: "Could not open output"
        } ?: return "Could not open output"

        val cmd = if (full) {
            arrayOf(
                tar, "-zcf", "-",
                "-C", TermuxConstants.TERMUX_FILES_DIR_PATH, "./home", "./usr",
            )
        } else {
            arrayOf(
                tar, "-zcf", "-",
                "-C", TermuxConstants.TERMUX_HOME_DIR_PATH, ".",
            )
        }

        var process: Process? = null
        return try {
            outputStream.use { out ->
                if (handle?.cancelled?.get() == true) return "Backup cancelled"
                val started = ProcessBuilder(*cmd).start()
                process = started
                handle?.attachProcess(started)

                var copyError: Exception? = null
                val result = drainProcessOutput(started) { stdout ->
                    try {
                        copyStream(stdout, out, handle?.cancelled)
                        if (handle?.cancelled?.get() == true || Thread.currentThread().isInterrupted) {
                            destroyQuietly(started)
                        }
                    } catch (e: Exception) {
                        copyError = e
                        destroyQuietly(started)
                    }
                }

                if (handle?.cancelled?.get() == true) return "Backup cancelled"
                copyError?.let { err ->
                    val detail = err.message?.takeIf { it.isNotBlank() } ?: "Failed to write backup data"
                    return if (result.stderr.isNotBlank()) "$detail (${result.stderr.trim()})" else detail
                }
                if (result.exitCode != 0) {
                    formatTarFailure("Backup", result.exitCode, result.stderr, result.stdout)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            if (handle?.cancelled?.get() == true) {
                "Backup cancelled"
            } else {
                e.message?.takeIf { it.isNotBlank() } ?: "Backup failed"
            }
        } finally {
            process?.let { p ->
                handle?.clearProcess(p)
                destroyQuietly(p)
            }
        }
    }

    fun runRestore(
        context: Context,
        fileUri: Uri,
        requestedFull: Boolean,
        handle: OperationHandle? = null,
    ): String? {
        if (handle?.cancelled?.get() == true) return "Restore cancelled"

        val tar = getTarBinary() ?: return "tar binary not found"
        val tempFile: File? = if (fileUri.scheme == "content") {
            File(context.cacheDir, RESTORE_TEMP_FILENAME)
        } else {
            null
        }

        var process: Process? = null
        return try {
            val archiveFile = if (tempFile != null) {
                val input = context.contentResolver.openInputStream(fileUri)
                    ?: return "Could not open input"
                input.use { src ->
                    FileOutputStream(tempFile).use { dst ->
                        copyStream(src, dst, handle?.cancelled)
                    }
                }
                if (handle?.cancelled?.get() == true) return "Restore cancelled"
                tempFile
            } else {
                val path = fileUri.path ?: return "Invalid path"
                File(path)
            }

            if (!archiveFile.isFile) {
                return "Backup file does not exist or is not a regular file"
            }

            val inspection = when (val check = inspectBackupArchive(archiveFile, handle?.cancelled)) {
                is InspectionResult.Safe -> check.inspection
                is InspectionResult.Unsafe -> return check.reason
            }

            if (handle?.cancelled?.get() == true) return "Restore cancelled"

            // Auto-detected layout determines the safe extraction root so neither `~` nor `files/`
            // is corrupted if the user selected the wrong backup type in the confirmation dialog.
            val targetDir = resolveTargetDir(
                layout = inspection.layout,
                homeDirPath = TermuxConstants.TERMUX_HOME_DIR_PATH,
                filesDirPath = TermuxConstants.TERMUX_FILES_DIR_PATH,
            )

            // Guard against unused-parameter warning while documenting caller preference.
            @Suppress("UNUSED_EXPRESSION")
            requestedFull

            val started = ProcessBuilder(
                tar, "-zxf", archiveFile.absolutePath,
                "-C", targetDir,
            ).start()
            process = started
            handle?.attachProcess(started)

            val result = drainProcessOutput(started)

            if (handle?.cancelled?.get() == true) return "Restore cancelled"
            if (result.exitCode != 0) {
                formatTarFailure("Restore", result.exitCode, result.stderr, result.stdout)
            } else {
                null
            }
        } catch (e: Exception) {
            if (handle?.cancelled?.get() == true) {
                "Restore cancelled"
            } else {
                e.message?.takeIf { it.isNotBlank() } ?: "Restore failed"
            }
        } finally {
            process?.let { p ->
                handle?.clearProcess(p)
                destroyQuietly(p)
            }
            if (tempFile != null && tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    /**
     * Inspects a `.tar.gz` backup archive before extraction.
     * Rejects path traversal, leading slashes, Windows drive prefixes, null bytes,
     * and symlinks/hardlinks that are absolute or escape the archive root (`home`/`usr`).
     */
    fun inspectBackupArchive(
        archiveFile: File,
        cancelled: AtomicBoolean? = null,
    ): InspectionResult {
        if (!archiveFile.isFile) {
            return InspectionResult.Unsafe("Backup file not found")
        }

        return try {
            val topLevels = mutableSetOf<String>()
            val rootBoundaryLinks = mutableListOf<String>()
            var entryCount = 0

            BufferedInputStream(FileInputStream(archiveFile)).use { buffered ->
                GzipCompressorInputStream(buffered).use { gzip ->
                    TarArchiveInputStream(gzip).use { tarIn ->
                        var entry = tarIn.nextEntry
                        while (entry != null) {
                            if (cancelled?.get() == true) {
                                return InspectionResult.Unsafe("Restore cancelled")
                            }

                            entryCount++
                            val name = entry.name ?: return InspectionResult.Unsafe("Archive contains an unnamed entry")
                            val segments = normalizeEntrySegments(name)
                                ?: return InspectionResult.Unsafe("Unsafe path in archive: ${sanitizeForMessage(name)}")

                            if (segments.isEmpty()) {
                                if (!entry.isDirectory) {
                                    return InspectionResult.Unsafe("Unsafe root entry in archive: ${sanitizeForMessage(name)}")
                                }
                            } else {
                                topLevels.add(segments.first())
                            }

                            if (entry.isSymbolicLink || entry.isLink) {
                                val linkTarget = entry.linkName ?: ""
                                when (val linkCheck = checkLinkTarget(name, linkTarget, isHardLink = entry.isLink)) {
                                    is LinkCheckResult.Invalid -> return InspectionResult.Unsafe(linkCheck.reason)
                                    is LinkCheckResult.Valid -> {
                                        if (linkCheck.resolvedEmpty ||
                                            linkCheck.resolvedTopLevel !in FULL_ARCHIVE_ROOTS
                                        ) {
                                            rootBoundaryLinks.add(
                                                "${sanitizeForMessage(name)} -> ${sanitizeForMessage(linkTarget)}"
                                            )
                                        }
                                    }
                                }
                            }

                            entry = tarIn.nextEntry
                        }
                    }
                }
            }

            if (entryCount == 0) {
                return InspectionResult.Unsafe("Backup archive is empty")
            }

            val layout = detectLayout(topLevels)
            if (layout == ArchiveLayout.HOME_AND_USR && rootBoundaryLinks.isNotEmpty()) {
                return InspectionResult.Unsafe(
                    "Unsafe link escaping home/usr in archive: ${rootBoundaryLinks.first()}"
                )
            }

            InspectionResult.Safe(ArchiveInspection(layout = layout, entryCount = entryCount))
        } catch (e: IOException) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
            InspectionResult.Unsafe("Invalid or corrupt backup archive: $detail")
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
            InspectionResult.Unsafe("Failed to inspect backup archive: $detail")
        }
    }

    /**
     * Validates an archive entry name and returns its normalized path segments
     * (empty list for `.` / `./`), or `null` if the path is unsafe.
     */
    fun normalizeEntrySegments(rawName: String): List<String>? {
        if (rawName.isBlank()) return null
        if (rawName.indexOf('\u0000') >= 0) return null
        if (rawName.startsWith('/') || rawName.startsWith('\\')) return null
        if (hasWindowsDrivePrefix(rawName)) return null

        val parts = rawName.split('/', '\\')
        val normalized = ArrayList<String>(parts.size)
        for (part in parts) {
            if (part.isEmpty() || part == ".") continue
            if (part == "..") return null
            normalized.add(part)
        }
        return normalized
    }

    /**
     * Validates a symlink or hardlink target inside an archive.
     * - Hardlinks are resolved relative to the archive root.
     * - Symlinks are resolved relative to the entry's parent directory.
     */
    fun checkLinkTarget(
        entryName: String,
        linkTarget: String,
        isHardLink: Boolean,
    ): LinkCheckResult {
        val safeEntry = sanitizeForMessage(entryName)
        val safeTarget = sanitizeForMessage(linkTarget)

        if (linkTarget.isBlank()) {
            return LinkCheckResult.Invalid("Empty link target in archive: $safeEntry")
        }
        if (linkTarget.indexOf('\u0000') >= 0) {
            return LinkCheckResult.Invalid("Null byte in link target: $safeEntry")
        }
        if (linkTarget.startsWith('/') || linkTarget.startsWith('\\')) {
            return LinkCheckResult.Invalid("Absolute link target rejected: $safeEntry -> $safeTarget")
        }
        if (hasWindowsDrivePrefix(linkTarget)) {
            return LinkCheckResult.Invalid("Drive-prefixed link target rejected: $safeEntry -> $safeTarget")
        }

        val entrySegments = normalizeEntrySegments(entryName)
            ?: return LinkCheckResult.Invalid("Unsafe link entry path: $safeEntry")

        val stack = ArrayDeque<String>()
        if (!isHardLink && entrySegments.size > 1) {
            for (i in 0 until entrySegments.size - 1) {
                stack.addLast(entrySegments[i])
            }
        }

        for (part in linkTarget.split('/', '\\')) {
            if (part.isEmpty() || part == ".") continue
            if (part == "..") {
                if (stack.isEmpty()) {
                    return LinkCheckResult.Invalid(
                        "Link escapes archive root: $safeEntry -> $safeTarget"
                    )
                }
                stack.removeLast()
            } else {
                stack.addLast(part)
            }
        }

        return LinkCheckResult.Valid(
            resolvedTopLevel = stack.firstOrNull(),
            resolvedEmpty = stack.isEmpty(),
        )
    }

    fun detectLayout(topLevelSegments: Set<String>): ArchiveLayout {
        return if (
            topLevelSegments.contains("home") &&
            topLevelSegments.contains("usr") &&
            topLevelSegments.all { it in FULL_ARCHIVE_ROOTS }
        ) {
            ArchiveLayout.HOME_AND_USR
        } else {
            ArchiveLayout.HOME_ONLY
        }
    }

    fun resolveTargetDir(
        layout: ArchiveLayout,
        homeDirPath: String,
        filesDirPath: String,
    ): String = when (layout) {
        ArchiveLayout.HOME_AND_USR -> filesDirPath
        ArchiveLayout.HOME_ONLY -> homeDirPath
    }

    /**
     * Drains stdout and stderr concurrently before waiting for process exit.
     * Both streams are always closed and capped in memory while discarding overflow bytes
     * until EOF so the child process can never deadlock on a full 64 KB pipe.
     */
    fun drainProcessOutput(
        process: Process,
        maxBytesPerStream: Int = DEFAULT_MAX_OUTPUT_BYTES,
        consumeStdout: ((InputStream) -> Unit)? = null,
    ): ProcessResult {
        closeQuietly(process.outputStream)

        var stderrText = ""
        val stderrThread = Thread({
            try {
                process.errorStream.use { err ->
                    stderrText = readStreamBounded(err, maxBytesPerStream)
                }
            } catch (_: Exception) {
                // Keep exit handling intact if stream closes abruptly on destroy/cancel.
            }
        }, "betermux-tar-stderr").apply {
            isDaemon = true
            start()
        }

        var stdoutText = ""
        try {
            process.inputStream.use { out ->
                if (consumeStdout != null) {
                    consumeStdout(out)
                } else {
                    stdoutText = readStreamBounded(out, maxBytesPerStream)
                }
            }
        } finally {
            try {
                stderrThread.join(READER_JOIN_TIMEOUT_MS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            if (stderrThread.isAlive) {
                closeQuietly(process.errorStream)
                destroyQuietly(process)
                try {
                    stderrThread.join(READER_JOIN_TIMEOUT_MS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
        }

        val exitCode = process.waitFor()
        return ProcessResult(
            exitCode = exitCode,
            stdout = stdoutText,
            stderr = stderrText,
        )
    }

    /**
     * Reads UTF-8 text up to [maxBytes], continuing to drain and discard any remaining bytes
     * until EOF so pipe writers cannot block.
     */
    fun readStreamBounded(
        input: InputStream,
        maxBytes: Int = DEFAULT_MAX_OUTPUT_BYTES,
    ): String {
        val safeMax = maxBytes.coerceAtLeast(0)
        val baos = ByteArrayOutputStream(minOf(safeMax, 4096))
        val buf = ByteArray(4096)
        while (true) {
            val read = input.read(buf)
            if (read < 0) break
            val remaining = safeMax - baos.size()
            if (remaining > 0) {
                baos.write(buf, 0, minOf(read, remaining))
            }
        }
        return baos.toString(Charsets.UTF_8.name())
    }

    fun formatTarFailure(
        action: String,
        exitCode: Int,
        stderr: String,
        stdout: String = "",
    ): String {
        val detail = stderr.trim().ifEmpty { stdout.trim() }
        return if (detail.isNotEmpty()) {
            detail
        } else {
            "$action failed (tar exited with code $exitCode)"
        }
    }

    private fun copyStream(
        input: InputStream,
        output: java.io.OutputStream,
        cancelled: AtomicBoolean?,
    ) {
        val buf = ByteArray(COPY_BUFFER_BYTES)
        while (true) {
            if (cancelled?.get() == true || Thread.currentThread().isInterrupted) {
                return
            }
            val read = input.read(buf)
            if (read < 0) break
            output.write(buf, 0, read)
        }
        output.flush()
    }

    private fun hasWindowsDrivePrefix(path: String): Boolean {
        return path.length >= 2 &&
            path[0].isLetter() &&
            path[1] == ':' &&
            (path.length == 2 || path[2] == '/' || path[2] == '\\')
    }

    private fun sanitizeForMessage(value: String): String {
        return value.replace('\u0000', '?').take(120)
    }

    private fun closeQuietly(closeable: Closeable?) {
        try {
            closeable?.close()
        } catch (_: Exception) {
        }
    }

    private fun destroyQuietly(process: Process) {
        try {
            process.destroy()
        } catch (_: Exception) {
        }
    }
}
