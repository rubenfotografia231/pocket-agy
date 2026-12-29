---
name: android-media-and-system
description: Control Android media playback, audio volume streams, screen brightness, Wi-Fi/Mobile Data/Bluetooth radios, Do Not Disturb, battery/thermal diagnostics, clipboard, and wake/sleep/navigation keys via self-ADB.
---

# Android Media, Audio, Radios & System

## 1. Media Playback & Active Sessions

- Play / Pause: `adb shell input keyevent KEYCODE_MEDIA_PLAY_PAUSE`
- Play / Pause explicitly: `KEYCODE_MEDIA_PLAY` / `KEYCODE_MEDIA_PAUSE`
- Next / Previous track:
  ```bash
  adb shell input keyevent KEYCODE_MEDIA_NEXT
  adb shell input keyevent KEYCODE_MEDIA_PREVIOUS
  ```
- Inspect what is currently playing (app, state, track metadata):
  ```bash
  adb shell dumpsys media_session | head -n 50
  ```

## 2. Volume Streams

Android separates audio into numbered streams (`0` voice call, `2` ring, `3` media/music, `4` alarm, `5` notification):
- Hardware volume buttons:
  ```bash
  adb shell input keyevent KEYCODE_VOLUME_UP
  adb shell input keyevent KEYCODE_VOLUME_DOWN
  adb shell input keyevent KEYCODE_VOLUME_MUTE
  ```
- Set exact stream volume (Android 10+):
  ```bash
  # Media volume (typically 0–15; check max with --show)
  adb shell cmd media_session volume --stream 3 --set 8
  # Alarm volume
  adb shell cmd media_session volume --stream 4 --set 6
  ```
- Query current audio/volume state:
  ```bash
  adb shell dumpsys audio | grep -A 6 "STREAM_MUSIC"
  ```

## 3. Screen Brightness & Display Timeout

- Read current brightness (0–255):
  ```bash
  adb shell settings get system screen_brightness
  ```
- Disable auto-brightness (`0`) and set manual brightness (`0–255`):
  ```bash
  adb shell settings put system screen_brightness_mode 0
  adb shell settings put system screen_brightness 140
  ```
- Re-enable auto-brightness (`1`):
  ```bash
  adb shell settings put system screen_brightness_mode 1
  ```
- Screen timeout in milliseconds (e.g., 60s = `60000`):
  ```bash
  adb shell settings put system screen_off_timeout 60000
  ```

## 4. Wi-Fi, Mobile Data, Bluetooth & Do Not Disturb

- **Wi-Fi:**
  ```bash
  adb shell svc wifi enable
  adb shell svc wifi disable
  ```
  > Caution: Disabling Wi-Fi drops Wireless Debugging unless `adb tcpip 5555` is active!
- **Mobile Data:**
  ```bash
  adb shell svc data enable
  adb shell svc data disable
  ```
- **Bluetooth:**
  ```bash
  adb shell svc bluetooth enable
  adb shell svc bluetooth disable
  ```
- **Do Not Disturb (Zen Mode):**
  ```bash
  # Check state (0=off, 1=priority, 2=total silence, 3=alarms only)
  adb shell settings get global zen_mode
  # Toggle DND via notification service
  adb shell cmd notification set_dnd on
  adb shell cmd notification set_dnd off
  adb shell cmd notification set_dnd alarms
  ```

## 5. Battery & Thermal Diagnostics

- Battery level, health, charging status, voltage, and temperature (in tenths of °C, e.g. `345` = 34.5°C):
  ```bash
  adb shell dumpsys battery
  ```
- Thermal throttling / skin temperature status:
  ```bash
  adb shell dumpsys thermalservice
  ```
- Quick one-line health summary:
  ```bash
  adb shell dumpsys battery | grep -E 'level:|status:|temperature:|AC powered|USB powered'
  ```

## 6. Clipboard & Power / Navigation Keys

- Read/write clipboard note: Android 10+ restricts background clipboard reads (`cmd clipboard` may require foreground focus or privileged shell). For reliable cross-app text transfer, paste via `pocket-type "<text>"` into the focused field or write to `/root/shared/clip.txt`.
- Check screen power state:
  ```bash
  adb shell dumpsys power | grep -E 'Display Power:|mWakefulness='
  ```
- Wake / Sleep / Power / Navigation keys:
  ```bash
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell input keyevent KEYCODE_SLEEP
  adb shell input keyevent KEYCODE_HOME
  adb shell input keyevent KEYCODE_BACK
  adb shell input keyevent KEYCODE_APP_SWITCH
  ```
