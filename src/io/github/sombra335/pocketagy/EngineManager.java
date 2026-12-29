package io.github.sombra335.pocketagy;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.system.Os;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import org.json.JSONObject;

public class EngineManager {

    private static final String UBUNTU_BASE_URL =
        "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz";

    public interface ProgressListener {
        void onProgress(int percent, String status);
    }

    public static String getDefaultDeviceName(Context ctx) {
        try {
            String name = Settings.Global.getString(ctx.getContentResolver(), "device_name");
            if (name != null && !name.trim().isEmpty()) {
                return name.trim();
            }
        } catch (Exception ignored) {}
        return Build.MODEL != null ? Build.MODEL : "Android";
    }

    public static File getRootfsDir(Context ctx) {
        return new File(ctx.getFilesDir(), "rootfs");
    }

    public static File getAgyBinary(Context ctx) {
        return new File(getRootfsDir(ctx), "root/.local/bin/agy");
    }

    public static File getTokenFile(Context ctx) {
        return new File(getRootfsDir(ctx), "root/.gemini/antigravity-cli/antigravity-oauth-token-unified");
    }

    public static File getLogFile(Context ctx) {
        return new File(ctx.getFilesDir(), "daemon.log");
    }

    public static File getSharedStorageDir() {
        File ext = Environment.getExternalStorageDirectory();
        return new File(ext, "PocketAGY");
    }

    public static void ensureSharedStorageDir() {
        try {
            File dir = getSharedStorageDir();
            if (!dir.exists()) {
                dir.mkdirs();
            }
        } catch (Exception ignored) {}
    }

    public static boolean isEngineInstalled(Context ctx) {
        return getAgyBinary(ctx).exists();
    }

    public static boolean isLoggedIn(Context ctx) {
        return getTokenFile(ctx).exists();
    }

    public static void ensureNativeEnv(Context ctx) throws Exception {
        File libDir = new File(ctx.getFilesDir(), "lib");
        File tmpDir = new File(ctx.getFilesDir(), "tmp");
        if (!libDir.exists()) libDir.mkdirs();
        if (!tmpDir.exists()) tmpDir.mkdirs();

        String nativeDir = ctx.getApplicationInfo().nativeLibraryDir;
        File tallocSrc = new File(nativeDir, "libtalloc.so");
        File tallocLink = new File(libDir, "libtalloc.so.2");
        if (tallocSrc.exists()) {
            try { Os.remove(tallocLink.getAbsolutePath()); } catch (Exception ignored) {}
            tallocLink.delete();
            try {
                Os.symlink(tallocSrc.getAbsolutePath(), tallocLink.getAbsolutePath());
            } catch (Exception e) {
                copyFile(tallocSrc, tallocLink);
            }
        }
    }

    public static ProcessBuilder createProotProcess(Context ctx, String bashCommand) throws Exception {
        ensureNativeEnv(ctx);
        String nativeDir = ctx.getApplicationInfo().nativeLibraryDir;
        File prootBin = new File(nativeDir, "libproot.so");
        File loaderBin = new File(nativeDir, "libproot-loader.so");
        File rootfs = getRootfsDir(ctx);
        File libDir = new File(ctx.getFilesDir(), "lib");
        File tmpDir = new File(ctx.getFilesDir(), "tmp");
        File rootfsTmp = new File(rootfs, "tmp");
        if (!rootfsTmp.exists()) rootfsTmp.mkdirs();
        rootfsTmp.setWritable(true, false);

        List<String> cmd = new ArrayList<>();
        cmd.add(prootBin.getAbsolutePath());
        cmd.add("--kill-on-exit");
        cmd.add("--link2symlink");
        cmd.add("-0");
        cmd.add("-r");
        cmd.add(rootfs.getAbsolutePath());
        cmd.add("-w");
        cmd.add("/root");
        for (String bind : Arrays.asList("/dev", "/proc", "/sys", "/system", "/vendor", "/apex", "/odm", "/product")) {
            if (new File(bind).exists()) {
                cmd.add("-b");
                cmd.add(bind);
            }
        }
        ensureSharedStorageDir();
        File sharedDir = getSharedStorageDir();
        if (sharedDir.exists()) {
            cmd.add("-b");
            cmd.add(sharedDir.getAbsolutePath() + ":/root/shared");
        }
        File sdcardDir = Environment.getExternalStorageDirectory();
        if (sdcardDir != null && sdcardDir.exists()) {
            cmd.add("-b");
            cmd.add(sdcardDir.getAbsolutePath() + ":/sdcard");
        }
        cmd.add("-b");
        cmd.add("/dev/urandom:/dev/random");
        cmd.add("/bin/bash");
        cmd.add("-lc");
        cmd.add(bashCommand);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        Map<String, String> env = pb.environment();
        env.put("LD_LIBRARY_PATH", libDir.getAbsolutePath() + ":" + nativeDir);
        env.put("PROOT_LOADER", loaderBin.getAbsolutePath());
        env.put("PROOT_TMP_DIR", tmpDir.getAbsolutePath());
        env.put("HOME", "/root");
        env.put("USER", "root");
        env.put("TMPDIR", "/tmp");
        env.put("TEMP", "/tmp");
        env.put("TMP", "/tmp");
        env.put("TERM", "xterm-256color");
        env.put("LANG", "C.UTF-8");
        env.put("SSL_CERT_FILE", "/etc/ssl/certs/ca-certificates.crt");
        env.put("CURL_CA_BUNDLE", "/etc/ssl/certs/ca-certificates.crt");
        env.put("PATH", "/root/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin");
        env.put("DEBIAN_FRONTEND", "noninteractive");
        pb.redirectErrorStream(true);
        return pb;
    }

    public static String runProotAndCapture(Context ctx, String bashCommand) throws Exception {
        Process p = createProotProcess(ctx, bashCommand).start();
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        p.waitFor();
        return sb.toString();
    }

