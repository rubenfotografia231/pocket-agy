# Pocket AGY v2.0 — Android Skills Guide

> **Unofficial / Trademark Disclaimer:** Pocket AGY is an independent open-source host wrapper and is **not** affiliated with, endorsed by, or sponsored by Google LLC. "Google" and "Antigravity" are trademarks of Google LLC.

Pocket AGY v2.0 ships with **6 battle-tested on-device Android Skills** that turn an ARM64 CLI agent (`agy`) inside Ubuntu 24.04 `proot` into a reliable Phone & Samsung DeX operator—with zero Termux and zero PC required.

---

## 1. What Are Android Skills & Progressive Disclosure?

Instead of stuffing every ADB flag, DeX rule, and Intent syntax into a massive system prompt on every message, Pocket AGY uses the open **Agent Skills (`SKILL.md`)** standard with **progressive disclosure**:

1. **Discovery (~50 tokens per skill):** At session start, `agy` reads only the YAML frontmatter (`name` and `description`) of every `SKILL.md` inside `~/.gemini/config/skills/`.
2. **Activation on demand:** When your prompt matches a skill (e.g., *"open Spotify on DeX"*, *"set a 7 AM alarm"*, *"run a `/swarm` to audit logs"*), the agent loads the full `SKILL.md` body for just the skills it needs.
3. **Zero context bloat:** Your phone's context window and token budget stay lean while keeping complex Android edge cases (Samsung `--user 0`, Unicode typing, dual-display routing, `proot` `$TMPDIR`) one read away.

---

## 2. Built-in Skills Overview & Auto-Sync

When Pocket AGY installs or refreshes the engine (or when you tap **Sync** in Settings), the built-in skills are automatically synced into `/root/.gemini/config/skills/<skill-name>/SKILL.md` inside `proot`:

| Skill | Folder | What It Unlocks |
| :--- | :--- | :--- |
| **Phone Control** | `android-phone-control` | Exact UI tapping via `pocket-tap-text "<label>"` or `uiautomator dump`, safe Unicode/emoji typing via `pocket-type`, clean screenshots (overlay auto-suspends & flashes white), notifications, Samsung `--user 0` package rule, `displayId=0` default. |
| **Media & System** | `android-media-and-system` | Media play/pause/skip, volume streams (`--stream 3`, alarms, ring), brightness & timeout, Wi-Fi/Data/Bluetooth toggles, Do Not Disturb, battery & thermal diagnostics, wake/sleep/navigation keys. |
| **Apps & Files** | `android-apps-and-files` | Fast Android Intents (`am start` for alarms, timers, URLs, Maps, Calendar, Dialer, Share sheets, Settings panels, Camera) + zero-copy `/root/shared` (`/sdcard/PocketAGY`) workflows. |
| **DeX Workspace** | `android-dex-workspace` | Samsung DeX & Android Desktop Mode: logical vs. SurfaceFlinger physical display IDs, `am start --display <id>`, `input -d <id>`, freeform window resizing, keyboard shortcuts, never mutating rotation lock (`accelerometer_rotation`). |
| **Command Runner** | `android-command-runner` | ARM64 Ubuntu 24.04 `proot` mastery: Python/Git/Node/`curl` workflows, piping `adb shell` output into `grep`/`awk`/`jq`, background jobs without `systemd`, `/tmp` vs `$TMPDIR` pitfalls, disk/RAM checks. |
| **Agent Swarms** | `android-agent-swarms` | Multi-agent `/teamwork` & `/swarm` orchestration on mobile: splitting UI operator vs. researcher vs. builder roles, `ConversationService` (`CreateConversation`/`ListConversations`), 2–4 concurrent agent budget, collision-free `/root/shared` handoffs. |

---

## 3. Installing Community Skills (in Terminal or `proot`)

Any community `SKILL.md` repository or skill pack can be added directly inside Pocket AGY's **Terminal Runner** or via an `agy` prompt—for example, UI/design skills like **`generative-ui`**, **`frontend-design`**, and **`ui-ux-pro-max`**:

