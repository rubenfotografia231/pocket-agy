# Pocket AGY

> **Unofficial / Trademark Disclaimer:** Pocket AGY is an independent open-source Android host wrapper and is **not** affiliated with, endorsed by, or sponsored by Google LLC. "Google" and "Antigravity" are trademarks of Google LLC. This repository contains **no** proprietary Google binaries or source code; when you run setup on your device, official tools are fetched directly from Google's servers subject to Google's Terms of Service.

Pocket AGY lets you run an ARM64 Linux CLI agent (`agy`) locally on an Android phone or Samsung DeX setup—with **no Termux or external PC required**.

## Features

- **100% Self-Contained Host:** Bundles open-source ARM64 `proot` binaries (`lib/arm64-v8a/`) and installs a lightweight Ubuntu 24.04 ARM64 base + `adb` + `agy` inside the app's private storage (~35 MB) with a visual progress bar.
- **Dynamic Device Identity:** Automatically registers your phone's real device name (customizable in Settings) instead of `localhost`.
- **Responsive Phone & DeX UI:** Adapts between compact portrait phone screens (safe-area insets, compact header pills) and desktop/Samsung DeX windows.
- **PC-Like Foreground Lifecycle:** Starts the local remote-control foreground service when opened and cleanly stops it when closed (toggleable in Settings).
- **Wi-Fi & Mobile Data:** Works over both Wi-Fi and Mobile Data.
- **Per-Display Screen Control Overlay (Phone or DeX):** Displays a border **only on the active screen being controlled** (Phone `displayId=0` by default, or Samsung DeX when targeted—without altering rotation lock). Features **alternating color + lighter-color perimeter segments** that spin clockwise or anticlockwise (configurable as `Auto (CW/CCW)`, `Clockwise`, or `Anticlockwise`) while acting or thinking, a **pure white flash** whenever taking screenshots or reading the UI tree, plus a **touch-draggable floating Status + Emergency Stop pill**.
- **Organized 4-Tab Settings (Synapse Dark UI):** Cleanly grouped into **Agent**, **Overlay**, **Apps**, and **ADB & Files**, including an **App Access Control** allowlist, live storage-access status badge, and Samsung/Android file-manager fallbacks for `/sdcard/PocketAGY`.
- **Inline Notification Pairing:** Sends a DroidDeck-style notification with inline `RemoteInput` so you can type the 6-digit Wireless Debugging pairing code directly from the notification shade without leaving Developer Options.
- **Shared Phone Folder (`/sdcard/PocketAGY`):** Exposes `/sdcard/PocketAGY` directly inside `proot` at `/root/shared` so both you and Pocket AGY can easily save, share, and open files, with a quick-open shortcut in Settings.
- **Built-in Android Skills:** Automatically installs 3 on-device skills (`android-phone-control`, `android-media-and-system`, `android-apps-and-files`) alongside `~/.gemini/GEMINI.md` for exact `uiautomator` tapping, DeX display routing, media/volume/brightness, alarms/timers, and `/sdcard` access.
- **Auto-Accept & Permission Controls:** Configure `agy` command execution (`Auto-Accept`, `Ask Review`, `Strict`), file edits (`accept-edits`), plan reviews, and outside-workspace access directly in Settings.
- **Wireless ADB Discovery & Self-Control:** Includes an in-app step-by-step Wireless Debugging tutorial, automatic mDNS port discovery (`NsdManager`), and network-change auto-reconnect.

## 5-Minute Setup (100% Zero-PC)

1. Download **`pocket-agy-v1.5.0-arm64.apk`** from **Releases** and install it on any ARM64 Android phone (Android 8.0+).
2. Open **Pocket AGY** and tap **Install Engine** (~35 MB download).
3. Tap **Sign in with Google**, select your account in the browser, and paste the authorization code to verify.
4. Tap **Launch Workspace**.

### Optional: Full Phone Control & Mobile Data (No PC Required)
1. Open **Settings → Phone Control (Wireless ADB)** inside Pocket AGY.
2. Tap **Open Developer Options** (Split Screen or DeX side-by-side helps), enable **Wireless debugging**, and tap **Pair device with pairing code**.
3. Ports auto-detect in Settings — enter the 6-digit code and tap **Pair & Connect Phone Control**.
4. Tap **Enable Mobile-Data ADB (tcpip 5555) & Anti-Kill** (tap *Always allow* if prompted, then **Reconnect**). This disables Android's Phantom Process Killer and keeps self-ADB active on `127.0.0.1:5555` even when switching off Wi-Fi to Mobile Data (until reboot).

## Building from Source (Windows + Android SDK)

Requires JDK 11+ and Android SDK (`build-tools` + `platforms`) installed locally:

```powershell
.\build.ps1
```

The signed APK is output to `dist\pocket-agy-v<version>-arm64.apk`. On Samsung devices, install with `--user 0` to avoid Dual Messenger duplication:

```powershell
adb install --user 0 -r .\dist\pocket-agy-v1.5.0-arm64.apk
```

## License

Licensed under the [GNU General Public License v3.0](LICENSE). See [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) for attributions and upstream sources of bundled native libraries.
