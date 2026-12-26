package com.termux.app.activities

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
        val tarBytes = buildPosixTarBytes(listOf(TarSpec("sub/hello.txt", payload)))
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
        val tarBytes = buildPosixTarBytes(
            listOf(TarSpec("../escape.txt", "pwned".toByteArray(StandardCharsets.UTF_8)))
        )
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
        val tarBytes = buildPosixTarBytes(
            listOf(TarSpec("badlink", ByteArray(0), typeFlag = '2'.code.toByte(), linkName = "../../outside.txt"))
        )
        val destDir = Files.createTempDirectory("betermux-tar-link").toFile()
        try {
            val ok = extractTarStreamSafe(ByteArrayInputStream(tarBytes), destDir)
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

    private data class TarSpec(
        val name: String,
        val data: ByteArray,
        val typeFlag: Byte = '0'.code.toByte(),
        val linkName: String = ""
    )

    /** Pure-JVM ustar TAR writer so tests don't depend on optional commons-codec at test runtime. */
    private fun buildPosixTarBytes(entries: List<TarSpec>): ByteArray {
        val out = ByteArrayOutputStream()
        for (spec in entries) {
            val header = ByteArray(512)
            writeAscii(header, 0, 100, spec.name)
            writeOctal(header, 100, 8, if (spec.typeFlag == '2'.code.toByte()) 0x1ffL else 0x1a4L)
            writeOctal(header, 108, 8, 0L)
            writeOctal(header, 116, 8, 0L)
            writeOctal(header, 124, 12, spec.data.size.toLong())
            writeOctal(header, 136, 12, 0L)
            for (i in 148 until 156) header[i] = ' '.code.toByte()
            header[156] = spec.typeFlag
            if (spec.linkName.isNotEmpty()) {
                writeAscii(header, 157, 100, spec.linkName)
            }
            writeAscii(header, 257, 6, "ustar")
            header[263] = '0'.code.toByte()
            header[264] = '0'.code.toByte()
            val checksum = header.sumOf { (it.toInt() and 0xFF) }.toLong()
            writeOctalChecksum(header, 148, checksum)
            out.write(header)
            if (spec.data.isNotEmpty()) {
                out.write(spec.data)
                val rem = spec.data.size % 512
                if (rem != 0) out.write(ByteArray(512 - rem))
            }
        }
        out.write(ByteArray(1024))
        return out.toByteArray()
    }

    private fun writeAscii(buf: ByteArray, offset: Int, length: Int, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        System.arraycopy(bytes, 0, buf, offset, minOf(bytes.size, length))
    }

    private fun writeOctal(buf: ByteArray, offset: Int, length: Int, value: Long) {
        val formatted = value.toString(8).padStart(length - 1, '0')
        writeAscii(buf, offset, length - 1, formatted)
        buf[offset + length - 1] = 0
    }

    private fun writeOctalChecksum(buf: ByteArray, offset: Int, value: Long) {
        val formatted = value.toString(8).padStart(6, '0')
        writeAscii(buf, offset, 6, formatted)
        buf[offset + 6] = 0
        buf[offset + 7] = ' '.code.toByte()
    }
}