### Option A: Clone from GitHub inside Pocket AGY Terminal
```bash
# 1. Ensure git is available inside proot
apt-get update && apt-get install -y --no-install-recommends git

# 2. Clone a skills repo into a scratch folder
mkdir -p /tmp/community-skills && cd /tmp/community-skills
git clone <COMMUNITY_SKILLS_REPO_URL> repo

# 3. Copy the skill folder(s) into ~/.gemini/config/skills/
mkdir -p ~/.gemini/config/skills
cp -r repo/skills/generative-ui ~/.gemini/config/skills/
cp -r repo/skills/frontend-design ~/.gemini/config/skills/
cp -r repo/skills/ui-ux-pro-max ~/.gemini/config/skills/

# 4. Verify each skill has a valid SKILL.md
ls -la ~/.gemini/config/skills/*/SKILL.md
```

### Option B: Copy from `/sdcard/PocketAGY`
If you downloaded a skill ZIP/folder on your phone browser:
1. Extract it into **Internal storage → PocketAGY** (`/sdcard/PocketAGY`).
2. Inside Pocket AGY Terminal, copy it from `/root/shared`:
   ```bash
   cp -r /root/shared/my-downloaded-skill ~/.gemini/config/skills/
   ```
3. Start a new `agy` session (or ask `agy` to list its available skills) to verify discovery.

---

## 4. Tutorial: Write Your Own Custom Android `SKILL.md`

Let's build a real-world **`morning-dex-routine`** skill that dims or adjusts volume, opens Spotify on Samsung DeX (leaving your phone screen free), checks battery/weather, and drops a daily brief into `/root/shared`.

### Step 1: Create the skill directory
```bash
mkdir -p ~/.gemini/config/skills/morning-dex-routine
```

### Step 2: Write `SKILL.md` with YAML frontmatter
```bash
cat <<'EOF' > ~/.gemini/config/skills/morning-dex-routine/SKILL.md
---
name: morning-dex-routine
description: Run the user's morning desk routine on Samsung DeX — set media volume, launch Spotify onto the DeX display, check battery and unread notifications, and save a brief to /root/shared.
---

# Morning DeX Routine

## Steps
1. **Check battery & thermals:**
   `adb shell dumpsys battery | grep -E 'level:|status:|temperature:'`
2. **Set comfortable morning media volume (level 6/15):**
   `adb shell cmd media_session volume --stream 3 --set 6`
3. **Find the DeX logical display ID (do not touch phone `displayId=0`):**
   `DEX_ID=$(adb shell dumpsys display | grep -E 'mDisplayId=' | grep -v 'mDisplayId=0' | head -n1 | sed -nE 's/.*mDisplayId=([0-9]+).*/\1/p')`
4. **Launch Spotify onto DeX (fallback to phone `0` if DeX is unplugged):**
   ```bash
   TARGET_DISPLAY="${DEX_ID:-0}"
   ACT=$(adb shell cmd package resolve-activity --brief com.spotify.music | tail -n 1 | tr -d '\r')
   adb shell am start --display "$TARGET_DISPLAY" -n "$ACT"
   ```
5. **Summarize priority notifications** (`adb shell dumpsys notification --noredact | grep -E 'pkg=|android\.title=' | head -n 20`) and save a morning checklist to `/root/shared/morning-brief.md`.
EOF
```

### Step 3: Test it
Open Pocket AGY and run:
> *"Run my morning DeX routine."*

`agy` matches the frontmatter description, loads `morning-dex-routine/SKILL.md`, executes the steps, and only lights up the DeX border when targeting DeX!

---

## 5. Troubleshooting Tips

| Issue | Fix |
| :--- | :--- |
| **`adb devices` is empty or `offline`** | Open **Pocket AGY → Settings → ADB & Files** and tap **Reconnect**. If on Mobile Data, ensure **Enable Mobile-Data ADB (`tcpip 5555`) & Anti-Kill** was run since your last reboot. |
| **Samsung Dual Messenger clones an app** | Always pass `--user 0` on `adb install --user 0 -r ...` and `adb shell pm uninstall --user 0 <pkg>`. |
| **Spaces, quotes, or emoji vanish when typing** | Never use raw `adb shell input text` for complex strings—use `pocket-type "Your text 🚀"` after tapping the target input box. |
| **"Blocked by Pocket AGY App Access Control"** | Open **Settings → Apps** and enable the target package in your allowlist (or toggle off **Restrict agent to selected apps only**). |
| **`/root/shared` is empty or permission denied** | Open **Settings → ADB & Files** and grant **All Files Access** so `/sdcard/PocketAGY` mounts cleanly into `/root/shared`. |
| **Screenshots show a stuck border** | Keep **Flash white frame when taking screenshots** enabled in **Settings → Overlay**; the overlay suspends during `screencap`/`uiautomator` and flashes pure white afterward. |
