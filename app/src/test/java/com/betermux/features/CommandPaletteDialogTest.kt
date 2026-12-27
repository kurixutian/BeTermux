package com.betermux.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandPaletteDialogTest {

    @Test
    fun scoreFuzzyMatch_ranksExactPrefixSubstringSubsequenceAndRejectsNonMatch() {
        assertEquals(0, scoreFuzzyMatch("", "File Manager"))
        assertEquals(0, scoreFuzzyMatch("   ", "File Manager"))

        val exact = scoreFuzzyMatch("settings", "Settings")!!
        val prefix = scoreFuzzyMatch("set", "Settings")!!
        val substring = scoreFuzzyMatch("tin", "Settings")!!
        val subseq = scoreFuzzyMatch("stg", "Settings")!!
        val noMatch = scoreFuzzyMatch("xyz", "Settings")

        assertTrue(exact > prefix)
        assertTrue(prefix > substring)
        assertTrue(substring > subseq)
        assertTrue(subseq > 0)
        assertNull(noMatch)
    }

    @Test
    fun filterAndRankPaletteItems_preservesOrderOnEmptyQueryAndRanksTitleMatchesFirst() {
        val items = listOf(
            CommandPaletteItem(
                id = "a",
                title = "Clear Terminal",
                subtitle = "Reset git screen",
                category = CommandPaletteCategory.TOOL,
                onExecute = {},
            ),
            CommandPaletteItem(
                id = "b",
                title = "Git Diff",
                subtitle = "View staged & unstaged changes",
                category = CommandPaletteCategory.TOOL,
                onExecute = {},
            ),
            CommandPaletteItem(
                id = "c",
                title = "Package Manager",
                subtitle = "Install packages",
                category = CommandPaletteCategory.TOOL,
                keywords = "pkg apt",
                onExecute = {},
            ),
        )

        assertEquals(listOf("a", "b", "c"), filterAndRankPaletteItems("", items).map { it.id })

        val ranked = filterAndRankPaletteItems("git", items)
        assertEquals(listOf("b", "a"), ranked.map { it.id })

        val byKeyword = filterAndRankPaletteItems("apt", items)
        assertEquals(listOf("c"), byKeyword.map { it.id })
        assertNotNull(scoreFuzzyMatch("pkg", "pkg apt"))
    }
}
