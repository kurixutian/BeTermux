# Changelog

All notable changes to BeTermux are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-27

Initial hardened BeTermux release (`versionCode 31`, `applicationId "com.termux"`, `minSdkVersion 21`, `targetSdkVersion 28`).

### Added
- **Command Palette** (`⋮` overflow menu, `Status line` overflow, and `Ctrl+Shift+P`) with fuzzy search across workspaces, terminal sessions, quick commands, active localhost ports, and tools.
- **Read-Only Git Status & Quick Diff** via `GitStatusManager`: compact branch/dirty-count pills in the active workspace header and Project Files drawer, plus 1-tap staged/unstaged diff viewing in `FileTabViewer`.
- **Unified `FileActionSheet` & Shared Clipboard**: consistent bottom-anchored action sheet (with `LazyColumn`, Title Case labels, `20.dp` icons, pinned `Cancel`, and `navigationBarsPadding()`) and shared `FileClipboardStore` across File Manager and Project Files.
- **Soft-Trash Delete Undo** (`SoftTrashManager`): real temporary move-and-restore undo in the Project Files drawer instead of recreating empty files.
- **Editor Find & Replace & Unsaved Changes Guard**: toggleable search/replace bar (`x/y`, Prev/Next, Replace / Replace All, case toggle), `BackHandler`/Close confirmation on dirty buffers, and typed `FileLoadState` blocking saves after read errors.
- **100% Offline Markdown Preview**: built-in Markdown-to-HTML renderer with CSP, HTML escaping, and URL scheme sanitization — no external CDN scripts required.
- **Quick Commands Execution Mode**: `"Current session"` / `"New session"` segmented toggle with safe default shortcuts and an Add dialog that does not leave blank slots on cancel.
- **Workspace Rename UI** and hoisted, async `FolderPickerDialog` with hidden-files toggle and missing-folder creation prompt.

### Changed
- **Design System & Theming**: completed matte `WarpPalette` / Material 3 dark color slots (eliminating purple fallbacks), enforced WCAG `>= 4.5:1` contrast for `onPrimary` and `onPrimaryContainer` across curated themes and accents, and synced system bars and Extra Keys colors dynamically.
- **Shared Compose Primitives**: migrated screens and menus to `WarpScaffold`, `WarpSwitch`, and single-surface `WarpDropdownMenu` with viewport-aware height bounds.
- **Chrome & `Status line` Parity**: prevented `⋮` overflow menus from clamping over toolbar icons, restored Workspace Drawer, `+` New Tab, and Antigravity Quota access in `Status line` mode, and fixed 130% UI Zoom toolbar overflow.
- **Auto-Hide Extra Keys**: hides the Extra Keys toolbar on non-terminal tabs (`Localhost`, `Dev Browser`, `File`) and keeps `KEY_EXTRA_KEYS_VISIBLE` synchronized with `showTerminalToolbar`.
- **Dev Browser Layout**: de-crowded the main URL bar (`Back`, `Reload`, flexible URL pill, Element Inspector, `⋮` overflow) and made bottom sheets viewport-aware.
- **Editor & File Manager Modularization**: replaced the non-lazy line-number gutter with a virtualized synced `LazyColumn`, switched syntax highlighting to a single-pass string/comment-safe tokenizer, extracted `FileManagerArchiveOps` and `FileManagerFileOps` (with auto-rename collision handling), and removed the unreachable legacy `FileViewerScreen` (`FileManagerActivity.kt` reduced from `4,246` to `2,899` lines).
- **Polling & Concurrency**: offloaded `/proc` tab status checks to a throttled background executor, added lifecycle-/visibility-aware polling to Localhost Servers, and added pause/resume with exponential backoff to Antigravity Quota polling.
- **Updater & Documentation**: switched `UpdateManager` to coroutines with `WeakReference<Activity>`, ABI-strict asset selection, HTTP `403` rate-limit handling, size caps, and fail-closed SHA-256 verification; updated `README.md` (`minSdk 21`, built-in Element Inspector & Console) and `AGENTS.md`.
- **Dead Code Cleanup**: removed unused `RootToggleManager.java`, `TermuxSessionsListViewController.java`, orphaned unit tests under deleted packages, and dead script/export launchers in `TermuxActivity`.