    public static void installEngine(Context ctx, ProgressListener listener) throws Exception {
        File rootfs = getRootfsDir(ctx);
        if (!rootfs.exists()) rootfs.mkdirs();

        if (!new File(rootfs, "bin/bash").exists()) {
            File tarGz = new File(ctx.getCacheDir(), "ubuntu-base.tar.gz");
            listener.onProgress(5, "Downloading Ubuntu ARM64 base (~30 MB)...");
            downloadFile(UBUNTU_BASE_URL, tarGz, (pct) -> {
                listener.onProgress(5 + (pct * 35 / 100), "Downloading Ubuntu ARM64 (" + pct + "%)...");
            });

            listener.onProgress(42, "Extracting Linux rootfs...");
            extractTarGz(tarGz, rootfs);
            tarGz.delete();
        }

        listener.onProgress(60, "Configuring DNS & environment...");
        writeText(new File(rootfs, "etc/resolv.conf"), "nameserver 8.8.8.8\nnameserver 1.1.1.1\n");
        writeText(new File(rootfs, "etc/hosts"), "127.0.0.1 localhost\n::1 localhost\n");
        File rootHome = new File(rootfs, "root");
        if (!rootHome.exists()) rootHome.mkdirs();

        if (!new File(rootfs, "usr/bin/curl").exists()) {
            listener.onProgress(65, "Installing curl, git, certificates & ADB...");
            String aptCmd =
                "set -e; " +
                "apt-get update -y; " +
                "apt-get install -y --no-install-recommends curl ca-certificates openssl procps android-tools-adb git; " +
                "update-ca-certificates --fresh || true; " +
                "apt-get clean; rm -rf /var/lib/apt/lists/*";
            String aptOut = runProotAndCapture(ctx, aptCmd);
            if (!new File(rootfs, "usr/bin/curl").exists()) {
                throw new RuntimeException("Package install failed:\n" + tail(aptOut, 15));
            }
        }

        File caCrt = new File(rootfs, "etc/ssl/certs/ca-certificates.crt");
        if (!caCrt.exists() || caCrt.length() < 1024) {
            listener.onProgress(80, "Installing CA certificates bundle...");
            if (caCrt.getParentFile() != null) caCrt.getParentFile().mkdirs();
            try { Os.remove(caCrt.getAbsolutePath()); } catch (Exception ignored) {}
            caCrt.delete();
            downloadFile("https://curl.se/ca/cacert.pem", caCrt, (pct) -> {});
        }

        listener.onProgress(85, "Installing Antigravity CLI (agy)...");
        File installSh = new File(rootfs, "tmp/install_agy.sh");
        if (installSh.getParentFile() != null) installSh.getParentFile().mkdirs();
        downloadFile("https://antigravity.google/cli/install.sh", installSh, (pct) -> {});
        String agyOut = runProotAndCapture(ctx, "bash /tmp/install_agy.sh");
        installSh.delete();
        if (!isEngineInstalled(ctx)) {
            throw new RuntimeException("Antigravity CLI install failed:\n" + tail(agyOut, 15));
        }

        writePhoneMemory(ctx, getDefaultDeviceName(ctx), "5555");
        installAdbOverlayWrapper(ctx);
        installAndroidHelpers(ctx);
        installAndroidSkills(ctx);
        listener.onProgress(100, "Engine ready!");
    }

