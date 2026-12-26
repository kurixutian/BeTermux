package com.betermux.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SoftTrashManagerTest {

    @Test
    fun moveToTrashAndRestorePreservesExactFileBytes() {
        val root = Files.createTempDirectory("betermux-trash-test").toFile()
        try {
            val trashRoot = File(root, "trash")
            val original = File(root, "note.txt").apply { writeText("exact content 123\n") }

            val item = SoftTrashManager.moveToTrash(original, trashRoot)
            assertNotNull(item)
            assertFalse(original.exists())
            assertTrue(item!!.trashedFile.exists())

            val restored = SoftTrashManager.restoreFromTrash(item)
            assertTrue(restored.isSuccess)
            assertTrue(original.exists())
            assertEquals("exact content 123\n", original.readText())
            assertFalse(item.trashedFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun restoreRefusesToOverwriteExistingDestination() {
        val root = Files.createTempDirectory("betermux-trash-conflict").toFile()
        try {
            val trashRoot = File(root, "trash")
            val original = File(root, "data.txt").apply { writeText("old-data") }
            val item = SoftTrashManager.moveToTrash(original, trashRoot)!!
            original.writeText("new-data")

            val restored = SoftTrashManager.restoreFromTrash(item)
            assertTrue(restored.isFailure)
            assertEquals("new-data", original.readText())
            assertTrue(item.trashedFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun purgeTrashItemRemovesDirectorySymlinkWithoutDeletingTarget() {
        val root = Files.createTempDirectory("betermux-trash-symlink").toFile()
        try {
            val trashRoot = File(root, "trash")
            val targetDir = File(root, "target").apply { mkdirs() }
            val targetFile = File(targetDir, "keep.txt").apply { writeText("must survive") }
            val link = File(root, "link-to-target")
            Files.createSymbolicLink(link.toPath(), targetDir.toPath())

            val item = SoftTrashManager.moveToTrash(link, trashRoot)
            assertNotNull(item)
            assertTrue(SoftTrashManager.purgeTrashItem(item!!))
            assertFalse(Files.exists(item.trashedFile.toPath()))
            assertTrue(targetFile.exists())
            assertEquals("must survive", targetFile.readText())
        } finally {
            root.deleteRecursively()
        }
    }
}
