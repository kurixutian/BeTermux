package com.termux.app.activities.filemanager

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

/**
 * Resolves a non-colliding destination path inside [destDir] for [fileName].
 * If no entry exists (including symlinks), returns `File(destDir, fileName)`.
 * Otherwise appends ` (1)`, ` (2)`, ... before the extension (for files) or at the end (for folders/dotfiles).
 */
internal fun resolveNonCollidingDestination(destDir: File, fileName: String, isDirectory: Boolean = false): File {
    val initial = File(destDir, fileName)
    if (!existsOrSymlink(initial)) return initial

    val dotIdx = if (!isDirectory) fileName.lastIndexOf('.') else -1
    val hasExtension = dotIdx > 0 && dotIdx < fileName.length - 1
    val base = if (hasExtension) fileName.substring(0, dotIdx) else fileName
    val ext = if (hasExtension) fileName.substring(dotIdx) else ""

    var counter = 1
    while (counter < 10_000) {
        val candidate = File(destDir, "$base ($counter)$ext")
        if (!existsOrSymlink(candidate)) return candidate
        counter++
    }
    return File(destDir, "$base (${System.currentTimeMillis()})$ext")
}

internal fun existsOrSymlink(file: File): Boolean = try {
    file.exists() || Files.isSymbolicLink(file.toPath())
} catch (_: Exception) {
    file.exists()
}

internal fun copyFilePreservingSymlink(src: File, dest: File): Boolean {
    return try {
        dest.parentFile?.mkdirs()
        if (Files.isSymbolicLink(src.toPath())) {
            val target = Files.readSymbolicLink(src.toPath())
            Files.createSymbolicLink(dest.toPath(), target)
        } else {
            src.copyTo(dest, overwrite = false)
        }
        true
    } catch (_: Exception) {
        false
    }
}

internal fun copyDirectoryRecursiveSafe(src: File, dest: File): Boolean {
    return try {
        if (Files.isSymbolicLink(src.toPath())) {
            dest.parentFile?.mkdirs()
            val target = Files.readSymbolicLink(src.toPath())
            Files.createSymbolicLink(dest.toPath(), target)
            return true
        }
        dest.mkdirs()
        val children = src.listFiles() ?: return true
        for (child in children) {
            val target = File(dest, child.name)
            val ok = if (child.isDirectory && !Files.isSymbolicLink(child.toPath())) {
                copyDirectoryRecursiveSafe(child, target)
            } else {
                copyFilePreservingSymlink(child, target)
            }
            if (!ok) return false
        }
        true
    } catch (_: Exception) {
        false
    }
}

internal fun moveDirectoryRecursiveSafe(src: File, dest: File): Boolean {
    return try {
        if (src.renameTo(dest)) return true
        copyDirectoryRecursiveSafe(src, dest) && deleteRecursivelyNoFollow(src)
    } catch (_: Exception) {
        false
    }
}

internal fun deleteRecursivelyNoFollow(target: File): Boolean {
    return try {
        if (Files.isSymbolicLink(target.toPath())) {
            Files.deleteIfExists(target.toPath())
            return true
        }
        if (target.isDirectory) {
            val children = target.listFiles() ?: emptyArray()
            for (child in children) {
                if (!deleteRecursivelyNoFollow(child)) return false
            }
        }
        Files.deleteIfExists(target.toPath())
        true
    } catch (_: Exception) {
        false
    }
}

internal fun calculateDirectorySizeSafe(dir: File, maxDepth: Int = 20): Long {
    var totalSize = 0L
    val visited = mutableSetOf<String>()
    val stack = mutableListOf(dir to 0)
    while (stack.isNotEmpty()) {
        val (currentDir, depth) = stack.removeAt(stack.lastIndex)
        if (depth > maxDepth) continue
        val canonicalPath = try { currentDir.canonicalPath } catch (_: Exception) { currentDir.absolutePath }
        if (!visited.add(canonicalPath)) continue
        val files = currentDir.listFiles() ?: continue
        for (file in files) {
            if (Files.isSymbolicLink(file.toPath())) continue
            if (file.isDirectory) {
                stack.add(file to (depth + 1))
            } else {
                totalSize += file.length()
            }
        }
    }
    return totalSize
}

internal fun calculateSha256Hex(file: File): String {
    return try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        "Error: ${e.message}"
    }
}
