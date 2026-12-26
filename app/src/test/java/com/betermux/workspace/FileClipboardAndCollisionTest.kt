package com.betermux.workspace

import com.termux.app.activities.filemanager.resolveNonCollidingDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FileClipboardAndCollisionTest {

    @Test
    fun fileClipboardStore_sharesCopyMoveAndClearState() {
        FileClipboardStore.clear()
        assertFalse(FileClipboardStore.hasItems)

        val a = File("/tmp/a.txt")
        val b = File("/tmp/b.txt")
        FileClipboardStore.setCopy(listOf(a, a, b))
        assertTrue(FileClipboardStore.hasItems)
        assertEquals(SharedClipboardOperation.COPY, FileClipboardStore.current.operation)
        assertEquals(listOf(a, b), FileClipboardStore.current.items)
        assertEquals("2 items ready to copy", FileClipboardStore.current.readyTitle())

        FileClipboardStore.setMove(listOf(a))
        assertEquals(SharedClipboardOperation.MOVE, FileClipboardStore.current.operation)
        assertEquals("1 item ready to move", FileClipboardStore.current.readyTitle())

        FileClipboardStore.clear()
        assertFalse(FileClipboardStore.hasItems)
    }

    @Test
    fun resolveNonCollidingDestination_autoRenamesOnCollision() {
        val dir = Files.createTempDirectory("betermux-collision").toFile()
        try {
            val first = resolveNonCollidingDestination(dir, "notes.txt", isDirectory = false)
            assertEquals("notes.txt", first.name)
            first.writeText("1")

            val second = resolveNonCollidingDestination(dir, "notes.txt", isDirectory = false)
            assertEquals("notes (1).txt", second.name)
            second.writeText("2")

            val third = resolveNonCollidingDestination(dir, "notes.txt", isDirectory = false)
            assertEquals("notes (2).txt", third.name)

            val folder = File(dir, "proj.v1").apply { mkdirs() }
            assertTrue(folder.isDirectory)
            val secondFolder = resolveNonCollidingDestination(dir, "proj.v1", isDirectory = true)
            assertEquals("proj.v1 (1)", secondFolder.name)
        } finally {
            dir.deleteRecursively()
        }
    }
}
