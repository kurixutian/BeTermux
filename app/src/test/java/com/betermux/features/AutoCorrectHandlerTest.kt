package com.betermux.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCorrectHandlerTest {

    @Test
    fun dangerousAndFalsePositiveMappingsAreRemoved() {
        val handler = AutoCorrectHandler(null)

        assertNull(handler.getCommandCorrection("rn", true))
        assertNull(handler.getCommandCorrection("sl", true))
        assertNull(handler.getCommandCorrection("got", true))
    }

    @Test
    fun commandCorrectionOnlyAppliesInCommandPosition() {
        val handler = AutoCorrectHandler(null)

        assertEquals("git", handler.getCommandCorrection("gti", true))
        assertNull(handler.getCommandCorrection("gti", false))
        assertTrue(AutoCorrectHandler.isCommandPositionSeparator(';'.code))
        assertTrue(AutoCorrectHandler.isCommandPositionSeparator('|'.code))
        assertTrue(AutoCorrectHandler.isCommandPositionSeparator('&'.code))
        assertTrue(AutoCorrectHandler.isCommandPositionSeparator('\n'.code))
        assertFalse(AutoCorrectHandler.isCommandPositionSeparator(' '.code))
        assertFalse(AutoCorrectHandler.isCommandPositionSeparator('a'.code))
    }

    @Test
    fun typingAfterPendingSuggestionInvalidatesWithoutDeletingNewText() {
        val handler = AutoCorrectHandler(null)

        handler.setPendingSuggestion("gti", "git")
        assertTrue(handler.isPendingValid)
        assertEquals(4, handler.pendingDeleteCount)
        assertEquals(0, handler.charsAfterSuggestion)

        handler.onCharacterAfterSuggestion()
        assertFalse(handler.isPendingValid)
        assertEquals(0, handler.pendingDeleteCount)
        assertEquals(1, handler.charsAfterSuggestion)
    }

    @Test
    fun pendingDeleteCountUsesUnicodeCodePoints() {
        val handler = AutoCorrectHandler(null)

        // Two supplementary emoji code points (4 UTF-16 chars) + trailing space => 3 DELs
        handler.setPendingSuggestion("\uD83D\uDE80\uD83D\uDD25", "git")
        assertEquals(3, handler.pendingDeleteCount)

        handler.invalidatePending()
        assertFalse(handler.isPendingValid)
        assertNull(handler.pendingOriginal)
        assertNull(handler.pendingCorrection)
    }
}
