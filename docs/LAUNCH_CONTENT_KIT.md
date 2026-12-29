# Pocket AGY v2.0 — Public Launch Content Kit

> **Unofficial / Trademark Disclaimer:** Pocket AGY is an independent open-source Android host wrapper and is **not** affiliated with, endorsed by, or sponsored by Google LLC. "Google" and "Antigravity" are trademarks of Google LLC.

Everything you need to record crisp demos and ship Pocket AGY v2.0 across Instagram Reels, TikTok, YouTube Shorts, X/Twitter, Reddit, and Hacker News.

---

## 1. Three Viral 30–45s Video Scripts (Reels / TikTok / Shorts)

### Script A: "My Phone Controls Itself (No PC, No Termux)" — 35s
*Best for: Broad Android / AI audience on Instagram Reels & YouTube Shorts*

| Time | Visual / Shot Cue | Voiceover / On-Screen Text |
| :--- | :--- | :--- |
| **0:00–0:03 (Hook)** | Tight overhead shot of an Android phone on a desk. Pocket AGY's glowing **Blue perimeter border** kicks on and spins clockwise while the phone taps an app on its own. | **VO:** *"I put a full Linux AI agent directly inside an Android APK—no PC, no Termux."* <br>**Text:** `Zero-PC Android AI Agent` |
| **0:03–0:10 (Problem)** | Quick cut to a cluttered laptop + USB cable + Termux error screen (1s B-roll). | **VO:** *"Normally, automating your phone means plugging into a laptop, fighting ADB drivers, or babysitting three terminal apps."* |
| **0:10–0:24 (Demo)** | Split or punch-in: <br>1. Open Pocket AGY **Terminal Runner**, type prompt: *"Check my battery, open Settings, and save a summary to PocketAGY."* <br>2. Screen cuts to live phone UI: border spins **Blue** while tapping (`Clicking…`), flashes **pure white** as it captures the UI tree (`Reading UI`), then opens the report in `/sdcard/PocketAGY`. | **VO:** *"Pocket AGY v2.0 bundles Ubuntu 24.04 ARM64, self-ADB, and 6 on-device Android skills in one ~35 MB install. Every tap lights up the active screen border, and every screenshot flashes pure white."* |
| **0:24–0:32 (Control & Safety)** | Tap the **draggable floating Stop pill**, swipe through **Settings → Apps** allowlist & **Overlay** colors. | **VO:** *"You get a live Emergency Stop pill and an App Access allowlist so it only touches the apps you approve."* |
| **0:32–0:35 (CTA)** | End card showing GitHub repo URL + `Pocket AGY v2.0 (Open Source)`. | **VO:** *"It's 100% open-source on GitHub—link in bio."* <br>**Text:** `GitHub: pocket-agy · GPLv3` |

---

### Script B: "Samsung DeX AI Desktop Hub (Dual-Screen Magic)" — 40s
*Best for: `r/SamsungDex`, productivity & hardware setup creators*

| Time | Visual / Shot Cue | Voiceover / On-Screen Text |
| :--- | :--- | :--- |
| **0:00–0:04 (Hook)** | 45-degree desk shot showing a Samsung phone plugged into a monitor running **Samsung DeX**. The **monitor** lights up with Pocket AGY's glowing border + `DeX ·` pill, while the **phone screen stays completely untouched**. | **VO:** *"Watch my phone run an AI agent on Samsung DeX—without hijacking my phone screen."* <br>**Text:** `Per-Display AI Control` |
| **0:04–0:11 (Problem)** | Quick clip of a generic automation tool flipping portrait/landscape or locking up the main phone screen. | **VO:** *"Most phone automation steals your screen and breaks rotation lock the second you plug into a monitor."* |
| **0:11–0:28 (Demo)** | 1. On the phone, open Pocket AGY's **DeX Desktop Hub** and run a prompt targeting DeX. <br>2. Show `am start --display <id>` launching Chrome & a Notes/Workspace window side-by-side onto DeX. <br>3. Scroll and tap on DeX while casually scrolling another app on the phone in hand. | **VO:** *"Pocket AGY v2.0 discovers both logical and SurfaceFlinger display IDs automatically. The glowing frame attaches **only** to the screen being controlled—DeX or Phone, never both—and never touches your rotation lock."* |
| **0:28–0:36 (Bonus: `/swarm`)** | Show `/swarm` splitting tasks across subagents in Terminal Runner and dropping a clean HTML report into `/root/shared` (`/sdcard/PocketAGY`). | **VO:** *"Need research while it drives DeX? Kick off a multi-agent `/swarm` right from your pocket."* |
| **0:36–0:40 (CTA)** | Pan across monitor + phone + GitHub overlay. | **VO:** *"Try Pocket AGY v2.0 on your DeX setup—open source on GitHub."* |

