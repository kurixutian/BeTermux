package com.betermux.workspace

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.betermux.compose.BeTermuxComposeTheme
import com.betermux.compose.UiZoomMath
import com.betermux.features.BeTermuxSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class WorkspaceZoomAndSearchTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun uiZoomClampsRangeAndPreservesSystemFontScale() {
        val context = RuntimeEnvironment.getApplication()
        BeTermuxSettings.setUiZoomPercent(context, 40)
        assertEquals(85, BeTermuxSettings.getUiZoomPercent(context))
        BeTermuxSettings.setUiZoomPercent(context, 200)
        assertEquals(130, BeTermuxSettings.getUiZoomPercent(context))
        BeTermuxSettings.setUiZoomPercent(context, 115)
        assertEquals(1.15f, BeTermuxSettings.getUiZoomFactor(context), 0.001f)

        val base = Density(density = 2.0f, fontScale = 1.4f)
        val zoomed = UiZoomMath.computeZoomedDensity(base, 120)
        assertEquals(2.4f, zoomed.density, 0.001f)
        assertEquals(1.4f, zoomed.fontScale, 0.001f)
    }

    @Test
    fun collapsibleDrawerAndSplitPaneWorkspaceHandleSessionActionsAndDimming() {
        val context = RuntimeEnvironment.getApplication()
        assertEquals(0.82f, INACTIVE_PANE_ALPHA, 0.001f)
        val closedHandles = mutableListOf<String>()
        val selectedHandles = mutableListOf<String>()
        var focusedSecondary = false
        var splitClosed = false

        composeRule.setContent {
            var drawerOpen by remember { mutableStateOf(true) }
            BeTermuxComposeTheme(context) {
                SplitPaneWorkspace(
                    primaryTitle = "Main",
                    secondaryTitle = "Companion",
                    isPrimaryFocused = true,
                    onFocusPrimary = {},
                    onFocusSecondary = { focusedSecondary = true },
                    onCloseSplit = { splitClosed = true },
                    primaryContent = { Text("Primary Body") },
                    secondaryContent = { Text("Secondary Body") }
                )
                CollapsibleTabDrawer(
                    visible = drawerOpen,
                    sessions = listOf(
                        DrawerSessionItem("h1", "Main", "git status", isActive = true, isRunning = true),
                        DrawerSessionItem("h2", "Companion", "tail -f log", isActive = false, isRunning = false)
                    ),
                    onDismiss = { drawerOpen = false },
                    onSelectSession = { selectedHandles.add(it) },
                    onCloseSession = { closedHandles.add(it) },
                    onNewSession = {},
                    onOpenDevBrowser = {},
                    onOpenFileManager = {},
                    onOpenLocalhost = {},
                    onOpenQuickCommands = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithText("git status").assertIsDisplayed()
        composeRule.onNodeWithText("tail -f log").assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_close_session_h2").performClick()
        assertEquals(listOf("h2"), closedHandles)

        composeRule.onNodeWithTag("drawer_session_h1").performClick()
        assertEquals(listOf("h1"), selectedHandles)

        // Drawer dismissed cleanly; now interact with split panes
        composeRule.onNodeWithTag("split_pane_secondary").performClick()
        assertTrue(focusedSecondary)
        composeRule.onNodeWithTag("split_pane_close").performClick()
        assertTrue(splitClosed)
    }
}
