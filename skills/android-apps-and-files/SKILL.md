---
name: android-apps-and-files
description: Trigger Android Intents (am start for alarms, timers, URLs, maps, calendar, dialer, share sheets, settings panels, camera) and manage user files cleanly via /root/shared (/sdcard/PocketAGY) and /sdcard.
---

# Android Intents, Apps & Shared Files

Prefer direct Android Intents (`am start`) over slow UI navigation whenever a task maps to a system action.

## 1. Common Android Intents (`adb shell am start`)

Add `--display <displayId>` when launching onto Samsung DeX (default is phone `0`).

### Alarms & Timers
- **Set an alarm (07:30, skip UI confirmation):**
  ```bash
  adb shell am start -a android.intent.action.SET_ALARM \
    --ei android.intent.extra.alarm.HOUR 7 \
    --ei android.intent.extra.alarm.MINUTES 30 \
    --es android.intent.extra.alarm.MESSAGE "Standup" \
    --ez android.intent.extra.alarm.SKIP_UI true
  ```
- **Start a countdown timer (300 seconds = 5 min):**
  ```bash
  adb shell am start -a android.intent.action.SET_TIMER \
    --ei android.intent.extra.alarm.LENGTH 300 \
    --es android.intent.extra.alarm.MESSAGE "Tea" \
    --ez android.intent.extra.alarm.SKIP_UI true
  ```

### URLs, Maps & Navigation
- **Open a URL in the default browser:**
  ```bash
  adb shell am start -a android.intent.action.VIEW -d "https://github.com"
  ```
- **Search Maps / Geo location:**
  ```bash
  adb shell am start -a android.intent.action.VIEW -d "geo:0,0?q=Coffee+near+me"
  ```
- **Turn-by-turn navigation (Google Maps):**
  ```bash
  adb shell am start -a android.intent.action.VIEW -d "google.navigation:q=Airport"
  ```

### Calendar, Dialer, Share Sheets & Camera
- **Create a Calendar event (epoch ms for beginTime/endTime):**
  ```bash
  adb shell am start -a android.intent.action.INSERT \
    -d "content://com.android.calendar/events" \
    --es title "Design Review" \
    --es eventLocation "Room 4B" \
    --el beginTime 1767013200000 \
    --el endTime 1767016800000
  ```
- **Open Dialer pre-filled (safe—does not place call without user tap):**
  ```bash
  adb shell am start -a android.intent.action.DIAL -d "tel:+15550199"
  ```
- **Open Android Share Sheet with plain text:**
  ```bash
  adb shell am start -a android.intent.action.SEND \
    -t "text/plain" \
    --es android.intent.extra.TEXT "Check out Pocket AGY!"
  ```
- **Open Camera (photo or video mode):**
  ```bash
  adb shell am start -a android.media.action.STILL_IMAGE_CAMERA
  adb shell am start -a android.media.action.VIDEO_CAMERA
  ```

### System Settings Panels
```bash
adb shell am start -a android.settings.WIFI_SETTINGS
adb shell am start -a android.settings.BLUETOOTH_SETTINGS
adb shell am start -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS
adb shell am start -a android.settings.SOUND_SETTINGS
adb shell am start -a android.settings.DISPLAY_SETTINGS
adb shell am start -a android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION
```

## 2. Shared Storage Workflows (`/root/shared` ↔ `/sdcard/PocketAGY`)

Pocket AGY bind-mounts `/sdcard/PocketAGY` directly to `/root/shared` inside `proot` (when storage permission is granted in **Settings → ADB & Files**).

- **Zero-copy handoff to user:** Write reports, exported PNGs, APKs, or markdown summaries directly to `/root/shared/`:
  ```bash
  ls -la /root/shared
  cp /tmp/report.md /root/shared/report.md
  ```
  The user can immediately open it on Android via **Files → Internal storage → PocketAGY** (or tap **Open Shared Folder** in Pocket AGY Settings).
- **Inspecting other phone folders (`/sdcard/Download`, `/sdcard/DCIM`):**
  ```bash
  ls -lh /sdcard/Download /sdcard/DCIM/Camera
  ```
  Or via ADB if scoped permissions restrict direct read:
  ```bash
  adb shell ls -lh /sdcard/Download
  adb pull /sdcard/Download/document.pdf /tmp/document.pdf
  adb push /tmp/summary.txt /sdcard/Download/summary.txt
  ```
- **Trigger MediaScanner** after saving images/videos to `/sdcard/PocketAGY` so Gallery apps index them right away:
  ```bash
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/PocketAGY/output.png"
  ```
