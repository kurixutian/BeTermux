package com.termux.app.activities.filemanager

import com.betermux.workspace.FileTreeRepository
import org.apache.commons.compress.archivers.ar.ArArchiveEntry
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.utils.IOUtils
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermission
import java.util.EnumSet

// ============================================================
// ARCHIVE UTILITIES (Phase 2c)
// ============================================================

enum class ArchiveType(val extensions: List<String>, val description: String, val creatable: Boolean = true) {
    ZIP(listOf("zip"), "ZIP Archive"),
    TAR_GZ(listOf("tar.gz", "tgz"), "Compressed TAR (gzip)"),
    TAR_XZ(listOf("tar.xz", "txz"), "Compressed TAR (xz)"),
    TAR(listOf("tar"), "TAR Archive"),
    DEB(listOf("deb"), "Debian Package", false),
    UNKNOWN(emptyList(), "Unknown", false)
}

data class ArchiveEntry(
    val name: String,
    val size: Long,
    val isDirectory: Boolean,
    val lastModified: Long,
    val permissions: String? = null
)

fun detectArchiveType(file: File): ArchiveType {
    val name = file.name.lowercase()
    return when {
        name.endsWith(".zip") -> ArchiveType.ZIP
        name.endsWith(".tar.gz") || name.endsWith(".tgz") -> ArchiveType.TAR_GZ
        name.endsWith(".tar.xz") || name.endsWith(".txz") -> ArchiveType.TAR_XZ
        name.endsWith(".tar") -> ArchiveType.TAR
        name.endsWith(".deb") -> ArchiveType.DEB
        else -> ArchiveType.UNKNOWN
    }
}

fun isArchiveFile(file: File): Boolean {
    return detectArchiveType(file) != ArchiveType.UNKNOWN
}

// List archive contents without extracting
fun listArchiveContents(file: File): List<ArchiveEntry> {
    val type = detectArchiveType(file)
    return when (type) {
        ArchiveType.ZIP -> listZipContents(file)
        ArchiveType.TAR_GZ -> listTarContents(file, true)
        ArchiveType.TAR_XZ -> listTarContents(file, true, true)
        ArchiveType.TAR -> listTarContents(file, false)
        ArchiveType.DEB -> listDebContents(file)
        else -> emptyList()
    }
}

// Extract archive to destination directory
fun extractArchive(file: File, destDir: File, onProgress: ((String, Int, Int) -> Unit)? = null): Boolean {
    val type = detectArchiveType(file)
    return when (type) {
        ArchiveType.ZIP -> extractZip(file, destDir, onProgress)
        ArchiveType.TAR_GZ -> extractTar(file, destDir, true, onProgress)
        ArchiveType.TAR_XZ -> extractTar(file, destDir, true, onProgress, true)
        ArchiveType.TAR -> extractTar(file, destDir, false, onProgress)
        ArchiveType.DEB -> extractDeb(file, destDir, onProgress)
        else -> false
    }
}

// Create archive from files
fun createArchive(files: List<File>, destFile: File, type: ArchiveType, onProgress: ((String, Int, Int) -> Unit)? = null): Boolean {
    if (!type.creatable) return false
    return when (type) {
        ArchiveType.ZIP -> createZip(files, destFile, onProgress)
        ArchiveType.TAR_GZ -> createTarGz(files, destFile, onProgress)
        ArchiveType.TAR -> createTar(files, destFile, onProgress)
        else -> false
    }
}

// ===== ZIP Implementation =====
private fun listZipContents(file: File): List<ArchiveEntry> {
    val entries = mutableListOf<ArchiveEntry>()
    try {
        java.util.zip.ZipFile(file).use { zipFile ->
            val enumeration = zipFile.entries()
            while (enumeration.hasMoreElements()) {
                val entry = enumeration.nextElement()
                entries.add(ArchiveEntry(
                    name = entry.name,
                    size = entry.size,
                    isDirectory = entry.isDirectory,
                    lastModified = entry.time,
                    permissions = null // ZIP doesn't store POSIX perms reliably
                ))
            }
        }
    } catch (e: Exception) {
        // Return empty list on error
    }
    return entries
}

// True when destFile resolves to a path inside destDirCanon (canonicalized once by the caller).
// Guards against zip/tar slip path traversal via ".." or absolute entry names.
private fun isPathInside(destDirCanon: String, destFile: File): Boolean {
    return try {
        val canon = destFile.canonicalPath
        canon == destDirCanon || canon.startsWith(destDirCanon + File.separator)
    } catch (e: Exception) {
        false
    }
}