    public static void installAdbOverlayWrapper(Context ctx) throws Exception {
        File wrapper = new File(getRootfsDir(ctx), "usr/local/bin/adb");
        String script =
            "#!/bin/bash\n" +
            "REAL_ADB=/usr/bin/adb\n" +
            "[ -x \"$REAL_ADB\" ] || REAL_ADB=$(command -v adb)\n" +
            "ARGS=\"$*\"\n" +
            "PADDED=\" $* \"\n" +
            "DISPLAY_ID=0\n" +
            "# Extract display ID only from input/am/screencap flags (never adb -d USB flag)\n" +
            "if printf '%s' \"$PADDED\" | grep -qE '(input|screencap|am[[:space:]]+start)[^;]*[[:space:]](-d|--display)[[:space:]]+[0-9]+'; then\n" +
            "  RAW_DID=$(printf '%s' \"$PADDED\" | sed -nE 's/.*(input|screencap|am[[:space:]]+start)[^;]*[[:space:]](-d|--display)[[:space:]]+([0-9]+).*/\\3/p' | head -n1)\n" +
            "  if [ -n \"$RAW_DID\" ] && [ \"${#RAW_DID}\" -le 4 ]; then DISPLAY_ID=\"$RAW_DID\"; else DISPLAY_ID=-1; fi\n" +
            "fi\n" +
            "# Enforce App Access Control allowlist before running\n" +
            "CONF=\"/root/.pocket-agy/app_access.conf\"\n" +
            "if [ -f \"$CONF\" ] && grep -q '^MODE=allowlist$' \"$CONF\"; then\n" +
            "  TARGET_PKG=\"\"\n" +
            "  case \"$PADDED\" in\n" +
            "    *\" monkey \"*\" -p \"*)\n" +
            "      TARGET_PKG=$(printf '%s' \"$PADDED\" | sed -nE 's/.*[[:space:]]-p[[:space:]]+([a-zA-Z0-9_\\.]+).*/\\1/p' | head -n1)\n" +
            "      ;;\n" +
            "    *\" am start\"*|*\" am force-stop\"*)\n" +
            "      TARGET_PKG=$(printf '%s' \"$PADDED\" | sed -nE 's/.*(-n|force-stop)[[:space:]]+([a-zA-Z0-9_\\.]+).*/\\2/p' | head -n1)\n" +
            "      ;;\n" +
            "  esac\n" +
            "  if [ -n \"$TARGET_PKG\" ] && [ \"$TARGET_PKG\" != \"io.github.sombra335.pocketagy\" ]; then\n" +
            "    if ! grep -Fxq \"$TARGET_PKG\" \"$CONF\"; then\n" +
            "      echo \"Blocked by Pocket AGY App Access Control: $TARGET_PKG is not allowed (enable it in Settings -> Apps).\" >&2\n" +
            "      exit 1\n" +
            "    fi\n" +
            "  fi\n" +
            "fi\n" +
            "case \"$PADDED\" in\n" +
            "  *\"screencap\"*)\n" +
            "    # Suspend overlay before screencap so screenshot is 100% clean\n" +
            "    curl -fsS --max-time 0.35 \"http://127.0.0.1:18765/overlay/suspend?ms=4000\" >/dev/null 2>&1 || true\n" +
            "    sleep 0.08\n" +
            "    \"$REAL_ADB\" \"$@\"\n" +
            "    RC=$?\n" +
            "    curl -fsS --max-time 1 \"http://127.0.0.1:18765/overlay/capture?label=Capturing%20screen&display=$DISPLAY_ID\" >/dev/null 2>&1 &\n" +
            "    exit $RC\n" +
            "    ;;\n" +
            "  *\"uiautomator\"*)\n" +
            "    # Suspend overlay & pause 60fps animators so uiautomator dump never hangs on waitForIdle()\n" +
            "    curl -fsS --max-time 0.35 \"http://127.0.0.1:18765/overlay/suspend?ms=6000\" >/dev/null 2>&1 || true\n" +
            "    sleep 0.08\n" +
            "    \"$REAL_ADB\" \"$@\"\n" +
            "    RC=$?\n" +
            "    curl -fsS --max-time 1 \"http://127.0.0.1:18765/overlay/capture?label=Reading%20UI&display=$DISPLAY_ID\" >/dev/null 2>&1 &\n" +
            "    exit $RC\n" +
            "    ;;\n" +
            "  *\" shell \"*|*\" install \"*|*\" uninstall \"*|*\" push \"*|*\" pull \"*|*\" input \"*|*\" am \"*|*\" pm \"*)\n" +
            "    LABEL=\"Thinking…\"\n" +
            "    STATE=\"thinking\"\n" +
            "    NEED_TOUCH_PAUSE=0\n" +
            "    case \"$PADDED\" in\n" +
            "      *\" input tap \"*|*\" tap \"*) LABEL=\"Clicking…\"; STATE=\"acting\"; NEED_TOUCH_PAUSE=1 ;;\n" +
            "      *\" input swipe \"*|*\" swipe \"*) LABEL=\"Swiping…\"; STATE=\"acting\"; NEED_TOUCH_PAUSE=1 ;;\n" +
            "      *\" input text \"*|*\" input keyevent \"*) LABEL=\"Typing…\"; STATE=\"acting\" ;;\n" +
            "      *\" am start\"*|*\" monkey \"*) LABEL=\"Opening app\"; STATE=\"acting\" ;;\n" +
            "      *\" install \"*) LABEL=\"Installing app\"; STATE=\"acting\" ;;\n" +
            "      *\" shell \"*) LABEL=\"Running command\"; STATE=\"thinking\" ;;\n" +
            "    esac\n" +
            "    if [ \"$NEED_TOUCH_PAUSE\" = \"1\" ]; then\n" +
            "      # Make floating Stop pill touch-transparent briefly so automated taps never hit it\n" +
            "      curl -fsS --max-time 0.25 \"http://127.0.0.1:18765/overlay/touchpause?ms=700\" >/dev/null 2>&1 || true\n" +
            "    fi\n" +
            "    ENC=$(printf '%s' \"$LABEL\" | sed 's/ /%20/g')\n" +
            "    curl -fsS --max-time 1 \"http://127.0.0.1:18765/overlay/on?state=$STATE&label=$ENC&display=$DISPLAY_ID\" >/dev/null 2>&1 &\n" +
            "    ;;\n" +
            "esac\n" +
            "exec \"$REAL_ADB\" \"$@\"\n";
        writeText(wrapper, script);
        wrapper.setExecutable(true, false);
    }

    /**
     * Installs high-reliability Android touch/text helpers inside proot:
     * - pocket-type: escapes spaces/quotes & safely types text via ADB
     * - pocket-tap-text: dumps uiautomator XML, finds exact element bounds, and taps its center
     */
    public static void installAndroidHelpers(Context ctx) throws Exception {
        File typeHelper = new File(getRootfsDir(ctx), "usr/local/bin/pocket-type");
        String typeScript =
            "#!/bin/bash\n" +
            "set -e\n" +
            "TEXT=\"$1\"\n" +
            "DISPLAY_ID=\"${2:-0}\"\n" +
            "if [ -z \"$TEXT\" ]; then echo \"Usage: pocket-type <text> [displayId]\" >&2; exit 1; fi\n" +
            "ESC=$(printf '%s' \"$TEXT\" | sed -e 's/ /%s/g' -e 's/[\"'\''&|;<>()$`\\\\]/\\\\&/g')\n" +
            "if [ \"$DISPLAY_ID\" != \"0\" ]; then\n" +
            "  adb shell input -d \"$DISPLAY_ID\" text \"$ESC\"\n" +
            "else\n" +
            "  adb shell input text \"$ESC\"\n" +
            "fi\n";
        writeText(typeHelper, typeScript);
        typeHelper.setExecutable(true, false);

        File tapHelper = new File(getRootfsDir(ctx), "usr/local/bin/pocket-tap-text");
        String tapScript =
            "#!/bin/bash\n" +
            "set -e\n" +
            "QUERY=\"$1\"\n" +
            "DISPLAY_ID=\"${2:-0}\"\n" +
            "if [ -z \"$QUERY\" ]; then echo \"Usage: pocket-tap-text <text-or-desc> [displayId]\" >&2; exit 1; fi\n" +
            "adb shell uiautomator dump /data/local/tmp/pocket_ui.xml >/dev/null\n" +
            "XML=$(adb shell cat /data/local/tmp/pocket_ui.xml)\n" +
            "COORDS=$(printf '%s' \"$XML\" | tr '>' '\\n' | grep -iF \"$QUERY\" | sed -nE 's/.*bounds=\"\\[([0-9]+),([0-9]+)\\]\\[([0-9]+),([0-9]+)\\]\".*/\\1 \\2 \\3 \\4/p' | head -n1)\n" +
            "if [ -z \"$COORDS\" ]; then\n" +
            "  echo \"Element not found: $QUERY\" >&2\n" +
            "  exit 1\n" +
            "fi\n" +
            "read -r X1 Y1 X2 Y2 <<< \"$COORDS\"\n" +
            "CX=$(( (X1 + X2) / 2 ))\n" +
            "CY=$(( (Y1 + Y2) / 2 ))\n" +
            "echo \"Tapping '$QUERY' at ($CX, $CY) on display $DISPLAY_ID\"\n" +
            "if [ \"$DISPLAY_ID\" != \"0\" ]; then\n" +
            "  adb shell input -d \"$DISPLAY_ID\" tap \"$CX\" \"$CY\"\n" +
            "else\n" +
            "  adb shell input tap \"$CX\" \"$CY\"\n" +
            "fi\n";
        writeText(tapHelper, tapScript);
        tapHelper.setExecutable(true, false);
    }

