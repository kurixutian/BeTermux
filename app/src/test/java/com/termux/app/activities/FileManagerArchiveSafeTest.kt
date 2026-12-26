package com.termux.app.activities

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files

class FileManagerArchiveSafeTest {

    @Test
    fun extractTarStreamSafeWritesNonZeroFileContents() {
        val payload = "hello BeTermux phase 0 tar streaming!\n".toByteArray(StandardCharsets.UTF_8)
        val tarBytes = buildTarBytes(listOf("sub/hello.txt" to payload))
        val destDir = Files.createTempDirectory("betermux-tar-ok").toFile()
        try {
            val ok = extractTarStreamSafe(ByteArrayInputStream(tarBytes), destDir)
            assertTrue(ok)
            val extracted = File(destDir, "sub/hello.txt")
            assertTrue(extracted.exists())
            assertEquals(payload.size.toLong(), extracted.length())
            assertEquals(String(payload, StandardCharsets.UTF_8), extracted.readText(StandardCharsets.UTF_8))
        } finally {
            destDir.deleteRecursively()
        }
    }

    @Test
    fun extractTarStreamSafeRejectsPathTraversalEntry() {
        val tarBytes = buildTarBytes(listOf("../escape.txt" to "pwned".toByteArray(StandardCharsets.UTF_8)))
        val parent = Files.createTempDirectory("betermux-tar-parent").toFile()
        val destDir = File(parent, "dest").apply { mkdirs() }
        try {
            val ok = extractTarStreamSafe(ByteArrayInputStream(tarBytes), destDir)
            assertFalse(ok)
            assertFalse(File(parent, "escape.txt").exists())
        } finally {
            parent.deleteRecursively()
        }
    }

    @Test
    fun extractTarStreamSafeRejectsEscapingSymlink() {
        val out = ByteArrayOutputStream()
        TarArchiveOutputStream(out).use { tar ->
            val link = TarArchiveEntry("badlink", TarArchiveEntry.LF_SYMLINK)
            link.linkName = "../../outside.txt"
            tar.putArchiveEntry(link)
            tar.closeArchiveEntry()
        }
        val destDir = Files.createTempDirectory("betermux-tar-link").toFile()
        try {
            val ok = extractTarStreamSafe(ByteArrayInputStream(out.toByteArray()), destDir)
            assertFalse(ok)
            assertFalse(Files.exists(File(destDir, "badlink").toPath()))
        } finally {
            destDir.deleteRecursively()
        }
    }

    @Test
    fun validateFileEntryNameRejectsUnsafeNames() {
        assertNull(validateFileEntryName("notes.md"))
        assertNotNull(validateFileEntryName(""))
        assertNotNull(validateFileEntryName("."))
        assertNotNull(validateFileEntryName(".."))
        assertNotNull(validateFileEntryName("a/b"))
        assertNotNull(validateFileEntryName("a\\b"))
        assertNotNull(validateFileEntryName("bad\u0000name"))
    }

    private fun buildTarBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        TarArchiveOutputStream(out).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            for ((name, bytes) in entries) {
                val entry = TarArchiveEntry(name)
                entry.size = bytes.size.toLong()
                tar.putArchiveEntry(entry)
                tar.write(bytes)
                tar.closeArchiveEntry()
            }
        }
        return out.toByteArray()
    }
}
