package com.betermux.features

import com.termux.shared.termux.TermuxConstants
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight, read-only summary of a git working tree for drawer status pills.
 */
data class GitStatusSummary(
    val branch: String,
    val isDetachedHead: Boolean,
    val stagedCount: Int,
    val modifiedCount: Int,
    val untrackedCount: Int,
    val repoRootPath: String
) {
    val totalDirtyCount: Int get() = stagedCount + modifiedCount + untrackedCount
    val isClean: Boolean get() = totalDirtyCount == 0
}

/**
 * Non-blocking, shell-free helper for querying git branch/status and bounded diffs.
 * Uses [ProcessBuilder] argument lists with concurrent stdout/stderr draining and a
 * strict timeout so slow or missing git binaries never block or throw.
 */
object GitStatusManager {

    private const val STATUS_TIMEOUT_MS = 2_000L
    private const val CACHE_TTL_MS = 10_000L
    private const val DEFAULT_DIFF_MAX_BYTES = 256 * 1024
    private const val MAX_REV_PARSE_BYTES = 4 * 1024
    private const val MAX_STATUS_BYTES = 64 * 1024
    private const val READER_JOIN_TIMEOUT_MS = 500L

    private const val STAGED_HEADER = "=== Staged ===\n"
    private const val UNSTAGED_HEADER = "\n\n=== Unstaged ===\n"
    private val STAGED_HEADER_BYTES = STAGED_HEADER.toByteArray(Charsets.UTF_8).size
    private val UNSTAGED_HEADER_BYTES = UNSTAGED_HEADER.toByteArray(Charsets.UTF_8).size

    private data class CacheEntry(
        val summary: GitStatusSummary?,
        val timestampMs: Long
    )

