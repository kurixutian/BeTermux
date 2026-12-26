package com.termux.app.activities

import com.betermux.workspace.SharedClipboardOperation
import com.betermux.workspace.SharedFileClipboardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileManagerClipboardStateTest {

    @Test
    fun copyStateUsesCopyLabels() {
        val state = SharedFileClipboardState(SharedClipboardOperation.COPY, listOf(File("one.txt")))

        assertEquals("1 item ready to copy", state.readyTitle())
        assertEquals("Copy Here", state.operation?.pasteLabel)
    }

    @Test
    fun moveStateUsesMoveLabels() {
        val state = SharedFileClipboardState(SharedClipboardOperation.MOVE, listOf(File("one.txt"), File("two.txt")))

        assertEquals("2 items ready to move", state.readyTitle())
        assertEquals("Move Here", state.operation?.pasteLabel)
    }

    @Test
    fun clearedStateDropsOperationAndItems() {
        val cleared = SharedFileClipboardState()

        assertNull(cleared.operation)
        assertTrue(cleared.items.isEmpty())
    }
}
