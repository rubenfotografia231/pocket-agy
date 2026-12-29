---
name: android-agent-swarms
description: Orchestrate multi-agent /teamwork and /swarm workflows on Android — split work across parallel subagents, coordinate across sessions with ConversationService, respect mobile battery/RAM limits (2-4 concurrent agents), prevent UI race conditions, and share artifacts cleanly via /root/shared.
---

# Multi-Agent Swarms & `/teamwork` on Android

Pocket AGY runs full Antigravity CLI (`/teamwork`, `/swarm`, `invoke_subagent`) locally on your phone. Good mobile orchestration keeps concurrency tight, isolates UI control to **one agent at a time**, and shares outputs cleanly.

## 1. Role Splitting Pattern (Recommended)

Split complex requests into clear, non-overlapping lanes:
1. **UI Operator (1 agent max per display):** Owns `adb shell input`, `uiautomator`, and `screencap` on Phone (`displayId=0`) or DeX (`displayId=<id>`).
   - **Never run two UI operators on the same display simultaneously**—taps, typing, and `screencap` flashes will collide.
   - Exception: one UI operator can drive DeX (`--display <dexId>`) while another drives Phone (`displayId=0`) if explicitly requested.
2. **Researcher / Analyst (read-only):** Reads logs, inspects codebases, searches web/docs, parses `/tmp/ui.xml` or pulled files.
3. **Builder / Scripter:** Writes Python/Node/Bash scripts, generates charts or HTML reports, runs tests inside `proot`.

## 2. Mobile Resource Budget (RAM & Battery)

Android phones share unified memory between the OS, foreground apps, and `proot` agents:
- **Concurrency cap:** Keep active parallel subagents to **2–4** (`max 2–3` on 6–8 GB RAM devices, up to `4` on 12+ GB flagships).
- Before spawning a swarm, check memory and thermals:
  ```bash
  free -h && adb shell dumpsys battery | grep -E 'level:|temperature:'
  ```
- Prefer lighter/faster subagent models (`flash` / `flash_lite`) for high-volume log scanning or file extraction, reserving the primary model for synthesis and UI planning.

## 3. Cross-Session Automation (`ConversationService`)

When automating across persistent sessions or triggering background conversations via the local Antigravity `ConversationService`:
- **`ListConversations`:** Discover existing conversation IDs, titles, and active run states before creating duplicates.
- **`CreateConversation`:** Spin up a dedicated conversation with a scoped initial prompt when a task needs its own independent lifecycle or user-visible thread.
- Keep cross-session prompts self-contained (include exact file paths and target display IDs) so each session needs zero guesswork.

## 4. Coordinating Shared Files in `/root/shared`

Use `/root/shared` (`/sdcard/PocketAGY`) as the handoff bus between agents and the user:
- **Prevent write races:** Give each subagent a distinct output path or prefix:
  - `/root/shared/swarm/<task-id>-research.md`
  - `/root/shared/swarm/<task-id>-screenshot.png`
  - `/root/shared/swarm/<task-id>-final.html`
- Write intermediate scratch/temp data to `/tmp/<agent-role>/` and move only verified final deliverables into `/root/shared/`.
- When all subagents report back, synthesize one concise result and tell the user the exact filename inside `PocketAGY` (`/sdcard/PocketAGY`).
