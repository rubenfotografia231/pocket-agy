---
name: android-command-runner
description: Execute ARM64 Linux shell workflows, Python/Git/Node/curl pipelines inside Pocket AGY's Ubuntu 24.04 proot container, pipe adb diagnostics into Linux tools, manage background processes without systemd, avoid /tmp vs $TMPDIR pitfalls, and monitor mobile disk/RAM.
---

# ARM64 Linux Command Runner (`proot` + Self-ADB)

You are running inside an isolated **Ubuntu 24.04 ARM64 (`aarch64`) `proot` rootfs** inside Pocket AGY—no Termux, no external PC, and **no `systemd`/`systemctl`**.

## 1. Environment Facts & `$TMPDIR` Pitfalls

- **Home & Workspace:** `HOME=/root`; shared phone folder is `/root/shared` (`/sdcard/PocketAGY`).
- **Temp Directories:** `TMPDIR=/tmp`, `TEMP=/tmp`, `TMP=/tmp`. `PROOT_TMP_DIR` lives outside the rootfs in the app's private cache.
  - Always use `$TMPDIR` or `/tmp` for ephemeral scratch files—never hardcode `/var/tmp` if space is tight, and clean up large files (`>50 MB`) immediately to protect internal flash.
  - `proot` translates symlinks (`--link2symlink`) and emulates root (`-0`), which means:
    - Real kernel namespaces, Docker, `mount`, `iptables`, and `systemd`/`systemctl` are **not** available.
    - Unix domain sockets with very long paths can hit `AF_UNIX` 108-byte path limits; keep socket paths short inside `/tmp/`.
- **SSL Certificates:** `SSL_CERT_FILE` and `CURL_CA_BUNDLE` point to `/etc/ssl/certs/ca-certificates.crt`.

## 2. Python, Git, Node & `curl` Inside `proot`

Check what is installed before running; install lightweight CLI tools via `apt-get` only when needed:
```bash
apt-get update && apt-get install -y --no-install-recommends git python3 python3-pip jq
```
- **Python virtualenvs:** Use `python3 -m venv /root/.venvs/work` (or `--break-system-packages` if installing single utilities inside the container).
- **HTTP / API testing:** `curl -fsSL https://... | jq .`
- **Git:** Works natively over HTTPS; store repos inside `/root/projects/` (faster POSIX permissions) rather than `/sdcard/` (FUSE/exFAT breaks executable bits and symlinks).

## 3. Piping `adb shell` Diagnostics into Linux Tools

Combine Android hardware visibility with full GNU/Linux text processing:
```bash
# Top memory-consuming Android apps
adb shell dumpsys meminfo | awk '/Total PSS by process:/,/^$/' | head -n 20

# Extract active foreground app & window
adb shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'

# Watch live logcat filtered by tag or crash
adb logcat -d -v time '*:E' | tail -n 50
```

## 4. Background Processes Without `systemd`

Since `systemctl` and `service` daemons cannot talk to systemd PID 1 inside `proot`:
- **Launch a background worker cleanly:**
  ```bash
  nohup python3 /root/server.py >/tmp/server.log 2>&1 </dev/null &
  echo $! > /tmp/server.pid
  ```
- **Inspect & stop cleanly:**
  ```bash
  ps aux | grep server.py
  kill "$(cat /tmp/server.pid)"
  ```
- Remember Android's **Phantom Process Killer**: if **Enable Mobile-Data ADB & Anti-Kill** was run in Pocket AGY Settings, background child processes stay alive; otherwise Android 12+ may cap excessive background processes under heavy load.

## 5. Mobile Disk, RAM & Thermal Checks

Always verify headroom before compiling, cloning large repos, or pulling models:
```bash
df -h /root /sdcard
free -h
nproc
adb shell dumpsys battery | grep -E 'level:|temperature:'
```
- If free RAM drops below ~400 MB or battery temp exceeds ~42°C (`temperature: 420`), avoid parallel builds (`make -j2` max instead of `-j8`).