### Fixed
- **Backup & Restore Safety**: fixed tar stdout/stderr pipe deadlocks, leaked `tar` processes, temp-file cleanup, and pre-extraction traversal/symlink validation with `home`-only vs `home+usr` auto-detection.
- **Archive & File Safety**: fixed 0-byte streaming tar extraction in File Manager, replaced symlink-following deletion with no-follow unlink, added `commons-codec:1.17.1` for runtime tar creation, fixed `Extract Here` during recursive search, and added confirmation dialogs before server stop and folder-tab deletes.
- **Shell & Security Hardening**: enforced single-quoting and option-injection guards across SSH profiles, Package Manager, `.deb` installs, startup scripts, and session resume commands; scoped `FileProvider` paths and `TermuxOpenReceiver` write guards; fixed `SshManagerActivity`'s `finishAffinity()` closing `TermuxActivity`; guarded `SshProfileStore` against corrupt-JSON overwrites; fixed `zip-slip` and active-line-only `.zshrc` migration in `TermuxInstaller`.
- **Dev Browser Hardening**: fixed `isLocalDevUrl()` rejecting null/blank/spoofed URLs, restricted `DevToolsBridge` and `INSPECTOR_JS` to active JS-enabled inspect/DevTools mode, tightened `allowFileAccess`/`allowContentAccess`/`mixedContentMode`, sanitized `intent://` fallback URLs, moved ad-block counting off the IO thread, capped console logs at 500 entries, removed double CSS zoom, and eliminated popup/WebView double-destroy leaks.
- **Input & TUI Safety**: guarded Text Expansion against alternate-screen TUIs (`vim`, `opencode`, `codex`, `agy`), fixed supplementary Unicode DEL counts, cleared buffers on navigation/control keys and session switches, removed destructive autocorrect mappings (`rn`, `sl`, `got`), restricted autocorrect to command position with invalidation on further typing, and fixed `SpeechInputManager` listening-state resets plus Android 11+ `<queries>` visibility.
- **Localhost & AGY Fixes**: prevented heuristic guessing of unrelated processes when PID attribution is unavailable, fixed dual-stack loopback matching, re-verified `/proc/<pid>/comm`, `cmdline`, and UID before `SIGTERM`/`SIGKILL` (with `1500ms` graceful wait), stored AGY baseline precision as `Double` raw bits, and fixed ISO-8601 cycle comparisons and logout cleanup.
- **Signing & Bootstrap Integrity**: externalized release signing credentials to gitignored `keystore.properties` / `BETERMUX_*` env vars (see `keystore.properties.example`) and enforced SHA-256 verification in `downloadBootstrap()`.
- **Runtime Android Guards**: added API-guarded `PendingIntent.FLAG_IMMUTABLE`, `ContextCompat.RECEIVER_NOT_EXPORTED`, `isHeld()` WakeLock/WifiLock guards, `WIFI_MODE_FULL_LOW_LATENCY` on API 29+, null-checked notifications, and `stopSelf()` in `RunCommandService` while preserving `targetSdkVersion 28`.
- **UI & Lifecycle Polish**: fixed `SwitchToFileTab` index capture, dual-screen status-line flash, `FolderPickerDialog` nesting, `"Home"` workspace copy, `FileRow` symlink badge gap, `Breadcrumbs` modifiers, collapsed-folder chevron, and `KEY_SESSION_RENAME_ENABLED` enforcement.

### Compatibility Notes
- **Self-Hosting Invariant:** `targetSdkVersion` remains `28` so Android 10+ W^X SELinux policy does not block `execve()` on `$PREFIX/bin/*`.
- **In-Place Upgrades:** `applicationId` remains `"com.termux"` and `versionCode` remains `31`. Keep the existing signing certificate active when building locally so upgrades install cleanly without uninstalling user `$HOME` data.
