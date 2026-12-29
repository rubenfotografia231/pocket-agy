---
name: android-phone-control
description: Automate Android UI, inspect screens cleanly, tap exact UI elements via pocket-tap-text or uiautomator, type Unicode safely via pocket-type, read notifications, manage packages with Samsung --user 0 rules, and route commands between Phone (displayId=0) and DeX displays via self-ADB.
---

# Android Phone & UI Control

Use local self-ADB (`127.0.0.1:5555` or active loopback port) to inspect and drive Android UI deterministically.

## 1. Pre-Flight Check & Display Routing Rule

- Verify connection first:
  ```bash
  adb devices
  ```
  If empty or `offline`, reconnect: `adb connect 127.0.0.1:5555`. If multiple targets appear, pass `-s 127.0.0.1:<port>`.
- **Default Display Rule:** Always target the phone display (`displayId=0`) by default unless the user explicitly asks to act on Samsung DeX / an external monitor.
- Never alter `accelerometer_rotation` or force auto-rotate when automating the screen.
- Respect App Access Control: if `/root/.pocket-agy/app_access.conf` has `MODE=allowlist`, only launch/automate packages listed in that file.

## 2. Exact UI Element Tapping (Never Guess Coordinates)

### Fast path: `pocket-tap-text`
When tapping a visible button, tab, or label by exact or partial text/content-desc:
```bash
pocket-tap-text "Allow"
pocket-tap-text "Send"
```
Use `pocket-tap-text` before falling back to manual XML parsing.

### Full hierarchy path: `uiautomator dump`
When you need exact coordinates, structure, resource IDs, or scrollable containers:
```bash
adb shell uiautomator dump /data/local/tmp/ui.xml && adb shell cat /data/local/tmp/ui.xml
```
1. Locate the node by `text="..."`, `content-desc="..."`, or `resource-id="..."`.
2. Read `bounds="[x1,y1][x2,y2]"`.
3. Compute the center `cx = (x1 + x2) / 2`, `cy = (y1 + y2) / 2`.
4. Tap the exact center:
   ```bash
   adb shell input tap <cx> <cy>
   ```
   (Add `-d <displayId>` before `tap` when targeting a secondary display.)

### Scrolling & Swiping
- Scroll down (swipe up): `adb shell input swipe 540 1600 540 600 300`
- Scroll up (swipe down): `adb shell input swipe 540 600 540 1600 300`
- Back / Home / Recents:
  ```bash
  adb shell input keyevent KEYCODE_BACK
  adb shell input keyevent KEYCODE_HOME
  adb shell input keyevent KEYCODE_APP_SWITCH
  ```

## 3. Safe Unicode, Emoji & Space Typing (`pocket-type`)

Standard `adb shell input text` breaks on spaces, quotes, punctuation, and non-ASCII Unicode (accents, CJK, Cyrillic, Arabic, emoji).

- **Always prefer `pocket-type` for text entry:**
  1. Tap the input field first (`pocket-tap-text` or `input tap`).
  2. Type the text cleanly:
     ```bash
     pocket-type "Hello from Pocket AGY! Let's meet at 5:30 PM 🚀"
     ```
- To clear an existing field before typing:
  ```bash
  adb shell input keyevent KEYCODE_MOVE_END
  adb shell input keyevent --longpress KEYCODE_DEL
  ```
- Submit / Enter key: `adb shell input keyevent KEYCODE_ENTER`

## 4. Clean Screenshot Capture

Pocket AGY's screen control overlay automatically suspends during `screencap` and `uiautomator` calls and flashes **pure white** immediately afterward, so the glowing perimeter border never obscures UI screenshots.

```bash
adb shell screencap -p /data/local/tmp/screen.png && adb pull /data/local/tmp/screen.png /tmp/screen.png
```
- Save user-facing screenshots to `/root/shared/` (which maps to `/sdcard/PocketAGY` on the phone) instead of `/tmp`.
- Clean up `/data/local/tmp/screen.png` when capturing repeatedly in loops.

## 5. Apps, Packages & Samsung `--user 0` Rule

- List installed user apps:
  ```bash
  adb shell pm list packages --user 0
  ```
- Launch app cleanly:
  ```bash
  adb shell monkey -p <package_name> -c android.intent.category.LAUNCHER 1
  ```
- Force-stop app:
  ```bash
  adb shell am force-stop <package_name>
  ```
- **Samsung One UI Rule (`--user 0`):** Always pass `--user 0` when installing or uninstalling APKs so Samsung devices never duplicate apps into Dual Messenger (`user 95`):
  ```bash
  adb install --user 0 -r /root/shared/app.apk
  adb shell pm uninstall --user 0 <package_name>
  ```

## 6. Reading Notifications

Inspect active notifications without redaction:
```bash
adb shell dumpsys notification --noredact | grep -E 'pkg=|android\.title=|android\.text=|android\.subText='
```
Keep notification outputs concise and never expose sensitive OTPs/tokens in public logs.
