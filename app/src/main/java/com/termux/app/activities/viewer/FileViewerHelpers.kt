package com.termux.app.activities.viewer

import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile

/**
 * Typed file load state so unreadable files never masquerade as empty buffers
 * that could accidentally overwrite existing content on Save.
 */
internal sealed interface FileLoadState {
    data object Loading : FileLoadState
    data class Loaded(val content: String) : FileLoadState
    data class ReadError(val message: String) : FileLoadState
}

/**
 * Only a successfully loaded file may be saved back to disk.
 */
internal fun canSaveFile(loadState: FileLoadState): Boolean = loadState is FileLoadState.Loaded

/**
 * Reads [file] as UTF-8 text and returns a typed [FileLoadState] instead of
 * swallowing exceptions into an empty string.
 */
internal fun readFileLoadState(file: File): FileLoadState {
    return try {
        when {
            !file.exists() -> FileLoadState.ReadError("File not found: ${file.name}")
            file.isDirectory -> FileLoadState.ReadError("Path is a directory: ${file.name}")
            !file.canRead() -> FileLoadState.ReadError("Permission denied reading ${file.name}")
            else -> FileLoadState.Loaded(file.readText(Charsets.UTF_8))
        }
    } catch (e: SecurityException) {
        FileLoadState.ReadError("Permission denied reading ${file.name}: ${e.message ?: "access blocked"}")
    } catch (e: IOException) {
        FileLoadState.ReadError("Failed to read ${file.name}: ${e.message ?: "I/O error"}")
    } catch (e: Exception) {
        FileLoadState.ReadError("Unable to open ${file.name}: ${e.message ?: e.javaClass.simpleName}")
    }
}

/**
 * Writes [content] to [file] atomically by writing + fsyncing a temporary file in
 * the same directory and renaming it over [file]. Always deletes the temp file on failure.
 */
internal fun writeFileAtomically(file: File, content: String): Result<Unit> {
    val target = file.absoluteFile
    val parentDir = target.parentFile
        ?: return Result.failure(IOException("Cannot determine parent directory for ${target.path}"))
    if (!parentDir.exists() || !parentDir.isDirectory) {
        return Result.failure(IOException("Parent directory does not exist: ${parentDir.path}"))
    }

    val bytes = content.toByteArray(Charsets.UTF_8)
    var tempFile: File? = null
    return try {
        val prefix = ".${target.name.take(32).ifBlank { "tmp" }}."
        val tmp = File.createTempFile(prefix, ".betermux.tmp", parentDir)
        tempFile = tmp
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.flush()
            try {
                out.fd.sync()
            } catch (_: Exception) {
                // Best-effort sync; some virtual filesystems do not support fsync.
            }
        }

        val moved = moveTempOverTarget(tmp, target)
        if (!moved) {
            // Fallback direct write only when rename refuses to replace the target.
            FileOutputStream(target).use { out ->
                out.write(bytes)
                out.flush()
                try {
                    out.fd.sync()
                } catch (_: Exception) {
                }
            }
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    } finally {
        tempFile?.let { tmp ->
            if (tmp.exists()) {
                try {
                    tmp.delete()
                } catch (_: Exception) {
                }
            }
        }
    }
}

private fun moveTempOverTarget(tempFile: File, target: File): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        moveTempOverTargetNio(tempFile, target)
    } else {
        if (tempFile.renameTo(target)) {
            true
        } else {
            false
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private fun moveTempOverTargetNio(tempFile: File, target: File): Boolean {
    return try {
        Files.move(
            tempFile.toPath(),
            target.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING
        )
        true
    } catch (_: AtomicMoveNotSupportedException) {
        try {
            Files.move(
                tempFile.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
            true
        } catch (_: Exception) {
            false
        }
    } catch (_: Exception) {
        false
    }
}

/**
 * Checks whether [candidate] is equal to [root] or strictly inside [root] using a
 * trailing [File.separator] boundary so sibling prefixes (e.g. `/tmp/app2` vs `/tmp/app`)
 * do not falsely match.
 */
internal fun isWithinRootDirectory(candidate: File, root: File): Boolean {
    val candidatePath = safeCanonicalOrAbsolute(candidate)
    val rootPath = safeCanonicalOrAbsolute(root)
    return candidatePath == rootPath || candidatePath.startsWith(rootPath + File.separator)
}

private fun safeCanonicalOrAbsolute(file: File): String = try {
    file.canonicalPath
} catch (_: Exception) {
    file.absolutePath
}

// -------------------------------------------------------------------------------------------------
// Find & Replace pure-JVM helpers
// -------------------------------------------------------------------------------------------------

internal data class TextMatch(val start: Int, val end: Int)

internal fun findAllMatches(
    text: String,
    query: String,
    caseSensitive: Boolean = false
): List<TextMatch> {
    if (query.isEmpty() || text.isEmpty()) return emptyList()
    val matches = ArrayList<TextMatch>()
    var index = 0
    while (index <= text.length - query.length) {
        val found = text.indexOf(query, startIndex = index, ignoreCase = !caseSensitive)
        if (found < 0) break
        val end = found + query.length
        matches.add(TextMatch(found, end))
        index = end.coerceAtLeast(found + 1)
    }
    return matches
}

internal fun replaceMatchAt(text: String, match: TextMatch, replacement: String): String {
    val safeStart = match.start.coerceIn(0, text.length)
    val safeEnd = match.end.coerceIn(safeStart, text.length)
    return buildString(text.length - (safeEnd - safeStart) + replacement.length) {
        append(text, 0, safeStart)
        append(replacement)
        append(text, safeEnd, text.length)
    }
}

internal fun replaceAllMatches(
    text: String,
    query: String,
    replacement: String,
    caseSensitive: Boolean = false
): Pair<String, Int> {
    val matches = findAllMatches(text, query, caseSensitive)
    if (matches.isEmpty()) return text to 0
    val out = StringBuilder(text.length)
    var cursor = 0
    for (m in matches) {
        out.append(text, cursor, m.start)
        out.append(replacement)
        cursor = m.end
    }
    out.append(text, cursor, text.length)
    return out.toString() to matches.size
}

// -------------------------------------------------------------------------------------------------
// Formatting & Document Parsers (call on Dispatchers.IO)
// -------------------------------------------------------------------------------------------------

internal fun formatMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format("%02d:%02d", min, sec)
}

internal fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / (1024.0 * 1024))
}

