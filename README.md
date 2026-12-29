<div align="center">

# Pocket AGY

**Bare-metal Native Android ARM64 Antigravity Desktop Hub, Multi-Agent Swarms, Terminal Runner, In-App Auto-Updater & Zero-PC Phone/DeX Control.**

[![Version](https://img.shields.io/badge/version-2.0.0-8B5CF6?style=for-the-badge)](https://github.com/sombra335/pocket-agy/releases)
[![Platform](https://img.shields.io/badge/Android-8.0%2B%20ARM64-10B981?style=for-the-badge&logo=android&logoColor=white)](https://github.com/sombra335/pocket-agy)
[![Samsung DeX](https://img.shields.io/badge/Samsung%20DeX-Desktop%20Mode-06B6D4?style=for-the-badge)](https://sombra335.github.io/pocket-agy/)
[![License](https://img.shields.io/badge/License-GPLv3-334155?style=for-the-badge)](LICENSE)

[**Live Website**](https://sombra335.github.io/pocket-agy/) · [**Download APK**](https://github.com/sombra335/pocket-agy/releases/latest) · [**Android Skills Guide**](docs/ANDROID_SKILLS_GUIDE.md) · [**Creator & Launch Kit**](docs/LAUNCH_CONTENT_KIT.md)

</div>

> **Unofficial / Trademark Disclaimer:** Pocket AGY is an independent open-source Android host wrapper licensed under GPLv3 and is **not** affiliated with, endorsed by, or sponsored by Google LLC. "Google" and "Antigravity" are trademarks of Google LLC. This repository contains **no** proprietary Google binaries or source code; when you run setup on your device, official tools are fetched directly from Google's servers subject to Google's Terms of Service.

---

## Live App Screenshots

Captured directly on a Samsung Galaxy S24 Ultra running **Pocket AGY v2.0.0**:

| Onboarding & Quickstart | Interactive 60s Tour | Swarms & Agent View |
| :---: | :---: | :---: |
| <img src="docs/screenshots/01-welcome.png" alt="Pocket AGY v2.0 Welcome Screen" width="240" /> | <img src="docs/screenshots/02-quickstart.png" alt="Pocket AGY Quickstart Tour" width="240" /> | <img src="docs/screenshots/03-swarms.png" alt="Pocket AGY Swarms and Agent View" width="240" /> |

| Built-in Command Runner | Local Desktop Hub & Settings | Glowing Control Overlay + Stop Pill |
| :---: | :---: | :---: |
| <img src="docs/screenshots/04-terminal.png" alt="Pocket AGY ARM64 Command Runner" width="240" /> | <img src="docs/screenshots/05-settings-agent.png" alt="Pocket AGY Settings and Hub Mode" width="240" /> | <img src="docs/screenshots/06-overlay-frame.png" alt="Pocket AGY Per-Display Glowing Control Border" width="240" /> |

---

## What's New in v2.0

- **100% Bare-Metal Native Android ARM64 Engine (Zero Ubuntu, Zero `proot`)**: Downloads & SHA-512 verifies Google's official Android Bionic ARM64 `agy` binary directly alongside native Bionic ARM64 `adb` v34.0.0 — executing natively via `/system/bin/linker64` with **zero `proot` ptrace overhead, zero `apt-get` freezes, ~10× faster startup**, and seamless OAuth token migration from v1.x.
- **Local Desktop Hub (`agy --hub`) + Auto-Heal Watchdog**: Boots the full Antigravity Desktop Web Hub directly on `127.0.0.1:4400` for zero-latency streaming, artifacts, and desktop-class UI — with a 1-tap Cloud switcher, optional background PC Remote Access, and an **auto-heal watchdog** + **1-tap Android Battery Exemption** so the host never drops or gets killed in the background.
- **Native Swarms, Agent View & Session Recovery**: Launch `/teamwork` multi-agent swarms, `/goal` autonomous runners, `/plan` architects, `/boost` verifiers, headless CLI runs, or **1-tap `agy --continue` session recovery** directly from a sleek Synapse Dark modal sheet.
- **Built-in ARM64 Command Runner (`>_`)**: Run native `agy`, `adb`, `/system/bin/sh`, `toybox`, `pocket-tap-text`, and `pocket-type` directly on bare metal with live streaming output, quick-action chips, copy/clear/kill controls, and hardware arrow-key history on DeX.
- **In-App GitHub Releases Auto-Updater**: Automatically checks GitHub Releases every 12h (or manually in Settings), displays release notes & APK size, downloads with progress, and installs directly via Android's native `PackageInstaller` Session API.
- **Touch & Overlay Control System Overhaul**:
  - **Auto-Suspend Before Capture**: Suspends the overlay and 60fps animators right before `screencap` and `uiautomator dump`, preventing `waitForIdle()` hangs and keeping screenshots 100% clean.
  - **Auto Touch-Passthrough**: Briefly makes the floating Stop pill touch-transparent during `adb shell input tap/swipe` so the agent can never accidentally tap its own Stop button.
  - **Per-Display DPI Calibration**: Uses target-display `DisplayMetrics` density so borders and pills scale crisply on both high-DPI phones and low-DPI Samsung DeX monitors.
  - **Safe Corner Anchor + Bounds Clamping**: Anchors the draggable Stop pill at `TOP | END` (away from top-center search bars), clamps drag coordinates inside the screen, and separates drag gestures from Stop taps via touch-slop detection.
- **1-Tap Auto-Open Google Login**: Built-in native `xdg-open` shim + WebView OAuth interceptor automatically opens Google Sign-In in your system browser (zero manual copy-paste of login links!).
- **Live `5h` & `7d` Quota Pill + Clipboard Image/Text Paste**: Minimalist `5h · 7d` usage indicator on the top bar (tap for full Gemini & Claude/GPT breakdown), **📋 Paste** button to drop the latest Android clipboard image (screenshots/photos) or text directly into the workspace (`Ctrl+Shift+V` on DeX), and **📁 Files** quick-open on top.
- **Uncluttered Full-Width Phone & Samsung DeX Ergonomics**: Zero side-panel clutter — 100% full-width workspace with a crisp single-row top bar, thumb-zone bottom dock on phones (`< 540dp`), and full DeX keyboard shortcuts (`Ctrl+K`, `Ctrl+M`, `Ctrl+T`, `Ctrl+Shift+V`, `Ctrl+R`, `Ctrl+,`, `Esc`) + drag-and-drop.
- **Safe `GEMINI.md` Self-Awareness**: Automatically teaches the agent its full Android/DeX capabilities inside `<!-- POCKET-AGY:START --> ... <!-- POCKET-AGY:END -->` markers while preserving 100% of any user-authored `GEMINI.md` rules outside the markers.
- **6 Pre-Installed Android Skills + Helpers**: Bundles `pocket-tap-text`, `pocket-type`, and 6 specialized Android/DeX/Swarm skills auto-synced to `~/.gemini/config/skills/`.
- **Interactive Quickstart & 6s Demo Showcase**: Built-in 4-step tour for new users plus a 1-tap 6-second overlay showcase designed for demos and short-form videos.

---

## Architecture

```mermaid
flowchart LR
    UI["Phone Dock / Samsung DeX Rail<br/>(Native Android UI + Keyboard Shortcuts)"]
    WV["Optimized WebView Workspace<br/>(Local Hub :4400 or Cloud)"]
    SV["DaemonService + Auto-Heal Watchdog<br/>(Foreground Host + Overlay HTTP :18765)"]
    PR["Bare-Metal Android ARM64 Runtime<br/>(Official Bionic agy, native adb v34, sh, helpers)"]
    ADB["Local Self-ADB (127.0.0.1:5555)<br/>(Auto-Suspend Capture + Allowlist)"]
    OV["ControlOverlayManager<br/>(Per-Display DPI Border + Safe Stop Pill)"]

    UI --> WV
    UI --> SV
    SV --> PR
    PR -->|"agy --hub :4400"| WV
    PR -->|"Wrapped native adb + 6 Skills"| ADB
    ADB -->|"Suspend / Touch-Pause / White Flash"| OV
```

---

## Phone vs. Samsung DeX Experience

| Capability | Compact Phone (`< 540dp`) | Samsung DeX / Tablet (`>= 540dp`) |
| :--- | :--- | :--- |
| **Workspace Engine** | Local Desktop Hub (`:4400`) or Cloud with mobile touch CSS | Full Local Desktop Hub with custom dark scrollbars |
| **Navigation Chrome** | Clean top bar (`●`, `Hub`, `5h·7d`, `📋`, `📁`, `⚙`) + 4-button thumb bottom dock | Full-width workspace + single-row desktop top bar (zero side-panel clutter) |
| **Swarms & Terminal** | Full-height native modal sheets | Resizable centered desktop sheets + arrow-key history |
| **Keyboard & Clipboard** | 1-tap `📋` image/text clipboard paste + slash-command picker | `Ctrl+K` Cmds · `Ctrl+M` Swarms · `Ctrl+T` Terminal · `Ctrl+Shift+V` Paste Image/Text · `Ctrl+R` Reload · `Ctrl+,` Settings · Drag & Drop |
| **Control Overlay** | Phone DPI scaled (`displayId=0`) | DeX monitor DPI scaled independently (never alters rotation lock) |

---

## 2-Minute Zero-PC Quickstart

1. **Install APK**: Download **`pocket-agy-v2.0.0-arm64.apk`** from [**Releases**](https://github.com/sombra335/pocket-agy/releases/latest) and install it on any ARM64 Android 8.0+ device.
2. **Install Native Engine (~15s)**: Open **Pocket AGY** and tap **Install Engine** — downloads & SHA-512 verifies Google's official Android ARM64 `agy` binary + native `adb` v34.0.0 + 6 Android Skills directly on bare metal (zero Ubuntu, zero `proot`, zero `apt-get`).
3. **Sign In**: Tap **Sign in with Google**, choose your account in the browser, and paste the authorization code to verify.
4. **Launch Desktop Hub**: Tap **Launch Desktop Hub Workspace** — your local Antigravity Hub boots on `127.0.0.1:4400`.

### Optional: Full Phone & DeX Control (Zero-PC Wireless ADB)

1. Open **Settings → ADB & Files** inside Pocket AGY.
2. Tap **Start Wireless Pairing** → enable **Wireless debugging** → tap **Pair device with pairing code**.
3. Pull down your notification shade, type the **6-digit code** inline, and tap **Send** (ports auto-detect via mDNS).
4. Tap **Enable Mobile-Data Control (No Wi-Fi needed)** to switch self-ADB to `127.0.0.1:5555` and disable Android's Phantom Process Killer so automation keeps running even on cellular data (until reboot).

---

## 6 Pre-Installed Android Skills

Pocket AGY automatically installs and syncs 6 on-device skills into `~/.gemini/config/skills/` (also browsable in [`skills/`](skills/)). Read the full [**Android Skills Guide**](docs/ANDROID_SKILLS_GUIDE.md) to install community skills like `generative-ui`, `frontend-design`, and `ui-ux-pro-max`, or build your own!

| Skill | Purpose |
| :--- | :--- |
| [`android-phone-control`](skills/android-phone-control/SKILL.md) | Deterministic UI tapping (`pocket-tap-text`), safe text entry (`pocket-type`), clean `screencap`, notifications, and Samsung `--user 0` rules |
| [`android-media-and-system`](skills/android-media-and-system/SKILL.md) | Media playback, stream volume, brightness, Do Not Disturb, Wi-Fi/Data/Bluetooth toggles, battery & thermal diagnostics |
| [`android-apps-and-files`](skills/android-apps-and-files/SKILL.md) | Direct Android Intents (alarms, timers, maps, URLs, settings panels, camera) and zero-copy `/sdcard/PocketAGY` (`/root/shared`) file exchange |
| [`android-dex-workspace`](skills/android-dex-workspace/SKILL.md) | Samsung DeX logical/physical display discovery, multi-display app launches, DeX-only input routing, and dual-screen workflows |
| [`android-command-runner`](skills/android-command-runner/SKILL.md) | Running ARM64 Linux shell, `git`, Python, and self-ADB pipelines cleanly inside `proot` |
| [`android-agent-swarms`](skills/android-agent-swarms/SKILL.md) | Coordinating parallel `/teamwork` multi-agent swarms on mobile with single-UI-operator safety and RAM/thermal guardrails |

---

## Building from Source

Pocket AGY has **zero Gradle overhead** — it compiles directly with `aapt2`, `javac`, `d8`, and `apksigner` in ~10 seconds on a PC or **directly on your Android phone in Termux**.

### Linux / macOS / On-Device Termux

```bash
chmod +x build.sh
./build.sh
```

### Windows (PowerShell + Android SDK)

```powershell
.\build.ps1
```

### Installing via ADB

On Samsung devices, always pass `--user 0` to prevent Dual Messenger duplication:

```bash
adb install --user 0 -r ./dist/pocket-agy-v2.0.0-arm64.apk
```

---

## Contributing & License

- Issues, pull requests, custom Android skills, and DeX UX improvements are welcome!
- Want to share Pocket AGY demos on Instagram Reels, TikTok, or X? Check out the [**Creator & Launch Content Kit**](docs/LAUNCH_CONTENT_KIT.md) and try the built-in **Demo (6s)** button in **Settings → Overlay**.
- Licensed under the [**GNU General Public License v3.0 (GPLv3)**](LICENSE). See [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) for bundled open-source ARM64 `proot` and dependency attributions.