---

### Script C: "Multi-Agent `/swarm` + Terminal Runner in Your Pocket" — 38s
*Best for: Developer / AI builder / Local & CLI agent audience on X & TikTok*

| Time | Visual / Shot Cue | Voiceover / On-Screen Text |
| :--- | :--- | :--- |
| **0:00–0:04 (Hook)** | Close-up screen recording of Pocket AGY's Terminal Runner launching `/swarm` with 3 parallel subagents active on a phone. | **VO:** *"I'm running a 3-agent AI swarm locally inside an Android app—no cloud VM."* <br>**Text:** `/swarm on ARM64 Android` |
| **0:04–0:10 (Problem)** | Cut to typing on a tiny phone keyboard trying to copy-paste scripts between apps. | **VO:** *"Coding or auditing on a phone usually feels like a toy."* |
| **0:10–0:28 (Demo)** | 1. Show `/teamwork` / `/swarm` splitting work: **Researcher** inspecting repo/logs, **Builder** writing a Python script in `proot`, **UI Operator** tapping & capturing screenshots cleanly via `pocket-tap-text` and `pocket-type`. <br>2. Show the pure-white screenshot flash and final file appearing in **Files → Internal storage → PocketAGY**. | **VO:** *"With Pocket AGY v2.0, `proot` runs full ARM64 Ubuntu 24.04, Python, Git, and Node, while 6 built-in Android skills coordinate UI control, intents, and `/root/shared` handoffs without colliding."* |
| **0:28–0:38 (CTA)** | Show **Settings → Overlay → Preview Frame (5s)** glowing Emerald/Purple + GitHub badge. | **VO:** *"No Termux. No root. Open source on GitHub—go build something wild."* |

---

## 2. Demo Recording Checklist

Run through this 2-minute checklist before hitting record so your footage looks crisp and legible on phone screens:

- [ ] **Enable Demo Mode:** Turn on Pocket AGY's **Demo Mode** (and Android System UI **Demo Mode** in Developer Options if you want clean `100%` battery, full signal, and fixed clock `12:00` with zero stray notifications).
- [ ] **Best Overlay Color & Thickness for Camera Legibility:**
  - Go to **Settings → Overlay**:
  - Set **Border Thickness** to **Thick (`8 dp`)** for overhead/desk camera shots, or **Medium (`5 dp`)** for crisp 1080p direct screen recordings (**Thin** disappears after Instagram/TikTok video compression).
  - Use **Blue (`#8AB4F8`)** or **Purple (`#A78BFA`)** against dark-mode UIs, or **Emerald (`#34D399`)** for high-contrast tech reels.
  - Set **Spin Direction** to **Auto (CW/CCW)** or **Clockwise**, enable **Show floating status & Stop pill**, and verify **Flash white frame when taking screenshots** is **ON**.
  - Tap **Preview Frame (5s)** and **Test Screenshot Frame** once before recording to confirm framing.
- [ ] **DeX + Phone Split-Angle Tips:**
  - Angle the camera slightly off-axis (~30–40°) with the phone propped on a stand in the foreground and the DeX monitor behind it so viewers see **both** screens simultaneously—making it obvious that the border glows **only** on DeX when targeting DeX.
  - Lower monitor brightness 10–15% relative to room lighting to prevent blown-out highlights during the pure-white screenshot flash.
- [ ] **Privacy Check:** Enable **App Access Control** allowlist (`Settings → Apps`) so no personal messaging apps appear in background recents.

---

## 3. Ready-to-Post Launch Captions

### Instagram Reels / TikTok
> I turned my Android phone into an autonomous Linux + DeX AI workstation—zero PC, zero Termux, zero root. 🤖📱
>
> Pocket AGY v2.0 packs an Ubuntu 24.04 ARM64 `proot` runtime, self-ADB UI control, a per-display glowing control border (Phone OR Samsung DeX—never hijacking both), and 6 built-in Android skills (`pocket-tap-text`, `pocket-type`, DeX routing, and `/swarm` multi-agent orchestration).
>
> ✅ App Access Control allowlist + live Emergency Stop pill
> ✅ Works on Wi-Fi & Mobile Data (`tcpip 5555`)
> ✅ 100% open-source (GPLv3) — unofficial host wrapper, not affiliated with Google LLC.
>
> Link in bio to grab the APK or build from source!
> #Android #SamsungDeX #AIAgents #OpenSource #Linux #Automation #TechReels

