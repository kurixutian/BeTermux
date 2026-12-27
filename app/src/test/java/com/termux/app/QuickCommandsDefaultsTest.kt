package com.termux.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickCommandsDefaultsTest {

    @Test
    fun quickCommandDefaults_areConsistentAndSafe() {
        assertEquals(
            TermuxDialogsCompose.DEFAULT_QUICK_COMMAND_COUNT,
            TermuxDialogsCompose.DEFAULT_QUICK_COMMAND_NAMES.size,
        )
        assertEquals(
            TermuxDialogsCompose.DEFAULT_QUICK_COMMAND_COUNT,
            TermuxDialogsCompose.DEFAULT_QUICK_COMMAND_CMDS.size,
        )
        assertTrue(TermuxDialogsCompose.DEFAULT_QUICK_COMMAND_COUNT in 1..TermuxDialogsCompose.MAX_QUICK_COMMANDS)

        TermuxDialogsCompose.DEFAULT_QUICK_COMMAND_CMDS.forEach { cmd ->
            assertFalse("Unsafe default flag in: $cmd", cmd.contains("--yolo"))
            assertFalse("Unsafe default flag in: $cmd", cmd.contains("--dangerously-skip-permissions"))
        }

        assertEquals("btn_1_name", TermuxDialogsCompose.quickCommandNameKey(0))
        assertEquals("btn_1_cmd", TermuxDialogsCompose.quickCommandCmdKey(0))
        assertEquals("btn_5_name", TermuxDialogsCompose.quickCommandNameKey(4))
    }
}