    public static void installAndroidSkills(Context ctx) throws Exception {
        File skillsRoot = new File(getRootfsDir(ctx), "root/.gemini/config/skills");

        String phoneControlSkill =
            "---\n" +
            "name: android-phone-control\n" +
            "description: Automate Android UI, inspect screens, tap exact UI elements with pocket-tap-text, type safely with pocket-type, manage apps, read notifications, and route commands between Phone and Samsung DeX displays via self-ADB.\n" +
            "---\n\n" +
            "# Android Phone & DeX UI Control\n\n" +
            "## 1. Exact UI Element Tapping (Never Guess Coordinates)\n" +
            "- Fast 1-command tap by text or content-desc:\n" +
            "  `pocket-tap-text \"Search\"` (or `pocket-tap-text \"Send\" 7` for DeX display 7)\n" +
            "- Or manually inspect the full UI hierarchy (overlay auto-suspends cleanly during dump):\n" +
            "  `adb shell uiautomator dump /data/local/tmp/ui.xml && adb shell cat /data/local/tmp/ui.xml`\n" +
            "- Safe text entry (handles spaces & special chars):\n" +
            "  `pocket-type \"Hello from Pocket AGY\"`\n" +
            "- Clean visual verification (overlay auto-hides before capture and flashes white after):\n" +
            "  `adb shell screencap -p /data/local/tmp/s.png && adb pull /data/local/tmp/s.png /tmp/s.png`\n\n" +
            "## 2. Multi-Display / Samsung DeX Routing\n" +
            "- Find logical display IDs (`displayId=0` phone, external DeX display ID):\n" +
            "  `adb shell dumpsys display | grep -E 'mDisplayId=|DisplayDeviceInfo|app [0-9]+ x [0-9]+'`\n" +
            "- Find physical SurfaceFlinger display IDs for `screencap -d <physId>`:\n" +
            "  `adb shell dumpsys SurfaceFlinger --display-id`\n" +
            "- Route input & launches to DeX: `adb shell input -d <logicalId> tap <x> <y>` and `adb shell am start --display <logicalId> -n <pkg>/<activity>`.\n\n" +
            "## 3. Apps, Notifications & Packages\n" +
            "- List user apps: `adb shell pm list packages --user 0`\n" +
            "- Launch app: `adb shell monkey -p <pkg> -c android.intent.category.LAUNCHER 1`\n" +
            "- Force-stop app: `adb shell am force-stop <pkg>`\n" +
            "- Read active notifications: `adb shell dumpsys notification --noredact | grep -E 'pkg=|android.title=|android.text='`\n" +
            "- Samsung One UI rule: Always use `--user 0` on `install` and `pm uninstall`.\n";

        String mediaSystemSkill =
            "---\n" +
            "name: android-media-and-system\n" +
            "description: Control Android media playback, volume, screen brightness, Wi-Fi/Mobile Data/Bluetooth toggles, Do Not Disturb, battery/thermal status, and power/navigation keys.\n" +
            "---\n\n" +
            "# Android Media, Audio, Radios & System\n\n" +
            "## Media Playback\n" +
            "- Play/Pause: `adb shell input keyevent KEYCODE_MEDIA_PLAY_PAUSE`\n" +
            "- Next / Previous: `adb shell input keyevent KEYCODE_MEDIA_NEXT` / `KEYCODE_MEDIA_PREVIOUS`\n" +
            "- Inspect active media session: `adb shell dumpsys media_session | head -n 40`\n\n" +
            "## Volume, DND & Brightness\n" +
            "- Volume Up/Down/Mute: `adb shell input keyevent KEYCODE_VOLUME_UP|KEYCODE_VOLUME_DOWN|KEYCODE_VOLUME_MUTE`\n" +
            "- Set media volume (0-15): `adb shell cmd media_session volume --stream 3 --set 8`\n" +
            "- Do Not Disturb: `adb shell cmd notification set_dnd on|off|priority`\n" +
            "- Brightness (0-255): `adb shell settings put system screen_brightness 140`\n" +
            "- Auto-brightness (0=off, 1=on): `adb shell settings put system screen_brightness_mode 1`\n\n" +
            "## Radios & Diagnostics\n" +
            "- Wi-Fi: `adb shell svc wifi enable|disable`\n" +
            "- Mobile Data: `adb shell svc data enable|disable`\n" +
            "- Bluetooth: `adb shell svc bluetooth enable|disable`\n" +
            "- Battery & Temp: `adb shell dumpsys battery`\n" +
            "- Wake / Sleep / Home / Back: `adb shell input keyevent KEYCODE_WAKEUP|KEYCODE_SLEEP|KEYCODE_HOME|KEYCODE_BACK`\n";

        String appsFilesSkill =
            "---\n" +
            "name: android-apps-and-files\n" +
            "description: Trigger Android intents (alarms, timers, URLs, maps, dialer, share, camera, settings panels) and manage shared user files in /root/shared (/sdcard/PocketAGY) and /sdcard.\n" +
            "---\n\n" +
            "# Android Useful Activities, Intents & Files\n\n" +
            "## Useful Android Intents (`am start`)\n" +
            "- **Open URL in browser:** `adb shell am start -a android.intent.action.VIEW -d \"https://example.com\"`\n" +
            "- **Open Maps / Navigation:** `adb shell am start -a android.intent.action.VIEW -d \"geo:0,0?q=coffee+near+me\"`\n" +
            "- **Set Alarm (e.g. 07:30):** `adb shell am start -a android.intent.action.SET_ALARM --ei android.intent.extra.alarm.HOUR 7 --ei android.intent.extra.alarm.MINUTES 30 --es android.intent.extra.alarm.MESSAGE \"Wake up\" --ez android.intent.extra.alarm.SKIP_UI true`\n" +
            "- **Start Timer (e.g. 300s):** `adb shell am start -a android.intent.action.SET_TIMER --ei android.intent.extra.alarm.LENGTH 300 --ez android.intent.extra.alarm.SKIP_UI true`\n" +
            "- **Open Dialer with number:** `adb shell am start -a android.intent.action.DIAL -d \"tel:+123456789\"`\n" +
            "- **Open Settings panels:** `adb shell am start -a android.settings.WIFI_SETTINGS` (or `BLUETOOTH_SETTINGS`, `APPLICATION_DEVELOPMENT_SETTINGS`, `SOUND_SETTINGS`)\n" +
            "- **Open Camera:** `adb shell am start -a android.media.action.STILL_IMAGE_CAMERA`\n\n" +
            "## Shared Storage (`/root/shared` <-> `/sdcard/PocketAGY`)\n" +
            "- Save generated reports, scripts, or screenshots directly to `/root/shared/` so the user can open them in Samsung My Files immediately.\n" +
            "- Inspect user storage: `ls -lh /sdcard/Download /sdcard/DCIM/Camera`\n";

        String dexWorkspaceSkill =
            "---\n" +
            "name: android-dex-workspace\n" +
            "description: Operate Samsung DeX and Android Desktop Mode displays, launch desktop windows onto DeX, route input independently from the phone screen, and keep dual-screen ergonomics intact.\n" +
            "---\n\n" +
            "# Samsung DeX & Multi-Display Workspace\n\n" +
            "## 1. Detect Active DeX Display\n" +
            "- Logical display IDs (for `am start --display <id>` and `input -d <id>`):\n" +
            "  `adb shell dumpsys display | grep -E 'mDisplayId=|DisplayDeviceInfo|app [0-9]+ x [0-9]+'`\n" +
            "- SurfaceFlinger physical IDs (for `screencap -d <physId>`):\n" +
            "  `adb shell dumpsys SurfaceFlinger --display-id`\n\n" +
            "## 2. Launch & Control Apps on DeX\n" +
            "- Launch an app directly onto DeX without touching the phone screen:\n" +
            "  `adb shell am start --display <dexId> -n <pkg>/<activity>`\n" +
            "- Send taps, swipes, and text strictly to DeX:\n" +
            "  `pocket-tap-text \"Settings\" <dexId>` or `pocket-type \"hello\" <dexId>`\n" +
            "- Capture only the DeX monitor:\n" +
            "  `adb shell screencap -d <physId> -p /data/local/tmp/dex.png && adb pull /data/local/tmp/dex.png /root/shared/dex.png`\n\n" +
            "## 3. Golden Rules\n" +
            "- Default to Phone (`displayId=0`) unless the user explicitly asks to act on DeX.\n" +
            "- Never alter `accelerometer_rotation` or display density overrides.\n";

        String commandRunnerSkill =
            "---\n" +
            "name: android-command-runner\n" +
            "description: Run ARM64 Linux shell commands, git workflows, Python/shell scripts, local web servers, and self-ADB pipelines cleanly inside Pocket AGY's Ubuntu proot environment.\n" +
            "---\n\n" +
            "# On-Device ARM64 Linux Command Runner\n\n" +
            "## Environment Rules\n" +
            "- You are inside Ubuntu 24.04 ARM64 `proot` (`HOME=/root`, `TMPDIR=/tmp`, shared folder `/root/shared`).\n" +
            "- No `systemd`/`systemctl` inside `proot`; run daemons directly in background with logs in `/tmp/`.\n" +
            "- Install extra dev packages anytime with `apt-get update && apt-get install -y <pkg>` (e.g. `python3`, `jq`, `ripgrep`, `openssh-client`).\n\n" +
            "## Fast Diagnostic Pipelines\n" +
            "- Device health: `free -h; df -h / /root/shared; adb shell dumpsys battery | grep -E 'level|temperature|status'`\n" +
            "- Network & ports: `ss -tlnp 2>/dev/null || cat /proc/net/tcp`\n" +
            "- Local Git workspaces: clone projects under `/root/projects/` or `/root/shared/projects/` so files persist cleanly.\n";

        String agentSwarmsSkill =
            "---\n" +
            "name: android-agent-swarms\n" +
            "description: Coordinate multi-agent swarms (/teamwork, parallel subagents, and ConversationService automation) on Android while respecting mobile RAM, battery, and single-screen UI contention.\n" +
            "---\n\n" +
            "# Android Multi-Agent Swarms\n\n" +
            "## 1. Split Work by Role (Avoid Screen Contention)\n" +
            "- **Rule of One UI Operator:** Only ONE subagent should control the Android touchscreen (`adb shell input` / `uiautomator`) at a time so taps never collide.\n" +
            "- Run **Research**, **Code/Build**, and **Docs/Review** subagents in parallel while at most one subagent drives phone/DeX UI.\n" +
            "- Keep concurrent active subagents to **2–4** on mobile to preserve RAM and thermals.\n\n" +
            "## 2. Shared Handoff Workspace\n" +
            "- Exchange artifacts, logs, and screenshots between agents via `/tmp/swarm/` or `/root/shared/`.\n" +
            "- When managing separate long-lived conversations programmatically, use `ConversationService` (`ListConversations`, `CreateConversation`, `GetConversation`) against `$ANTIGRAVITY_LS_ADDRESS`.\n";

        writeText(new File(skillsRoot, "android-phone-control/SKILL.md"), phoneControlSkill);
        writeText(new File(skillsRoot, "android-media-and-system/SKILL.md"), mediaSystemSkill);
        writeText(new File(skillsRoot, "android-apps-and-files/SKILL.md"), appsFilesSkill);
        writeText(new File(skillsRoot, "android-dex-workspace/SKILL.md"), dexWorkspaceSkill);
        writeText(new File(skillsRoot, "android-command-runner/SKILL.md"), commandRunnerSkill);
        writeText(new File(skillsRoot, "android-agent-swarms/SKILL.md"), agentSwarmsSkill);
    }

