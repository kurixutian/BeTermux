# Implementation Plan: Migrating `activity_termux.xml` to Jetpack Compose (4-PR Phased)

## Goal Description

`TermuxActivity` currently inflates `app/src/main/res/layout/activity_termux.xml`, which is a `TermuxActivityRootView` (`LinearLayout`) hosting a mix of `ComposeView`s (`betermux_toolbar_container`, `autocorrect_bar`, `file_tab_container`, `localhost_tab_container`, `betermux_status_line`) and traditional Android Views (`terminal_view`, `terminal_bg_image`, `terminal_bg_scrim`, `browser_container`, `terminal_toolbar_view_pager`, `activity_termux_bottom_space_view`).

This plan migrates the layout inside `TermuxActivityRootView` into Jetpack Compose (`TermuxScreenCompose.kt`) across **4 independently shippable, revertable PRs**, while:
- Keeping `com.termux.view.TerminalView` hosted via `AndroidView` (preserving Canvas glyph rendering, `BaseInputConnection`, `GestureAndScaleRecognizer`, `TextSelectionCursorController`, and `AutoFill`).
- Keeping `TermuxActivityRootView` as the outer insets owner (`fitsSystemWindows="true"`, `adjustResize`, `FullScreenWorkAround`, `mImeVisible`, `activity_termux_bottom_space_view`).

---

## User Review Required

> [!IMPORTANT]
> **Key Architectural Decisions**
> 1. **Outer Insets Owner:** `TermuxActivityRootView` remains the outer wrapper (either a 15-line `activity_termux_root.xml` or constructed programmatically) containing a single `ComposeView` + `activity_termux_bottom_space_view`. `mImeVisible` is fed into Compose as state—no `WindowInsets.ime` double-padding.
> 2. **No Superclass Churn:** `TermuxActivity` keeps its current superclass and uses `setContentView(ComposeView(this).apply { setContent { ... } })` wrapped in `TermuxTheme`.
> 3. **Tab Switching & IME/Focus:** `TerminalHost` uses `key(activeTab)` and `AndroidView(update = { ... })` to re-request focus and re-arm `InputMethodManager` whenever `TerminalView` is re-attached.
> 4. **Robolectric Seam:** `TerminalHost` is an injectable/swappable `@Composable` so Robolectric UI tests can substitute a stub without loading `libtermux.so` (`UnsatisfiedLinkError`).

---

## Proposed Changes

### Phased Rollout

1. **PR 1 — Compose Host Validation**
   - Keep `activity_termux.xml` untouched.
   - Replace `setContentView(R.layout.activity_termux)` with `setContentView(ComposeView(this).apply { setContent { TermuxTheme { AndroidView(factory = { layoutInflater.inflate(R.layout.activity_termux, null) }) } } })`.
   - Proves Compose can host the entire tree with zero behavioral change.

2. **PR 2 — Root Wrapper Swap & `TermuxUiState` Hoisting**
   - Introduce `TermuxUiState` (`MutableStateFlow` owned by `TermuxActivity`) for `activeTab`, `toolbarVisible`, `autocorrectVisible`, `extraKeysVisible`, `statusLineVisible`, `imeVisible`, etc.
   - Keep `TermuxActivityRootView` as the outer wrapper with a single `ComposeView` (and `activity_termux_bottom_space_view`).
   - Move `TermuxToolbar`, `AutoCorrectBar`, `TermuxStatusLine`, `FileTabScreen`, and `LocalhostTabScreen` directly into `TermuxMainScreen`.
   - Keep `terminal_view`, `browser_container`, and `terminal_toolbar_view_pager` in an inner `AndroidView` wrapping a shrunk `activity_termux_inner.xml`.

