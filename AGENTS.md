# BeTermux Agent Instructions

Read-only full audit: [docs/BETERMUX_FULL_AUDIT.md](docs/BETERMUX_FULL_AUDIT.md) — consult it before editing architecture, theme tokens, file operations, or Termux services.

## Stack & Layout
- **Hybrid Android app:** Java + Kotlin in `app/src/main/java` (`com.betermux.*` = custom BeTermux; `com.termux.*` = modified upstream Termux + Compose screens).
- **UI layer:** Jetpack Compose Material 3 (`BOM 2025.06.01`) hosted inside legacy XML `TermuxActivity` / `TerminalView`.
- **Upstream modules:** `termux-shared/`, `terminal-emulator/`, `terminal-view/` (Termux `0.118.0`). Keep upstream edits minimal and surgical.

## Build & Test Commands
- Release APK: `./gradlew assembleRelease` (do **not** install onto the device unless asked).
- Unit tests: `./gradlew testDebugUnitTest` (Robolectric `enabledSdks=28`; on `aarch64`/`arm64` Termux JDK hosts `app/build.gradle` sets `conscryptMode=OFF`, `graphicsMode=LEGACY`, `sqliteMode=LEGACY`).
- Pre-existing orphaned tests exist under `app/src/test/java/com/betermux/{ai,blocks,input,workflows}/` (their production packages were removed when classic `TerminalView` was restored). Report them if they block compilation; delete only when asked.

## Hard Self-Hosting Invariants
1. **Keep `targetSdkVersion = 28` (`gradle.properties`).** Termux relies on `targetSdk 28` so Android 10+ does not block `execve()` on `$PREFIX/bin/*` via W^X enforcement.
2. **Keep `applicationId = "com.termux"` and preserve `versionCode` (`31`).** Changing `applicationId` breaks `sharedUserId`, `TermuxConstants.TERMUX_PACKAGE_NAME`, `shortcuts.xml`, and Termux plugins/repos. Never bump `versionCode` casually during iterative local builds.
3. **Preserve in-place upgrade signing.** Signing credentials load from gitignored `keystore.properties` (see `keystore.properties.example`) or environment variables, with fallback preserving the active signing certificate. Do **not** rotate keys or commit passwords/new keystores without a verified external backup of user `$HOME` data.
4. **Verify bootstrap digests.** `downloadBootstrap()` in `app/build.gradle` must validate SHA-256 against `expectedChecksum` and respect `version`.

## Code Conventions
- **File operations:** Reuse `FileTreeModel` (`com.betermux.workspace`) for no-follow symlink deletion and entry-name validation (`/`, `..`, `\u0000`, blank). Keep tar/zip extraction path-checked with `canonicalPath.startsWith(canonicalDest + File.separator)`.
- **Shell handoff:** Single-quote all interpolated arguments (`'` → `'\''`), reject leading `-` option injection on SSH/CLI args, and validate package names (`^[a-zA-Z0-9][a-zA-Z0-9.+_-]*$`) and port ranges (`1..65535`).
- **Theming:** Read colors from `LocalWarpPalette.current` and `MaterialTheme.colorScheme` (complete tokens in `BeTermuxComposeTheme.kt`). Avoid hardcoded hex palettes in new/edited UI.
- **Threading & subprocesses:** Keep `/proc` scans and filesystem I/O off the main thread. Drain subprocess `inputStream` and `errorStream` concurrently before calling `waitFor()` to prevent 64 KB pipe deadlocks; always close/destroy processes and temp files in `finally`.
- **Insets contract:** `activity_termux.xml` owns root window insets; avoid adding extra `statusBarsPadding()` inside embedded `TermuxActivity` tab containers.