    public static void syncCliSettings(
            Context ctx,
            String toolPermission,
            String agentMode,
            String artifactReviewPolicy,
            boolean allowNonWorkspace) throws Exception {
        File settingsFile = new File(getRootfsDir(ctx), "root/.gemini/antigravity-cli/settings.json");
        JSONObject obj = new JSONObject();
        if (settingsFile.exists() && settingsFile.length() > 0) {
            try (FileInputStream fis = new FileInputStream(settingsFile)) {
                byte[] data = new byte[(int) settingsFile.length()];
                int read = fis.read(data);
                if (read > 0) {
                    obj = new JSONObject(new String(data, 0, read, StandardCharsets.UTF_8));
                }
            } catch (Exception ignored) {
                obj = new JSONObject();
            }
        }
        if (toolPermission != null && !toolPermission.isEmpty()) {
            obj.put("toolPermission", toolPermission);
        }
        if (agentMode != null) {
            obj.put("agentMode", agentMode);
        }
        if (artifactReviewPolicy != null && !artifactReviewPolicy.isEmpty()) {
            obj.put("artifactReviewPolicy", artifactReviewPolicy);
        }
        obj.put("allowNonWorkspaceAccess", allowNonWorkspace);
        writeText(settingsFile, obj.toString(2) + "\n");
    }