3. **PR 3 — Terminal, Browser & ExtraKeys `ViewPager` to `AndroidView`**
   - Create `TermuxScreenCompose.kt` with `TermuxMainScreen` and `TerminalHost`.
   - Host `mTerminalView` in `TerminalHost` (`Box` with Compose background/scrim + `AndroidView(factory = { terminalView }, update = { ... })`).
   - Explicitly handle tab-switching focus/IME re-arming (`view.requestFocus()`, `onWindowFocusChanged(true)` / `InputMethodManager`), `registerForContextMenu(terminalView)` in `DisposableEffect` or post-`setContent`, and `Modifier.focusGroup()` on the toolbar to prevent 1-frame focus flicker.
   - Give `terminal_toolbar_view_pager` (`ViewPager`) an explicit bounded height (`Modifier.height(...)`) and ensure no `horizontalScroll` ancestor steals gestures.

4. **PR 4 — Cleanup & Robolectric Stubs**
   - Delete `activity_termux.xml` / `activity_termux_inner.xml`.
   - Check ProGuard/R8 rules and tests for any stale `R.layout.activity_termux` or `ActivityTermuxBinding` references.
   - Add `TerminalHost` test stub for Robolectric Compose UI tests.

---

### Core Skeleton (`TermuxScreenCompose.kt`)

```kotlin
data class TermuxUiState(
    val activeTab: Tab = Tab.Terminal,
    val toolbarVisible: Boolean = true,
    val autocorrectVisible: Boolean = false,
    val extraKeysVisible: Boolean = false,
    val statusLineVisible: Boolean = false,
    val imeVisible: Boolean = false,
)

@Composable
fun TermuxMainScreen(
    activity: TermuxActivity,
    uiState: TermuxUiState,
    terminalView: TerminalView,
    extraKeysPager: ViewPager,
    browserContainer: FrameLayout,
    terminalHost: @Composable (TermuxActivity, TerminalView) -> Unit = { act, tv ->
        TerminalHost(act, tv)
    },
) {
    Column(Modifier.fillMaxSize()) {
        if (uiState.toolbarVisible) {
            Box(Modifier.focusGroup()) { TermuxToolbar(...) }
        }
        if (uiState.autocorrectVisible) AutoCorrectBar(...)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            key(uiState.activeTab) {
                when (uiState.activeTab) {
                    Tab.Terminal  -> terminalHost(activity, terminalView)
                    Tab.Browser   -> AndroidView(factory = { browserContainer }, modifier = Modifier.fillMaxSize())
                    Tab.Files     -> FileTabScreen(...)
                    Tab.Localhost -> LocalhostTabScreen(...)
                }
            }
        }

        if (uiState.extraKeysVisible) {
            AndroidView(
                factory = { extraKeysPager },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(with(LocalDensity.current) { activity.extraKeysHeight.toDp() })
            )
        }
        if (uiState.statusLineVisible) TermuxStatusLine(...)
    }
}

@Composable
private fun TerminalHost(activity: TermuxActivity, terminalView: TerminalView) {
    Box(Modifier.fillMaxSize()) {
        TerminalBackground(activity)
        AndroidView(
            factory = { terminalView },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                if (!view.hasFocus() && activity.terminalShouldOwnFocus) {
                    view.requestFocus()
                }
            }
        )
    }
}
```

---

## Verification Plan

### Automated Tests
1. Build debug APK after each PR:
   ```bash
   ./gradlew :app:assembleDebug
   ```
2. Run Robolectric Compose UI tests:
   ```bash
   ./gradlew :termux-shared:testDebugUnitTest
   ```
   and focused `:app` Robolectric tests (`TermuxToolbarUiTest`, `TermuxSessionNavigationUiTest`, `TermuxDialogsUiTest`) using the `TerminalHost` stub.

### Manual Verification
1. Install and launch the debug APK on an Android device/emulator.
2. Verify terminal rendering, cursor, scrolling, and background image/scrim.
3. Verify Gboard/IME show/hide, `ExtraKeysView` pager height and swipe, autocorrect bar, and `DropdownMenu` IME restoration.
4. Verify switching between Terminal, Files, Localhost, and Browser tabs restores `TerminalView` focus and IME without dropping input.
5. Verify context menu (copy/paste/autofill) and `FullScreenWorkAround` behavior.