### X / Twitter (Launch Post + Thread Hook)
> Introducing **Pocket AGY v2.0** — run an ARM64 Linux CLI agent (`agy`) locally on Android & Samsung DeX with zero PC and zero Termux.
>
> What's new in v2.0:
> ✦ **6 built-in Android Skills**: `pocket-tap-text`, Unicode `pocket-type`, Intents, DeX dual-display routing, `proot` runner & `/swarm` orchestration
> ✦ **Per-display glowing control border** (Phone `displayId=0` OR DeX—never mutates rotation lock) + pure-white capture flash + Emergency Stop pill
> ✦ **Desktop Hub & Terminal Runner** + `/sdcard/PocketAGY` (`/root/shared`) bridge
> ✦ **App Access Control** allowlist & inline notification pairing
>
> Open-source (GPLv3) · Unofficial wrapper, not affiliated with Google LLC.
> GitHub + APK in reply 👇

### Reddit (`r/Android`, `r/SamsungDex`, `r/LocalLLaMA`, `r/termux`)
- **Title (`r/SamsungDex`):** *Pocket AGY v2.0: Autonomous ARM64 Linux AI agent on your phone & Samsung DeX (per-display overlay, zero PC/Termux, open source)*
- **Title (`r/Android` / `r/termux`):** *I built Pocket AGY v2.0 — a self-contained Ubuntu 24.04 ARM64 proot + self-ADB agent host with 6 Android skills, DeX routing, and App Access Control (GPLv3)*
- **Body:**
  > Hey everyone! I just shipped **Pocket AGY v2.0**, an open-source Android host wrapper (unofficial, not affiliated with Google LLC) that runs `agy` inside a bundled ~35 MB Ubuntu 24.04 ARM64 `proot` container—no external PC, no root, and no Termux setup required.
  >
  > **Highlights in v2.0:**
  > - **6 Built-in Android Skills (`SKILL.md`):** UI tapping via `pocket-tap-text` / `uiautomator`, safe Unicode typing via `pocket-type`, Intents (`am start`), Samsung DeX logical/SurfaceFlinger display routing, `proot` command runner, and mobile-safe `/swarm` multi-agent orchestration.
  > - **Per-Display Screen Control Border:** Renders spinning perimeter segments **only** on the screen being controlled (Phone `displayId=0` or DeX), suspends during `screencap` with a pure-white flash, includes a draggable Emergency Stop pill, and never overrides `accelerometer_rotation`.
  > - **Guardrails:** App Access Control allowlist (`Settings → Apps`), inline notification pairing for Wireless Debugging, `adb tcpip 5555` Mobile Data persistence, and `/sdcard/PocketAGY` mounted at `/root/shared`.
  >
  > Happy to answer questions on `proot`, Samsung `--user 0`, or multi-display routing!

### Hacker News ("Show HN")
- **Title:** `Show HN: Pocket AGY v2.0 – Self-contained ARM64 Linux & DeX agent host on Android`
- **Text:**
  > Pocket AGY v2.0 is an open-source (GPLv3) Android host APK that bundles ARM64 `proot`, an Ubuntu 24.04 base, `adb`, and six progressive-disclosure `SKILL.md` modules so a CLI agent (`agy`) can operate Android UI and Samsung DeX directly on-device without a PC or Termux.
  >
  > Key technical details:
  > - **Self-ADB + Display Isolation:** Uses Android `NsdManager` mDNS discovery + inline notification `RemoteInput` for pairing, plus separate logical (`am start --display`, `input -d`) and SurfaceFlinger physical (`screencap -d`) display IDs so DeX can be automated while keeping the phone screen free (without touching `accelerometer_rotation`).
  > - **Deterministic UI & Overlay:** `pocket-tap-text` / `uiautomator` for bounds-based tapping, `pocket-type` for Unicode/emoji text entry, and a local `127.0.0.1:18765` overlay server that suspends the perimeter frame during captures and flashes white afterward.
  > - **Guardrails:** Package allowlist enforced in the `/usr/local/bin/adb` wrapper, `/sdcard/PocketAGY` bind-mounted to `/root/shared`, and `--user 0` handling for Samsung One UI.
  >
  > Note: Unofficial open-source host wrapper, not affiliated with Google LLC. Would love feedback on the `proot` lifecycle, DeX multi-display handling, and the `SKILL.md` design.
