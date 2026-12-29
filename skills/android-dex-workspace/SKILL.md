---
name: android-dex-workspace
description: Master Samsung DeX and Android Desktop Mode — discover logical & SurfaceFlinger display IDs, launch apps onto DeX, route input and screenshots to the right display, manage freeform windows, preserve phone rotation lock, and run dual-screen workflows.
---

# Samsung DeX & Android Desktop Mode

Pocket AGY renders its glowing screen-control frame **only on the active target display** (Phone `displayId=0` OR DeX—never both at once) and never mutates rotation lock.

## 1. Discover Logical & Physical Display IDs

Android uses **two different ID namespaces** depending on the tool:

1. **Logical Display IDs** (used by `am start --display <id>` and `input -d <id>`):
   ```bash
   adb shell dumpsys display | grep -E 'mDisplayId=|DisplayDeviceInfo|app [0-9]+ x [0-9]+'
   ```
   - `mDisplayId=0` is always the built-in Phone screen.
   - Samsung DeX / external monitor usually appears as `mDisplayId=2`, `mDisplayId=7`, etc. (look for `HDMI`, `DeX`, or `1920 x 1080` / `2560 x 1440`).

2. **Physical SurfaceFlinger Display IDs** (used by `screencap -d <physId>`):
   ```bash
   adb shell dumpsys SurfaceFlinger --display-id
   ```
   Output shows large 64-bit/long IDs (e.g. `4619827259835644672` for primary, `4619827540095559171` for external/DeX).

## 2. Launching & Routing UI on DeX

- **Launch an app directly onto DeX (`<logicalId>`):**
  ```bash
  adb shell am start --display <logicalId> -n <package>/<activity>
  # Or launch by resolved main activity:
  adb shell monkey -p <package> -c android.intent.category.LAUNCHER 1 # (runs on default unless resolved)
  ```
  To resolve a package's launcher activity cleanly for `--display`:
  ```bash
  ACT=$(adb shell cmd package resolve-activity --brief <package> | tail -n 1 | tr -d '\r')
  adb shell am start --display <logicalId> -n "$ACT"
  ```
- **Route taps, swipes, and keys to DeX:**
  ```bash
  adb shell input -d <logicalId> tap <x> <y>
  adb shell input -d <logicalId> swipe <x1> <y1> <x2> <y2> 300
  adb shell input -d <logicalId> keyevent KEYCODE_ENTER
  ```
- **Capture DeX screen cleanly:**
  ```bash
  adb shell screencap -d <physId> -p /data/local/tmp/dex.png && adb pull /data/local/tmp/dex.png /tmp/dex.png
  ```
  Remember: `uiautomator dump` captures the active/focused window hierarchy; verify which display owns focus via `adb shell dumpsys window displays | grep -E 'Display:|mCurrentFocus'`.

## 3. Freeform Window Management & Shortcuts

- Inspect visible windows & bounds on DeX:
  ```bash
  adb shell dumpsys activity containers | grep -E 'Display|Task|bounds='
  ```
- Resize a task's freeform window bounds (`left top right bottom` in px):
  ```bash
  adb shell am task resize <taskId> 100 80 1280 900
  ```
- Useful DeX keyboard shortcuts via `input -d <logicalId>`:
  - App drawer / Launcher: `KEYCODE_META_LEFT` or `KEYCODE_HOME`
  - Close / Back: `KEYCODE_ESCAPE` or `KEYCODE_BACK`
  - Page scroll: `KEYCODE_PAGE_DOWN` / `KEYCODE_PAGE_UP`

## 4. Rotation Lock & Dual-Screen Rules

- **NEVER mutate `accelerometer_rotation`** or `user_rotation` when controlling Phone or DeX. Pocket AGY's overlay sets `SCREEN_ORIENTATION_UNSPECIFIED` specifically so it never forces portrait/landscape flips.
- **Dual-Screen Isolation:**
  - **Control DeX, keep Phone untouched:** Pass `--display <logicalId>` on every `am start` and `-d <logicalId>` on every `input` command. The Pocket AGY border lights up only on the DeX monitor with the `DeX ·` status pill, leaving the user's phone screen free.
  - **Control Phone, keep DeX untouched:** Omit or pass `0` (`displayId=0`).