    private data class CommandResult(
        val exitCode: Int,
        val bytes: ByteArray,
        val truncated: Boolean
    ) {
        val stdout: String get() = String(bytes, Charsets.UTF_8)
    }

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun getStatus(
        dirPath: String,
        forceRefresh: Boolean = false
    ): GitStatusSummary? = withContext(Dispatchers.IO) {
        try {
            if (dirPath.isBlank()) return@withContext null
            val dir = File(dirPath)
            if (!dir.exists() || !dir.isDirectory) {
                cache.remove(dirPath)
                cache.remove(dir.absolutePath)
                return@withContext null
            }

            val absPath = dir.absolutePath
            if (absPath.startsWith("-")) return@withContext null

            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                val cached = cache[absPath]
                if (cached != null && now - cached.timestampMs in 0L until CACHE_TTL_MS) {
                    return@withContext cached.summary
                }
            }

            val abbrevResult = runGit(
                args = listOf("-C", absPath, "rev-parse", "--abbrev-ref", "HEAD"),
                maxBytes = MAX_REV_PARSE_BYTES
            )
            if (abbrevResult == null || abbrevResult.exitCode != 0) {
                cache[absPath] = CacheEntry(summary = null, timestampMs = now)
                return@withContext null
            }

            val rawAbbrev = abbrevResult.stdout
            val shortHashOut = if (rawAbbrev.trim() == "HEAD") {
                val shortResult = runGit(
                    args = listOf("-C", absPath, "rev-parse", "--short", "HEAD"),
                    maxBytes = MAX_REV_PARSE_BYTES
                )
                if (shortResult != null && shortResult.exitCode == 0) shortResult.stdout else null
            } else {
                null
            }

            val branchInfo = resolveBranchLabel(rawAbbrev, shortHashOut)
            if (branchInfo == null) {
                cache[absPath] = CacheEntry(summary = null, timestampMs = now)
                return@withContext null
            }

            val statusResult = runGit(
                args = listOf("-C", absPath, "status", "--porcelain"),
                maxBytes = MAX_STATUS_BYTES
            )
            if (statusResult == null || statusResult.exitCode != 0) {
                cache[absPath] = CacheEntry(summary = null, timestampMs = now)
                return@withContext null
            }

            val topLevelResult = runGit(
                args = listOf("-C", absPath, "rev-parse", "--show-toplevel"),
                maxBytes = MAX_REV_PARSE_BYTES
            )
            val repoRoot = topLevelResult
                ?.takeIf { it.exitCode == 0 }
                ?.stdout
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: absPath

            val (staged, modified, untracked) = parsePorcelainStatus(statusResult.stdout)
            val summary = GitStatusSummary(
                branch = branchInfo.first,
                isDetachedHead = branchInfo.second,
                stagedCount = staged,
                modifiedCount = modified,
                untrackedCount = untracked,
                repoRootPath = repoRoot
            )
            cache[absPath] = CacheEntry(summary = summary, timestampMs = now)
            summary
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun loadDiff(
        dirPath: String,
        maxBytes: Int = DEFAULT_DIFF_MAX_BYTES
    ): String? = withContext(Dispatchers.IO) {
        try {
            if (dirPath.isBlank()) return@withContext null
            val dir = File(dirPath)
            if (!dir.exists() || !dir.isDirectory) return@withContext null

            val absPath = dir.absolutePath
            if (absPath.startsWith("-")) return@withContext null

            val safeMax = maxBytes.coerceAtLeast(0)
            val stagedResult = runGit(
                args = listOf(
                    "--no-pager", "-C", absPath, "diff", "--staged", "--no-color", "--no-ext-diff"
                ),
                maxBytes = safeMax
            ) ?: return@withContext null
            if (stagedResult.exitCode != 0) return@withContext null

            val stagedText = stagedResult.stdout
            if (stagedResult.truncated) {
                return@withContext stagedText + truncationNotice(safeMax)
            }

            val hasStaged = stagedResult.bytes.isNotEmpty()
            val remainingForUnstaged = if (hasStaged) {
                (safeMax - STAGED_HEADER_BYTES - stagedResult.bytes.size - UNSTAGED_HEADER_BYTES)
                    .coerceAtLeast(0)
            } else {
                safeMax
            }

            val unstagedResult = runGit(
                args = listOf(
                    "--no-pager", "-C", absPath, "diff", "--no-color", "--no-ext-diff"
                ),
                maxBytes = remainingForUnstaged
            ) ?: return@withContext null
            if (unstagedResult.exitCode != 0) return@withContext null

            val hasUnstaged = unstagedResult.bytes.isNotEmpty() || unstagedResult.truncated
            val unstagedText = unstagedResult.stdout

            when {
                !hasStaged && !hasUnstaged -> ""
                hasStaged && !hasUnstaged -> stagedText
                !hasStaged && hasUnstaged -> {
                    if (unstagedResult.truncated) unstagedText + truncationNotice(safeMax) else unstagedText
                }
                else -> {
                    val combined = if (unstagedText.isNotEmpty()) {
                        STAGED_HEADER + stagedText + UNSTAGED_HEADER + unstagedText
                    } else {
                        STAGED_HEADER + stagedText
                    }
                    if (unstagedResult.truncated) combined + truncationNotice(safeMax) else combined
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    @JvmStatic
    fun loadDiffAsync(
        dirPath: String,
        maxBytes: Int = 256 * 1024,
        onResult: java.util.function.Consumer<String?>
    ) {
        val thread = Thread({
            val result = kotlinx.coroutines.runBlocking { loadDiff(dirPath, maxBytes) }
            onResult.accept(result)
        }, "betermux-git-diff")
        thread.isDaemon = true
        thread.start()
    }

    fun clearCache(dirPath: String? = null) {
        if (dirPath == null) {
            cache.clear()
        } else {
            cache.remove(dirPath)
            runCatching { File(dirPath).absolutePath }.getOrNull()?.let { cache.remove(it) }
        }
    }

    /**
     * Parses `git status --porcelain` (v1) output into `(stagedCount, modifiedCount, untrackedCount)`.
     * Must be called with un-trimmed stdout so leading spaces on worktree-only changes are preserved.
     */
    internal fun parsePorcelainStatus(output: String): Triple<Int, Int, Int> {
        var staged = 0
        var modified = 0
        var untracked = 0
        for (line in output.lineSequence()) {
            if (line.length < 2) continue
            val x = line[0]
            val y = line[1]
            when {
                x == '?' && y == '?' -> untracked++
                x == '!' && y == '!' -> Unit
                else -> {
                    if (x != ' ' && x != '?' && x != '!') staged++
                    if (y != ' ' && y != '?' && y != '!') modified++
                }
            }
        }
        return Triple(staged, modified, untracked)
    }

    /**
     * Resolves `(branchOrShortHash, isDetachedHead)` from `rev-parse --abbrev-ref HEAD`
     * and optional `rev-parse --short HEAD` outputs.
     */
    internal fun resolveBranchLabel(
        abbrevOut: String?,
        shortHashOut: String?
    ): Pair<String, Boolean>? {
        val abbrev = abbrevOut?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        if (abbrev == "HEAD") {
            val shortHash = shortHashOut?.lineSequence()?.firstOrNull()?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: return null
            return shortHash to true
        }
        return abbrev to false
    }

    private fun resolveGitExecutable(): Pair<String, Boolean> {
        val termuxGit = File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, "git")
        return if (termuxGit.isFile && termuxGit.canExecute()) {
            termuxGit.absolutePath to true
        } else {
            "git" to false
        }
    }

    private fun truncationNotice(maxBytes: Int): String =
        "\n\n... (diff truncated at $maxBytes bytes)"

    private fun runGit(
        args: List<String>,
        maxBytes: Int,
        timeoutMs: Long = STATUS_TIMEOUT_MS
    ): CommandResult? {
        val (executable, usingTermuxGit) = resolveGitExecutable()
        val command = ArrayList<String>(args.size + 1).apply {
            add(executable)
            addAll(args)
        }

        val pb = ProcessBuilder(command)
        if (usingTermuxGit) {
            val env = pb.environment()
            if (env["HOME"].isNullOrBlank() && File(TermuxConstants.TERMUX_HOME_DIR_PATH).isDirectory) {
                env["HOME"] = TermuxConstants.TERMUX_HOME_DIR_PATH
            }
            env["PREFIX"] = TermuxConstants.TERMUX_PREFIX_DIR_PATH
            env["TMPDIR"] = TermuxConstants.TERMUX_TMP_PREFIX_DIR_PATH
            env["LD_LIBRARY_PATH"] = TermuxConstants.TERMUX_LIB_PREFIX_DIR_PATH
            val currentPath = env["PATH"]
            env["PATH"] = if (currentPath.isNullOrBlank()) {
                TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH
            } else {
                "${TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH}:$currentPath"
            }
        }

        var process: Process? = null
        var stdoutThread: Thread? = null
        var stderrThread: Thread? = null
        return try {
            val started = pb.start()
            process = started
            runCatching { started.outputStream.close() }

            val stdoutRef = AtomicReference(ByteArray(0) to false)
            stdoutThread = Thread({
                try {
                    started.inputStream.use { input ->
                        stdoutRef.set(readStreamBounded(input, maxBytes))
                    }
                } catch (_: Exception) {
                    // Process destroyed/timed out while reading.
                }
            }, "betermux-git-stdout").apply {
                isDaemon = true
                start()
            }

            stderrThread = Thread({
                try {
                    started.errorStream.use { input ->
                        drainStream(input)
                    }
                } catch (_: Exception) {
                    // Best-effort drain.
                }
            }, "betermux-git-stderr").apply {
                isDaemon = true
                start()
            }

            val finished = started.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                started.destroyForcibly()
                runCatching { started.inputStream.close() }
                runCatching { started.errorStream.close() }
                joinQuietly(stdoutThread)
                joinQuietly(stderrThread)
                return null
            }

            joinQuietly(stdoutThread)
            joinQuietly(stderrThread)

            val (bytes, truncated) = stdoutRef.get()
            CommandResult(
                exitCode = started.exitValue(),
                bytes = bytes,
                truncated = truncated
            )
        } catch (_: InterruptedException) {
            process?.destroyForcibly()
            Thread.currentThread().interrupt()
            null
        } catch (_: IOException) {
            null
        } finally {
            val proc = process
            if (proc != null && proc.isAlive) {
                proc.destroyForcibly()
                runCatching { proc.inputStream.close() }
                runCatching { proc.errorStream.close() }
            }
            stdoutThread?.let { if (it.isAlive) joinQuietly(it) }
            stderrThread?.let { if (it.isAlive) joinQuietly(it) }
        }
    }

    private fun readStreamBounded(
        input: InputStream,
        maxBytes: Int
    ): Pair<ByteArray, Boolean> {
        val safeMax = maxBytes.coerceAtLeast(0)
        val baos = ByteArrayOutputStream(minOf(safeMax, 4096))
        val buf = ByteArray(4096)
        var truncated = false
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            if (read == 0) continue
            val remaining = safeMax - baos.size()
            if (remaining > 0) {
                val toWrite = minOf(read, remaining)
                baos.write(buf, 0, toWrite)
                if (read > toWrite) {
                    truncated = true
                }
            } else {
                truncated = true
            }
        }
        return baos.toByteArray() to truncated
    }

    private fun drainStream(input: InputStream) {
        val buf = ByteArray(4096)
        while (input.read(buf) != -1) {
            // Discard stderr bytes to prevent pipe deadlock.
        }
    }

    private fun joinQuietly(thread: Thread) {
        try {
            thread.join(READER_JOIN_TIMEOUT_MS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}
