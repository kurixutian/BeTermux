# BeTermux

[![Latest release](https://img.shields.io/github/v/release/kurixutian/BeTermux?label=release)](https://github.com/kurixutian/BeTermux/releases/latest)
[![Android 5+](https://img.shields.io/badge/Android-5.0%2B-3DDC84?logo=android&logoColor=white)](#installation)
[![License: GPLv3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE.md)

BeTermux is a customized terminal emulator for Android with project workspaces and hibernation, a tabbed workflow, an integrated Dev Browser with Element Inspector & Console, a unified File Manager and code editor with 100% offline Markdown, localhost server monitoring, and safe backup/restore. It installs under `com.termux` and stays compatible with the [Termux package ecosystem](https://github.com/termux/termux-packages).

> **Latest release:** `v2026.11.20-113789c` — [**Download the APK →**](https://github.com/kurixutian/BeTermux/releases/latest)

---

## Contents

- [Features](#features)
  - [Workspaces & Hibernation](#workspaces--hibernation)
  - [Themes, Accent System & Toolbar](#themes-accent-system--toolbar)
  - [Unified File Manager & Code Editor](#unified-file-manager--code-editor)
  - [Integrated Dev Browser](#integrated-dev-browser)
  - [Command Palette & Read-Only Git Status/Diff](#command-palette--read-only-git-statusdiff)
  - [Localhost Servers & AGY Quota Monitor](#localhost-servers--agy-quota-monitor)
  - [Process Safety & Session Protection](#process-safety--session-protection)
  - [Package & SSH Management](#package--ssh-management)
  - [Safe Backup & Restore](#safe-backup--restore)
- [Installation](#installation)
- [Building from source](#building-from-source)
- [Credits & license](#credits--license)

---

## Features

### Workspaces & Hibernation
- **Project Workspaces Drawer**: Organize terminal sessions by project directory in the left collapsible workspace drawer, with create, rename, and switch flows.
- **Process Hibernation**: Pause inactive workspace session trees (`SIGSTOP`) and resume them (`SIGCONT`) with `/proc` identity verification (`uid`, `sid`, `pgid`, and start time), terminal input gating while hibernated, and persisted SID records for cold-start cleanup.
- **Unified Tabbed Workflow**: Run terminal sessions, Dev Browser tabs, file viewers/editors, and the Localhost tab together in a shared tab strip.

### Themes, Accent System & Toolbar
- **Curated Themes & Accents**: Switch between **Warm Dark**, **Solarized Dark**, and **High Contrast** palettes (plus custom colors) with contrast-aware Material 3 tokens and customizable accent colors.
- **Compact Chrome & Layout Modes**: Switch between Standard, Status line, and Dual screen layouts, with automatic extra-keys hiding on non-terminal tabs.
- **Terminal Color Schemes**: Built-in ANSI scheme presets alongside custom color editing.

### Unified File Manager & Code Editor
- **Right File Drawer & Full File Manager**: Shared `FileActionSheet`, cross-view clipboard, live search, archive extract/create support, storage switcher (`$HOME` and shared storage), and no-follow symlink-safe delete with real soft-trash undo.
- **Built-In Code Editor & Find/Replace**: Syntax highlighting, line-number gutter, unsaved-change guards, and inline Find & Replace with case-sensitive matching and Replace All.
- **100% Offline Markdown & Multi-Format Viewers**: Self-contained offline Markdown rendering plus previews for images, SVG, audio, PDF, HTML, DOCX, PPTX, XLSX, and CSV.

### Integrated Dev Browser
- **Built-in Web Preview**: Preview local dev servers and web apps inside BeTermux with multi-tab support, navigation, history, desktop mode, and zoom controls.
- **Element Inspector & Console**: In-page DOM element selector bar, captured `onConsoleMessage` logs with severity styling, and a JavaScript REPL inside the DevTools bottom sheet.
- **Local Port Shortcuts**: Quick access to common local dev ports (`3000`, `5173`, `8000`, `8080`, etc.).

### Command Palette & Read-Only Git Status/Diff
- **Command Palette**: Quick action launcher for switching views, sessions, and common terminal workflows.
- **Read-Only Git Status/Diff**: Inspect repository status and diffs directly inside BeTermux without mutating working tree state.

### Localhost Servers & AGY Quota Monitor
- **Localhost Servers Manager**: Live local port scanning in a dedicated tab with project shortcuts and stop controls; polling pauses automatically when hidden or backgrounded.
- **AGY Quota Monitor**: Polls the local `agy` CLI (no stored OAuth tokens) to show daily quota usage and limits in the header chip and quota dialog.

### Process Safety & Session Protection
- **Accidental Termination Guard**: Warns before closing sessions with active foreground/background processes, showing process names and PIDs with a "Do not ask again" option.

### Package & SSH Management
- **Package Manager**: Search, install, update, and remove Termux packages with validated package arguments.
- **SSH Connection Manager**: Store host profiles, ports, usernames, and keys with single-quoted shell handoff.

### Safe Backup & Restore
- **Hardened `.tar.gz` Backup & Restore**: Create and restore `$HOME`-only or full `home + usr` backups via the Android file picker with concurrent stdout/stderr draining, bounded output buffers, cancellation cleanup, temp-file removal, and pre-extraction validation against path traversal and unsafe links.

---

## Installation

**Requires Android 5.0+ (`minSdkVersion 21`).** Release builds target **`targetSdkVersion 28`** so Android 10+ W^X enforcement does not block `execve()` on `$PREFIX/bin/*`.

BeTermux installs under `com.termux` with a matching release signature, enabling in-place upgrades over BeTermux without losing your home directory, packages, or session data.

Download the APK from the [**latest release**](https://github.com/kurixutian/BeTermux/releases/latest):

| APK | Description |
|-----|-------------|
| `universal` | All-in-one APK for all CPU architectures |
| `arm64-v8a` | 64-bit ARM devices (most modern Android phones) |
| `armeabi-v7a` | 32-bit ARM devices |
| `x86_64` | 64-bit x86 emulators / devices |
| `x86` | 32-bit x86 emulators / devices |

---

## Building from source

Requires **JDK 17** and the Android SDK. Release signing credentials are read from gitignored `keystore.properties` (see `keystore.properties.example`) or `BETERMUX_*` environment variables.

```bash
git clone https://github.com/kurixutian/BeTermux.git
cd BeTermux

# Release app (installs as com.termux)
./gradlew assembleRelease

# Unit tests
./gradlew testDebugUnitTest
```

Built APKs are written to `app/build/outputs/apk/release/`.

---

## Credits & license

BeTermux is forked from the [**Termux**](https://github.com/termux/termux-app) open source project by Fredrik Fornwall, Henrik Grimler & the Termux community. All credit for the terminal engine and Linux environment belongs upstream.

Licensed under the **GNU GPLv3**. See [LICENSE.md](LICENSE.md).
