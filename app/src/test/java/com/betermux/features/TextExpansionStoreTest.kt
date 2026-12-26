package com.betermux.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextExpansionStoreTest {

    @Test
    fun shouldAllowExpansion_blocksAltScreenAndModifiers() {
        assertTrue(TextExpansionStore.shouldAllowExpansion(false, true, false, false, false))
        assertFalse(TextExpansionStore.shouldAllowExpansion(true, true, false, false, false))
        assertFalse(TextExpansionStore.shouldAllowExpansion(false, false, false, false, false))
        assertFalse(TextExpansionStore.shouldAllowExpansion(false, true, true, false, false))
        assertFalse(TextExpansionStore.shouldAllowExpansion(false, true, false, true, false))
        assertFalse(TextExpansionStore.shouldAllowExpansion(false, true, false, false, true))
    }

    @Test
    fun bufferHandlesSupplementaryUnicodeCodePointsAccurately() {
        val buffer = StringBuilder()
        val rocket = 0x1F680

        TextExpansionStore.appendCodePoint(buffer, 'a'.code)
        TextExpansionStore.appendCodePoint(buffer, rocket)
        assertEquals(2, TextExpansionStore.countCodePoints(buffer.toString()))
        assertEquals(3, buffer.length)

        TextExpansionStore.deleteLastCodePoint(buffer)
        assertEquals("a", buffer.toString())
        assertEquals(1, TextExpansionStore.countCodePoints(buffer.toString()))
    }

    @Test
    fun buildExpansionSequence_preservesSpaceAndSuppressesTab() {
        val spaceSeq = TextExpansionStore.buildExpansionSequence("gs", "git status", ' '.code)
        assertEquals("\u007f\u007fgit status ", spaceSeq)

        val tabSeq = TextExpansionStore.buildExpansionSequence("gs", "git status", '\t'.code)
        assertEquals("\u007f\u007fgit status", tabSeq)

        val unicodeSeq = TextExpansionStore.buildExpansionSequence("\uD83D\uDE80x", "echo hi", ' '.code)
        assertEquals("\u007f\u007fecho hi ", unicodeSeq)
    }

    @Test
    fun isTriggerBoundary_matchesSpaceAndTabOnly() {
        assertTrue(TextExpansionStore.isTriggerBoundary(' '.code))
        assertTrue(TextExpansionStore.isTriggerBoundary('\t'.code))
        assertFalse(TextExpansionStore.isTriggerBoundary('\n'.code))
        assertFalse(TextExpansionStore.isTriggerBoundary(';'.code))
    }
}