    public static void writePhoneMemory(Context ctx, String deviceName, String adbPort) throws Exception {
        String safeName = (deviceName != null && !deviceName.trim().isEmpty())
            ? deviceName.trim() : getDefaultDeviceName(ctx);
        String safePort = (adbPort != null) ? adbPort.replaceAll("[^0-9]", "") : "";
        if (safePort.isEmpty() || safePort.length() > 5) safePort = "5555";

        String mfg = Build.MANUFACTURER != null ? Build.MANUFACTURER : "Android";
        String model = Build.MODEL != null ? Build.MODEL : "Unknown";
        String release = Build.VERSION.RELEASE != null ? Build.VERSION.RELEASE : "Unknown";
        int sdk = Build.VERSION.SDK_INT;
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
            ? Build.SUPPORTED_ABIS[0] : "arm64-v8a";
        boolean isSamsung = "samsung".equalsIgnoreCase(mfg);

        StringBuilder md = new StringBuilder();
        md.append("# Android Phone Runtime Identity & Control (Pocket AGY v2.0)\n\n");
        md.append("## Device & Environment\n");
        md.append("- You are running **directly on this Android phone** inside a standalone Ubuntu 24.04 ARM64 `proot` environment hosted by the Pocket AGY Android app.\n");
        md.append("- **Device Name:** `").append(safeName).append("`\n");
        md.append("- **Hardware:** ").append(mfg).append(" `").append(model).append("` (`").append(abi).append("`)\n");
        md.append("- **OS:** Android ").append(release).append(" (API ").append(sdk).append(")\n");
        md.append("- **Container Notes:** No `systemd`/`systemctl` inside `proot`; `TMPDIR=/tmp`; works on both Wi-Fi and Mobile Data.\n\n");

        md.append("## Full Phone Access via Local Self-ADB\n");
        md.append("You have direct shell/UI control over this phone via `adb` and helper commands `pocket-tap-text` and `pocket-type`.\n");
        md.append("- **Default Target:** `127.0.0.1:").append(safePort).append("` (fallback `127.0.0.1:5555`).\n");
        md.append("- **Before running ADB commands:** Check `adb devices`. If disconnected, run `adb connect 127.0.0.1:").append(safePort).append("` (or `adb connect 127.0.0.1:5555`). Always target the connected loopback device with `adb -s 127.0.0.1:<port> ...` if more than one entry appears.\n\n");

        md.append("## Fast Reliable UI & System Commands\n");
        md.append("- **Tap UI element by text/content-desc:** `pocket-tap-text \"Search\"` (optional 2nd arg: DeX display ID)\n");
        md.append("- **Type text safely (handles spaces/special chars):** `pocket-type \"hello world\"`\n");
        md.append("- **Screenshot (overlay auto-suspends cleanly):** `adb shell screencap -p /data/local/tmp/screen.png && adb pull /data/local/tmp/screen.png /tmp/screen.png`\n");
        md.append("- **Inspect UI tree (overlay auto-suspends cleanly):** `adb shell uiautomator dump /data/local/tmp/ui.xml && adb shell cat /data/local/tmp/ui.xml`\n");
        md.append("- **Apps:** `adb shell pm list packages --user 0`, `adb shell monkey -p <pkg> -c android.intent.category.LAUNCHER 1`, `adb shell am force-stop <pkg>`\n");
        md.append("- **Multi-Display / Default Phone Screen Rule:**\n");
        md.append("  - **Always use the phone screen (`displayId=0`) by default**, unless the user explicitly asks to use Samsung DeX.\n");
        md.append("  - **Never change `accelerometer_rotation`** or force auto-rotate when taking control.\n");
        md.append("- **Shared Folder (`/sdcard/PocketAGY`):** Save user-accessible files in `/root/shared` (directly mapped to `/sdcard/PocketAGY`).\n\n");

        if (isSamsung) {
            md.append("## Samsung One UI Rule\n");
            md.append("- Always pass `--user 0` when installing or uninstalling packages (`adb install --user 0 -r ...`, `adb shell pm uninstall --user 0 ...`) so apps are never duplicated into Samsung Dual Messenger (`user 95`).\n\n");
        }

        md.append("## Built-in Android Skills\n");
        md.append("Six Android skills are pre-installed in `~/.gemini/config/skills/`: `android-phone-control`, `android-media-and-system`, `android-apps-and-files`, `android-dex-workspace`, `android-command-runner`, and `android-agent-swarms`.\n\n");

        md.append("## Screen Control Frame Overlay\n");
        md.append("- Running interactive `adb` commands automatically lights up the **Pocket AGY** perimeter border on the controlled screen (`display=0` phone or DeX display ID), auto-suspends cleanly during `screencap`/`uiautomator`, auto-pauses pill touch during `input tap/swipe`, and flashes pure white after capture.\n");
        md.append("- Manual endpoints: `http://127.0.0.1:18765/overlay/on?state=acting&label=Working&display=0`, `/overlay/thinking`, `/overlay/capture`, `/overlay/suspend`, and `/overlay/off`.\n\n");

        android.content.SharedPreferences p = ctx.getSharedPreferences(DaemonService.PREFS_NAME, Context.MODE_PRIVATE);
        if (p.getBoolean("restrict_apps", false)) {
            md.append("- **App Access Control is ACTIVE**: Only interact with packages listed in `/root/.pocket-agy/app_access.conf`.\n");
        }

        File geminiMd = new File(getRootfsDir(ctx), "root/.gemini/GEMINI.md");
        writeText(geminiMd, md.toString());
        syncAllowedApps(ctx);
    }

