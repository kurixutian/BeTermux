package com.betermux.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitStatusManagerTest {

    @Test
    fun parsePorcelainStatus_handlesCleanStagedModifiedBothUntrackedAndIgnored() {
        assertEquals(Triple(0, 0, 0), GitStatusManager.parsePorcelainStatus(""))

        val output = buildString {
            appendLine("M  staged.kt")
            appendLine(" M modified.kt")
            appendLine("MM both.kt")
            appendLine("?? untracked.txt")
            appendLine("!! ignored.log")
            appendLine("A  added.kt")
        }
        assertEquals(Triple(3, 2, 1), GitStatusManager.parsePorcelainStatus(output))
    }

    @Test
    fun resolveBranchLabel_handlesNormalDetachedAndEmptyOutputs() {
        val main = GitStatusManager.resolveBranchLabel("main\n", null)
        assertEquals("main" to false, main)

        val detached = GitStatusManager.resolveBranchLabel("HEAD\n", "a1b2c3d\n")
        assertEquals("a1b2c3d" to true, detached)

        assertNull(GitStatusManager.resolveBranchLabel("", null))
        assertNull(GitStatusManager.resolveBranchLabel("HEAD\n", ""))

        val summary = GitStatusSummary(
            branch = "main",
            isDetachedHead = false,
            stagedCount = 0,
            modifiedCount = 0,
            untrackedCount = 0,
            repoRootPath = "/tmp/repo",
        )
        assertTrue(summary.isClean)
        assertEquals(0, summary.totalDirtyCount)
        assertFalse(summary.copy(untrackedCount = 1).isClean)
    }
}