private fun extractZip(file: File, destDir: File, onProgress: ((String, Int, Int) -> Unit)?): Boolean {
    try {
        destDir.mkdirs()
        val destDirCanon = destDir.canonicalPath
        java.util.zip.ZipFile(file).use { zipFile ->
            val entries = zipFile.entries().asSequence().toList()
            var processed = 0
            for (entry in entries) {
                val destFile = File(destDir, entry.name)
                if (!isPathInside(destDirCanon, destFile)) {
                    // Entry escapes destination directory — skip (zip/tar slip)
                    continue
                }
                if (entry.isDirectory) {
                    destFile.mkdirs()
                } else {
                    destFile.parentFile?.mkdirs()
                    zipFile.getInputStream(entry).use { input ->
                        destFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                processed++
                onProgress?.invoke(entry.name, processed, entries.size)
            }
        }
        return true
    } catch (e: Exception) {
        return false
    }
}

private fun createZip(files: List<File>, destFile: File, onProgress: ((String, Int, Int) -> Unit)?): Boolean {
    try {
        destFile.parentFile?.mkdirs()
        java.util.zip.ZipOutputStream(destFile.outputStream()).use { zipOut ->
            var processed = 0
            for (file in files) {
                addToZip(zipOut, file, file.name)
                processed++
                onProgress?.invoke(file.name, processed, files.size)
            }
        }
        return true
    } catch (e: Exception) {
        return false
    }
}

private fun addToZip(zipOut: java.util.zip.ZipOutputStream, file: File, baseName: String) {
    if (file.isDirectory) {
        val entry = java.util.zip.ZipEntry(baseName + "/")
        zipOut.putNextEntry(entry)
        zipOut.closeEntry()
        file.listFiles()?.forEach { child ->
            addToZip(zipOut, child, baseName + "/" + child.name)
        }
    } else {
        val entry = java.util.zip.ZipEntry(baseName)
        zipOut.putNextEntry(entry)
        file.inputStream().use { input ->
            input.copyTo(zipOut)
        }
        zipOut.closeEntry()
    }
}

// ===== TAR Implementation (Apache Commons Compress) =====
private fun listTarContents(file: File, compressed: Boolean, useXz: Boolean = false): List<ArchiveEntry> {
    val entries = mutableListOf<ArchiveEntry>()
    try {
        var inputStream: java.io.InputStream = file.inputStream()
        if (useXz) {
            inputStream = XZCompressorInputStream(inputStream)
        } else if (compressed) {
            inputStream = GzipCompressorInputStream(inputStream)
        }
        val tarIn = TarArchiveInputStream(inputStream)
        var entry: TarArchiveEntry? = tarIn.getNextTarEntry()
        while (entry != null) {
            val isDir = entry.isDirectory
            entries.add(ArchiveEntry(
                name = entry.name,
                size = if (isDir) 0 else entry.size,
                isDirectory = isDir,
                lastModified = entry.lastModifiedTime.toMillis(),
                permissions = entry.mode.toString(8)
            ))
            if (!isDir) {
                IOUtils.skip(tarIn, entry.size)
            }
            entry = tarIn.getNextTarEntry()
        }
        tarIn.close()
    } catch (e: Exception) {
        // Return empty list on error
    }
    return entries
}

private fun createSymlinkSafe(parentDir: File, linkFile: File, linkTarget: String) {
    try {
        parentDir.mkdirs()
        val linkPath = linkFile.toPath()
        if (Files.isSymbolicLink(linkPath) || Files.exists(linkPath, LinkOption.NOFOLLOW_LINKS)) {
            Files.delete(linkPath)
        }
        Files.createSymbolicLink(linkPath, Paths.get(linkTarget))
    } catch (_: Throwable) {
        // Symlinks may be unsupported on older Android APIs or certain filesystems
    }
}

private fun createHardLinkSafe(parentDir: File, linkFile: File, targetFile: File) {
    try {
        parentDir.mkdirs()
        val linkPath = linkFile.toPath()
        if (Files.isSymbolicLink(linkPath) || Files.exists(linkPath, LinkOption.NOFOLLOW_LINKS)) {
            Files.delete(linkPath)
        }
        Files.createLink(linkPath, targetFile.toPath())
    } catch (_: Throwable) {
        // Hardlinks may be unsupported on older Android APIs or certain filesystems
    }
}

/**
 * Extracts a tar stream directly into [destDir] entry-by-entry without buffering
 * headers in memory. Guards regular files, directories, symlinks, and hardlinks
 * against canonical path traversal outside [destDir].
 */
internal fun extractTarStreamSafe(
    inputStream: java.io.InputStream,
    destDir: File,
    compressed: Boolean = false,
    useXz: Boolean = false,
    onProgress: ((String, Int, Int) -> Unit)? = null
): Boolean {
    return try {
        if (!destDir.exists() && !destDir.mkdirs()) {
            return false
        }
        val destDirCanon = destDir.canonicalPath
        val tarStream: java.io.InputStream = when {
            useXz -> XZCompressorInputStream(inputStream)
            compressed -> GzipCompressorInputStream(inputStream)
            else -> inputStream
        }
        var hadUnsafeEntry = false
        TarArchiveInputStream(tarStream).use { tarIn ->
            var entry: TarArchiveEntry? = tarIn.getNextTarEntry()
            var processed = 0
            while (entry != null) {
                val entryName = entry.name
                val normalizedName = entryName.replace('\\', '/')
                if (entryName.contains('\u0000') || normalizedName.startsWith("/")) {
                    hadUnsafeEntry = true
                    entry = tarIn.getNextTarEntry()
                    continue
                }
                val destFile = File(destDir, normalizedName)
                if (!isPathInside(destDirCanon, destFile)) {
                    // Entry escapes destination directory — reject (tar slip)
                    hadUnsafeEntry = true
                    entry = tarIn.getNextTarEntry()
                    continue
                }
                val parentDir = destFile.parentFile ?: destDir
                if (!isPathInside(destDirCanon, parentDir)) {
                    hadUnsafeEntry = true
                    entry = tarIn.getNextTarEntry()
                    continue
                }

                when {
                    entry.isDirectory -> {
                        destFile.mkdirs()
                    }
                    entry.isSymbolicLink -> {
                        val linkName = entry.linkName ?: ""
                        val normalizedLink = linkName.replace('\\', '/')
                        val isRootEntry = try { destFile.canonicalPath == destDirCanon } catch (_: Exception) { true }
                        if (!isRootEntry &&
                            normalizedLink.isNotEmpty() &&
                            !linkName.contains('\u0000') &&
                            !normalizedLink.startsWith("/") &&
                            isPathInside(destDirCanon, File(parentDir, normalizedLink))
                        ) {
                            createSymlinkSafe(parentDir, destFile, normalizedLink)
                        } else {
                            hadUnsafeEntry = true
                            entry = tarIn.getNextTarEntry()
                            continue
                        }
                    }
                    entry.isLink -> {
                        val linkName = entry.linkName ?: ""
                        val normalizedLink = linkName.replace('\\', '/')
                        val isRootEntry = try { destFile.canonicalPath == destDirCanon } catch (_: Exception) { true }
                        val targetFile = File(destDir, normalizedLink)
                        if (!isRootEntry &&
                            normalizedLink.isNotEmpty() &&
                            !linkName.contains('\u0000') &&
                            !normalizedLink.startsWith("/") &&
                            isPathInside(destDirCanon, targetFile) &&
                            targetFile.exists() &&
                            !FileTreeRepository.isSymbolicLinkCompat(targetFile)
                        ) {
                            createHardLinkSafe(parentDir, destFile, targetFile)
                        } else {
                            hadUnsafeEntry = true
                            entry = tarIn.getNextTarEntry()
                            continue
                        }
                    }
                    entry.isFile -> {
                        val isRootEntry = try { destFile.canonicalPath == destDirCanon } catch (_: Exception) { true }
                        if (isRootEntry) {
                            entry = tarIn.getNextTarEntry()
                            continue
                        }
                        parentDir.mkdirs()
                        if (!isPathInside(destDirCanon, parentDir) || !isPathInside(destDirCanon, destFile)) {
                            hadUnsafeEntry = true
                            entry = tarIn.getNextTarEntry()
                            continue
                        }
                        if (FileTreeRepository.isSymbolicLinkCompat(destFile)) {
                            destFile.delete()
                        }
                        destFile.outputStream().use { out ->
                            IOUtils.copy(tarIn, out)
                        }
                    }
                    else -> {
                        entry = tarIn.getNextTarEntry()
                        continue
                    }
                }
                processed++
                onProgress?.invoke(entryName, processed, -1)
                entry = tarIn.getNextTarEntry()
            }
        }
        !hadUnsafeEntry
    } catch (e: Exception) {
        false
    }
}

private fun extractTar(file: File, destDir: File, compressed: Boolean, onProgress: ((String, Int, Int) -> Unit)?, useXz: Boolean = false): Boolean {
    return try {
        file.inputStream().use { fileIn ->
            extractTarStreamSafe(fileIn, destDir, compressed, useXz, onProgress)
        }
    } catch (e: Exception) {
        false
    }
}

private fun createTarGz(files: List<File>, destFile: File, onProgress: ((String, Int, Int) -> Unit)?): Boolean {
    try {
        destFile.parentFile?.mkdirs()
        val tarOut = TarArchiveOutputStream(GzipCompressorOutputStream(destFile.outputStream()))
        tarOut.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
        var processed = 0
        for (file in files) {
            addToTar(tarOut, file, file.name)
            processed++
            onProgress?.invoke(file.name, processed, files.size)
        }
        tarOut.finish()
        tarOut.close()
        return true
    } catch (e: Exception) {
        return false
    }
}

private fun createTar(files: List<File>, destFile: File, onProgress: ((String, Int, Int) -> Unit)?): Boolean {
    try {
        destFile.parentFile?.mkdirs()
        val tarOut = TarArchiveOutputStream(destFile.outputStream())
        tarOut.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
        var processed = 0
        for (file in files) {
            addToTar(tarOut, file, file.name)
            processed++
            onProgress?.invoke(file.name, processed, files.size)
        }
        tarOut.finish()
        tarOut.close()
        return true
    } catch (e: Exception) {
        return false
    }
}

private fun addToTar(tarOut: TarArchiveOutputStream, file: File, baseName: String) {
    val entry = TarArchiveEntry(file, baseName)
    if (file.isDirectory) {
        entry.mode = 493 // 0o755
    }
    tarOut.putArchiveEntry(entry)
    if (!file.isDirectory) {
        file.inputStream().use { input ->
            IOUtils.copy(input, tarOut)
        }
    }
    tarOut.closeArchiveEntry()
    if (file.isDirectory) {
        file.listFiles()?.forEach { child ->
            addToTar(tarOut, child, baseName + "/" + child.name)
        }
    }
}

// ===== DEB Implementation (Apache Commons Compress) =====
private fun listDebContents(file: File): List<ArchiveEntry> {
    val entries = mutableListOf<ArchiveEntry>()
    try {
        val arIn = ArArchiveInputStream(file.inputStream())
        var entry: ArArchiveEntry? = arIn.getNextArEntry()
        while (entry != null) {
            if (entry.name == "data.tar.gz" || entry.name == "data.tar.xz" || entry.name == "data.tar") {
                // Read the data.tar.* contents
                val dataEntries = when {
                    entry.name.endsWith(".gz") -> listTarContentsFromStream(arIn, true, false)
                    entry.name.endsWith(".xz") -> listTarContentsFromStream(arIn, true, true)
                    else -> listTarContentsFromStream(arIn, false, false)
                }
                entries.addAll(dataEntries)
                break
            }
            // Skip other entries (debian-binary, control.tar.gz)
            IOUtils.skip(arIn, entry.size)
            entry = arIn.getNextArEntry()
        }
        arIn.close()
    } catch (e: Exception) {
        // Ignore
    }
    return entries
}

private fun listTarContentsFromStream(inputStream: java.io.InputStream, compressed: Boolean, useXz: Boolean): List<ArchiveEntry> {
    val entries = mutableListOf<ArchiveEntry>()
    try {
        var tarIn: TarArchiveInputStream
        if (useXz) {
            tarIn = TarArchiveInputStream(XZCompressorInputStream(inputStream))
        } else if (compressed) {
            tarIn = TarArchiveInputStream(GzipCompressorInputStream(inputStream))
        } else {
            tarIn = TarArchiveInputStream(inputStream)
        }
        var entry: TarArchiveEntry? = tarIn.getNextTarEntry()
        while (entry != null) {
            val isDir = entry.isDirectory
            entries.add(ArchiveEntry(
                name = entry.name,
                size = if (isDir) 0 else entry.size,
                isDirectory = isDir,
                lastModified = entry.lastModifiedTime.toMillis(),
                permissions = entry.mode.toString(8)
            ))
            if (!isDir) {
                IOUtils.skip(tarIn, entry.size)
            }
            entry = tarIn.getNextTarEntry()
        }
        tarIn.close()
    } catch (e: Exception) {
        // Ignore
    }
    return entries
}

private fun extractDeb(file: File, destDir: File, onProgress: ((String, Int, Int) -> Unit)?): Boolean {
    try {
        destDir.mkdirs()
        val arIn = ArArchiveInputStream(file.inputStream())
        var entry: ArArchiveEntry? = arIn.getNextArEntry()
        while (entry != null) {
            if (entry.name == "data.tar.gz" || entry.name == "data.tar.xz" || entry.name == "data.tar") {
                val compressed = entry.name.endsWith(".gz")
                val useXz = entry.name.endsWith(".xz")
                return extractTarFromStream(arIn, destDir, compressed, useXz, onProgress)
            }
            IOUtils.skip(arIn, entry.size)
            entry = arIn.getNextArEntry()
        }
        arIn.close()
        return false
    } catch (e: Exception) {
        return false
    }
}

private fun extractTarFromStream(inputStream: java.io.InputStream, destDir: File, compressed: Boolean, useXz: Boolean, onProgress: ((String, Int, Int) -> Unit)?): Boolean {
    return extractTarStreamSafe(inputStream, destDir, compressed, useXz, onProgress)
}

// ===== Archive Dialog Helpers =====
