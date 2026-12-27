# BeTermux Agent Instructions

Read-only full audit: [docs/BETERMUX_FULL_AUDIT.md](docs/BETERMUX_FULL_AUDIT.md) — consult it before editing architecture, theme tokens, file operations, or Termux services.

## Stack & Layout
- **Hybrid Android app:** Java + Kotlin in `app/src/main/java` (`com.betermux.*` = custom BeTermux; `com.termux.*` = modified upstream Termux + Compose screens).
- **UI layer:** Jetpack Compose Material 3 (`BOM 2025.06.01`) hosted inside legacy XML `TermuxActivity` / `TerminalView`.
- **Upstream modules:** `termux-shared/`, `terminal-emulator/`, `terminal-view/` (Termux `0.118.0`). Keep upstream edits minimal and surgical.

## Key Modules (Phases 0–4)
- **Design System:** `com.betermux.compose.BeTermuxComposeTheme` (complete M3 dark slots + WCAG contrast helpers), `com.betermux.theme.CuratedThemes`, `com.betermux.theme.WarpComponents` (`WarpRadius`, `WarpScaffold`, `WarpSwitch`, `WarpDropdownMenu`).
- **Workspaces & Files:** `CollapsibleTabDrawer` (Git pill, hoisted `FolderPickerDialog`, workspace rename), `RightFileDrawer` (Git pill, `SoftTrashManager` real undo), unified in-window `FileActionSheet` (`LazyColumn`, pinned `Cancel`, `navigationBarsPadding`), shared `FileClipboardStore`, `FileManagerArchiveOps`, `FileManagerFileOps` (auto-rename collision handling).
- **Editors & Browser:** `DevBrowserActivity` + `browser/DevBrowserHelpers` (strict `isLocalDevUrl`, gated `DevToolsBridge`, bounded console log buffer), `FileTabViewer` + `viewer/{FileViewerHelpers,SyntaxTokenizer,OfflineMarkdownRenderer}` (typed `FileLoadState`, atomic write, virtualized gutter, Find & Replace, 100% offline Markdown).
- **Power-User Features:** `CommandPaletteDialog` (`CommandPaletteHost`, `scoreFuzzyMatch`, `Ctrl+Shift+P` & overflow entry), `GitStatusManager` (read-only `ProcessBuilder` status/diff with timeout & cache), `LocalhostServerManager` + `LocalhostServersTab` (dual-stack parsing, PID/UID verification, lifecycle-aware polling), `AntigravityQuotaManager` (backoff + pause/resume), `BackupRestoreManager` (concurrent stream drain, traversal/symlink guard), `UpdateManager` (coroutines + weak Activity ref, ABI selection, filename sanitization, fail-closed SHA-256).

## Build & Test Commands
- Release APK: `./gradlew assembleRelease` (do **not** run `./gradlew clean` offline — cached `app/src/main/cpp/bootstrap-*.zip` digests do not match `expectedChecksum`; do **not** install onto the device unless asked).
- Unit tests: `./gradlew testDebugUnitTest` (Robolectric `enabledSdks=28`; on `aarch64`/`arm64` Termux JDK hosts `app/build.gradle` sets `conscryptMode=OFF`, `graphicsMode=LEGACY`, `sqliteMode=LEGACY`).
- Run all `./gradlew` commands through the `gradle-run` wrapper (`gradle_run.py`) as the entire shell command.

## Hard Self-Hosting Invariants
1. **Keep `targetSdkVersion = 28` (`gradle.properties`).** Termux relies on `targetSdk 28` so Android 10+ does not block `execve()` on `$PREFIX/bin/*` via W^X enforcement. Use runtime API-guarded hardening (`FLAG_IMMUTABLE`, `ContextCompat.RECEIVER_NOT_EXPORTED`, `isHeld()` wake locks) without raising `targetSdkVersion`.
2. **Keep `applicationId = "com.termux"` and preserve `versionCode` (`31`).** Changing `applicationId` breaks `sharedUserId`, `TermuxConstants.TERMUX_PACKAGE_NAME`, `shortcuts.xml`, and Termux plugins/repos. Never bump `versionCode` casually during iterative local builds.
3. **Preserve in-place upgrade signing.** Signing credentials load from gitignored `keystore.properties` (see `keystore.properties.example`) or environment variables (`BETERMUX_*`), preserving the active signing certificate. Do **not** rotate keys or commit passwords/new keystores without a verified external backup of user `$HOME` data.
4. **Verify bootstrap digests.** `downloadBootstrap()` in `app/build.gradle` must validate SHA-256 against `expectedChecksum` and respect `version`.

## Code Conventions
- **File operations:** Reuse `FileTreeModel` (`com.betermux.workspace`) for no-follow symlink deletion and entry-name validation (`/`, `..`, `\u0000`, blank). Keep tar/zip extraction path-checked with `canonicalPath.startsWith(canonicalDest + File.separator)`.
- **Shell handoff:** Single-quote all interpolated arguments (`'` → `'\''`), reject leading `-` option injection on SSH/CLI args, and validate package names (`^[a-zA-Z0-9][a-zA-Z0-9.+_-]*$`) and port ranges (`1..65535`).
- **Theming:** Read colors from `LocalWarpPalette.current` and `MaterialTheme.colorScheme` (complete tokens in `BeTermuxComposeTheme.kt`). Avoid hardcoded hex palettes in new/edited UI.
- **Threading & subprocesses:** Keep `/proc` scans and filesystem I/O off the main thread. Drain subprocess `inputStream` and `errorStream` concurrently before calling `waitFor()` to prevent 64 KB pipe deadlocks; always close/destroy processes and temp files in `finally`.
- **Insets contract:** `activity_termux.xml` owns root window insets; avoid adding extra `statusBarsPadding()` inside embedded `TermuxActivity` tab containers.