    public static void syncAllowedApps(Context ctx) {
        try {
            android.content.SharedPreferences p = ctx.getSharedPreferences(DaemonService.PREFS_NAME, Context.MODE_PRIVATE);
            boolean restrict = p.getBoolean("restrict_apps", false);
            java.util.Set<String> allowed = p.getStringSet("allowed_apps", new java.util.HashSet<>());
            StringBuilder sb = new StringBuilder();
            sb.append(restrict ? "MODE=allowlist\n" : "MODE=all\n");
            if (allowed != null) {
                for (String pkg : allowed) {
                    if (pkg != null && !pkg.trim().isEmpty()) {
                        sb.append(pkg.trim()).append('\n');
                    }
                }
            }
            File conf = new File(getRootfsDir(ctx), "root/.pocket-agy/app_access.conf");
            writeText(conf, sb.toString());
        } catch (Exception ignored) {}
    }

    public static String pairAndConnectAdb(Context ctx, String pairPort, String pairCode, String connPort) throws Exception {
        String pPort = pairPort != null ? pairPort.replaceAll("[^0-9]", "") : "";
        String pCode = pairCode != null ? pairCode.replaceAll("[^0-9]", "") : "";
        String cPort = connPort != null ? connPort.replaceAll("[^0-9]", "") : "";

        StringBuilder out = new StringBuilder();
        if (!pPort.isEmpty() && !pCode.isEmpty()) {
            String pairOut = runProotAndCapture(ctx, "adb pair 127.0.0.1:" + pPort + " " + pCode);
            out.append(pairOut);
            if (pairOut.contains("Failed") || pairOut.contains("error:")) {
                return out.toString();
            }
        }
        String targetPort = !cPort.isEmpty() ? cPort : "5555";
        String connOut = runProotAndCapture(ctx, "adb connect 127.0.0.1:" + targetPort + " && adb devices");
        out.append(connOut);
        return out.toString();
    }

    public static String getAdbDevices(Context ctx) throws Exception {
        return runProotAndCapture(ctx, "adb devices");
    }

    public static String enableMobileDataAdbAndOptimize(Context ctx, String currentPort) throws Exception {
        String cPort = currentPort != null ? currentPort.replaceAll("[^0-9]", "") : "";
        if (cPort.isEmpty() || cPort.length() > 5) cPort = "5555";

        String devicesOut = runProotAndCapture(ctx, "adb devices");
        String target = findConnectedLoopbackTarget(devicesOut, cPort);
        if (target == null) {
            runProotAndCapture(ctx, "adb connect 127.0.0.1:" + cPort);
            devicesOut = runProotAndCapture(ctx, "adb devices");
            target = findConnectedLoopbackTarget(devicesOut, cPort);
        }
        if (target == null) {
            return "No authorized self-ADB device found. Pair & Connect Wireless Debugging first.\n" + devicesOut.trim();
        }

        String cmd =
            "adb -s " + target + " shell \"/system/bin/device_config put activity_manager max_phantom_processes 2147483647; " +
            "settings put global settings_enable_monitor_phantom_procs false\" 2>&1 || true; " +
            "adb -s " + target + " tcpip 5555 2>&1; " +
            "sleep 2; " +
            "adb connect 127.0.0.1:5555 2>&1; " +
            "adb devices";
        return runProotAndCapture(ctx, cmd);
    }