internal fun parseDocxText(file: File): List<String> {
    val list = mutableListOf<String>()
    try {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return listOf("No document.xml in docx.")
            val xml = zip.getInputStream(entry).bufferedReader().use { it.readText() }
            val paraRegex = Regex("<w:p[ >](.*?)</w:p>", RegexOption.DOT_MATCHES_ALL)
            val textRegex = Regex("<w:t[^>]*>(.*?)</w:t>")
            paraRegex.findAll(xml).forEach { match ->
                val pText = textRegex.findAll(match.value).map { it.groupValues[1] }.joinToString("")
                if (pText.isNotBlank()) list.add(decodeBasicXmlEntities(pText.trim()))
            }
        }
    } catch (e: Exception) {
        list.add("Error reading docx: ${e.message}")
    }
    return if (list.isEmpty()) listOf("Empty document.") else list
}

internal fun parsePptxSlides(file: File): List<List<String>> {
    val slides = mutableListOf<List<String>>()
    try {
        ZipFile(file).use { zip ->
            val entries = zip.entries().asSequence()
                .filter { it.name.startsWith("ppt/slides/slide") && it.name.endsWith(".xml") }
                .sortedBy { entry ->
                    entry.name.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: 0
                }
                .toList()

            val textRegex = Regex("<a:t>(.*?)</a:t>")
            for (entry in entries) {
                val xml = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                val lines = textRegex.findAll(xml)
                    .map { decodeBasicXmlEntities(it.groupValues[1].trim()) }
                    .filter { it.isNotEmpty() }
                    .toList()
                if (lines.isNotEmpty()) {
                    slides.add(lines)
                }
            }
        }
    } catch (e: Exception) {
        slides.add(listOf("Error reading presentation: ${e.message}"))
    }
    return slides
}

internal fun parseDelimitedFile(file: File, delimiter: Char): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    try {
        file.forEachLine(Charsets.UTF_8) { line ->
            if (line.isNotBlank()) {
                rows.add(line.split(delimiter).map { it.trim() })
            }
        }
    } catch (e: Exception) {
        rows.add(listOf("Error: ${e.message}"))
    }
    return rows
}

internal fun parseXlsxFile(file: File): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    try {
        ZipFile(file).use { zip ->
            val strings = mutableListOf<String>()
            val ssEntry = zip.getEntry("xl/sharedStrings.xml")
            if (ssEntry != null) {
                val xml = zip.getInputStream(ssEntry).bufferedReader().use { it.readText() }
                Regex("<t[^>]*>(.*?)</t>").findAll(xml).forEach {
                    strings.add(decodeBasicXmlEntities(it.groupValues[1]))
                }
            }

            val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml")
                ?: return listOf(listOf("No sheet1.xml in workbook."))
            val xml = zip.getInputStream(sheetEntry).bufferedReader().use { it.readText() }
            val rowRegex = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
            val cellRegex = Regex("<c[^>]*?(?:t=\"(s)\")?[^>]*?>.*?<v>(.*?)</v>.*?</c>", RegexOption.DOT_MATCHES_ALL)

            rowRegex.findAll(xml).forEach { rMatch ->
                val cells = mutableListOf<String>()
                cellRegex.findAll(rMatch.value).forEach { cMatch ->
                    val isShared = cMatch.groupValues[1] == "s"
                    val v = cMatch.groupValues[2]
                    if (isShared) {
                        val idx = v.toIntOrNull() ?: -1
                        cells.add(if (idx in strings.indices) strings[idx] else v)
                    } else {
                        cells.add(decodeBasicXmlEntities(v))
                    }
                }
                if (cells.isNotEmpty()) rows.add(cells)
            }
        }
    } catch (e: Exception) {
        rows.add(listOf("Error parsing xlsx: ${e.message}"))
    }
    return if (rows.isEmpty()) listOf(listOf("Empty sheet.")) else rows
}

private fun decodeBasicXmlEntities(text: String): String = text
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&apos;", "'")