    private static String findConnectedLoopbackTarget(String devicesOut, String preferredPort) {
        String preferred = "127.0.0.1:" + preferredPort;
        String fallback = null;
        for (String line : devicesOut.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("127.0.0.1:") && trimmed.endsWith("\tdevice")) {
                String serial = trimmed.split("\\s+")[0];
                if (serial.equals(preferred)) return serial;
                if (fallback == null) fallback = serial;
            }
        }
        return fallback;
    }

    private interface DownloadProgress {
        void onPercent(int pct);
    }

    private static void downloadFile(String urlStr, File outFile, DownloadProgress cb) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(true);
        int code = conn.getResponseCode();
        if (code >= 400) throw new RuntimeException("HTTP " + code + " downloading " + urlStr);
        long total = conn.getContentLengthLong();
        try (InputStream in = new BufferedInputStream(conn.getInputStream());
             FileOutputStream out = new FileOutputStream(outFile)) {
            byte[] buf = new byte[16384];
            long read = 0;
            int n;
            int lastPct = -1;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                read += n;
                if (total > 0) {
                    int pct = (int) (read * 100 / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        cb.onPercent(pct);
                    }
                }
            }
        }
    }

    private static void extractTarGz(File tarGz, File destDir) throws Exception {
        byte[] header = new byte[512];
        byte[] buf = new byte[16384];
        try (GZIPInputStream gis = new GZIPInputStream(new BufferedInputStream(new FileInputStream(tarGz)))) {
            while (true) {
                int hRead = readFully(gis, header, 0, 512);
                if (hRead < 512 || isZeroBlock(header)) break;

                String name = parseString(header, 0, 100);
                if (name.startsWith("./")) name = name.substring(2);
                byte type = header[156];
                long size = parseOctal(header, 124, 12);
                String linkName = parseString(header, 157, 100);

                String prefix = parseString(header, 345, 155);
                if (!prefix.isEmpty()) {
                    if (prefix.startsWith("./")) prefix = prefix.substring(2);
                    if (!prefix.isEmpty()) name = prefix + "/" + name;
                }

                if (!name.isEmpty()) {
                    File target = new File(destDir, name);
                    if (type == '5') {
                        target.mkdirs();
                    } else if (type == '2') {
                        if (target.getParentFile() != null) target.getParentFile().mkdirs();
                        if (target.exists()) target.delete();
                        try {
                            Os.symlink(linkName, target.getAbsolutePath());
                        } catch (Exception ignored) {}
                    } else if (type == '1') {
                        if (target.getParentFile() != null) target.getParentFile().mkdirs();
                        File orig = new File(destDir, linkName.startsWith("./") ? linkName.substring(2) : linkName);
                        if (orig.exists()) {
                            try {
                                Os.link(orig.getAbsolutePath(), target.getAbsolutePath());
                            } catch (Exception e) {
                                copyFile(orig, target);
                            }
                        }
                    } else if (type == '0' || type == 0) {
                        if (target.getParentFile() != null) target.getParentFile().mkdirs();
                        try (FileOutputStream fos = new FileOutputStream(target)) {
                            long rem = size;
                            while (rem > 0) {
                                int toRead = (int) Math.min(buf.length, rem);
                                int r = gis.read(buf, 0, toRead);
                                if (r == -1) break;
                                fos.write(buf, 0, r);
                                rem -= r;
                            }
                        }
                        int mode = (int) parseOctal(header, 100, 8);
                        if ((mode & 0111) != 0) {
                            target.setExecutable(true, false);
                        }
                        size = 0;
                    }
                }

                if (size > 0) {
                    skipFully(gis, size);
                }
                long pad = (512 - (size % 512)) % 512;
                if (type == '0' || type == 0) {
                    long origSize = parseOctal(header, 124, 12);
                    pad = (512 - (origSize % 512)) % 512;
                }
                if (pad > 0) skipFully(gis, pad);
            }
        }
    }

    private static int readFully(InputStream in, byte[] b, int off, int len) throws Exception {
        int total = 0;
        while (total < len) {
            int r = in.read(b, off + total, len - total);
            if (r == -1) break;
            total += r;
        }
        return total;
    }

    private static void skipFully(InputStream in, long n) throws Exception {
        byte[] tmp = new byte[4096];
        long rem = n;
        while (rem > 0) {
            int r = in.read(tmp, 0, (int) Math.min(tmp.length, rem));
            if (r == -1) break;
            rem -= r;
        }
    }

    private static boolean isZeroBlock(byte[] b) {
        for (byte v : b) if (v != 0) return false;
        return true;
    }

    private static String parseString(byte[] b, int off, int len) {
        int end = off;
        while (end < off + len && b[end] != 0) end++;
        return new String(b, off, end - off, StandardCharsets.UTF_8);
    }

    private static long parseOctal(byte[] b, int off, int len) {
        long val = 0;
        int i = off;
        int end = off + len;
        while (i < end && (b[i] == 0 || b[i] == ' ')) i++;
        while (i < end && b[i] >= '0' && b[i] <= '7') {
            val = (val << 3) + (b[i] - '0');
            i++;
        }
        return val;
    }

    private static void writeText(File f, String content) throws Exception {
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void copyFile(File src, File dst) throws Exception {
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
        dst.setExecutable(src.canExecute(), false);
    }

    private static String tail(String text, int lines) {
        String[] arr = text.split("\n");
        int start = Math.max(0, arr.length - lines);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < arr.length; i++) sb.append(arr[i]).append('\n');
        return sb.toString();
    }
}
