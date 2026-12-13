package io.github.sombra335.pocketagy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.io.BufferedReader;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

public class DaemonService extends Service {

    public static final String ACTION_START = "io.github.sombra335.pocketagy.START_DAEMON";
    public static final String ACTION_STOP = "io.github.sombra335.pocketagy.STOP_DAEMON";
    public static final String ACTION_STATUS = "io.github.sombra335.pocketagy.DAEMON_STATUS";
    public static final String ACTION_TEST_OVERLAY = "io.github.sombra335.pocketagy.TEST_OVERLAY";
    public static final String ACTION_TEST_CAPTURE = "io.github.sombra335.pocketagy.TEST_CAPTURE";
    public static final String ACTION_REFRESH_OVERLAY = "io.github.sombra335.pocketagy.REFRESH_OVERLAY";
    public static final String EXTRA_DEVICE_NAME = "device_name";
    public static final String EXTRA_ADB_PORT = "adb_port";
    public static final String EXTRA_RUNNING = "running";

    public static final String PREFS_NAME = "pocket_agy_prefs";
    public static final String KEY_OVERLAY_MODE = "overlay_mode";
    public static final String KEY_OVERLAY_COLOR = "overlay_color";
    public static final String KEY_OVERLAY_THICKNESS = "overlay_thickness";
    public static final String KEY_OVERLAY_PILL = "overlay_pill";
    public static final String KEY_OVERLAY_SPIN = "overlay_spin";
    public static final String KEY_OVERLAY_CAPTURE_FLASH = "overlay_capture_flash";
    public static final String KEY_TOOL_PERMISSION = "tool_permission";
    public static final String KEY_AGENT_MODE = "agent_mode";
    public static final String KEY_ARTIFACT_POLICY = "artifact_review_policy";
    public static final String KEY_ALLOW_NON_WORKSPACE = "allow_non_workspace";

    private static final String CHANNEL_ID = "pocket_agy_daemon";
    private static final int NOTIF_ID = 101;
    private static final int OVERLAY_PORT = 18765;

    private static volatile boolean running = false;
    private Process prootProcess;
    private Thread workerThread;
    private PowerManager.WakeLock wakeLock;

    private ControlOverlayManager overlayManager;
    private ServerSocket overlayServer;
    private Thread overlayServerThread;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    public static boolean isRunning() {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        overlayManager = new ControlOverlayManager(this, () -> {
            stopDaemon();
            stopSelf();
        });
        applyOverlayStyleFromPrefs();
        startOverlayHttpServer();
        registerNetworkAutoReconnect();
    }

    private void registerNetworkAutoReconnect() {
        try {
            connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivityManager != null) {
                networkCallback = new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        if (!running) return;
                        new Thread(() -> {
                            try {
                                String port = getPrefs().getString("adb_port", "5555").replaceAll("[^0-9]", "");
                                if (port.isEmpty() || port.length() > 5) port = "5555";
                                EngineManager.runProotAndCapture(
                                    DaemonService.this,
                                    "adb connect 127.0.0.1:" + port + " >/dev/null 2>&1 || adb connect 127.0.0.1:5555 >/dev/null 2>&1 || true"
                                );
                            } catch (Exception ignored) {}
                        }).start();
                    }
                };
                connectivityManager.registerDefaultNetworkCallback(networkCallback);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            stopDaemon();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_TEST_OVERLAY.equals(action)) {
            applyOverlayStyleFromPrefs();
            overlayManager.showState(ControlOverlayManager.OverlayState.ACTING, "Preview · Clicking", android.view.Display.DEFAULT_DISPLAY, 5000L);
            if (!running) {
                stopSelfAfterDelay();
            }
            return START_NOT_STICKY;
        }
        if (ACTION_TEST_CAPTURE.equals(action)) {
            applyOverlayStyleFromPrefs();
            overlayManager.showCaptureFlash("Capturing screen", android.view.Display.DEFAULT_DISPLAY);
            if (!running) {
                stopSelfAfterDelay();
            }
            return START_NOT_STICKY;
        }
        if (ACTION_REFRESH_OVERLAY.equals(action)) {
            applyOverlayStyleFromPrefs();
            String mode = getPrefs().getString(KEY_OVERLAY_MODE, "auto");
            if ("always".equals(mode) && running) {
                overlayManager.showState(ControlOverlayManager.OverlayState.THINKING, "Thinking…", android.view.Display.DEFAULT_DISPLAY, 0L);
            } else if ("off".equals(mode) || !running) {
                overlayManager.hide();
            }
            return START_STICKY;
        }

        String deviceName = intent != null && intent.hasExtra(EXTRA_DEVICE_NAME)
            ? intent.getStringExtra(EXTRA_DEVICE_NAME)
            : EngineManager.getDefaultDeviceName(this);
        String adbPort = intent != null && intent.hasExtra(EXTRA_ADB_PORT)
            ? intent.getStringExtra(EXTRA_ADB_PORT)
            : "5555";

        startForeground(NOTIF_ID, buildNotification("Running as " + deviceName));
        applyOverlayStyleFromPrefs();
        if ("always".equals(getPrefs().getString(KEY_OVERLAY_MODE, "auto"))) {
            overlayManager.showState(ControlOverlayManager.OverlayState.THINKING, "Thinking…", android.view.Display.DEFAULT_DISPLAY, 0L);
        }
        startDaemon(deviceName, adbPort);
        return START_STICKY;
    }

    private SharedPreferences getPrefs() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    }

    private void applyOverlayStyleFromPrefs() {
        if (overlayManager == null) return;
        SharedPreferences p = getPrefs();
        String colorHex = p.getString(KEY_OVERLAY_COLOR, "#3B82F6");
        int color;
        try {
            color = Color.parseColor(colorHex);
        } catch (Exception e) {
            color = Color.parseColor("#3B82F6");
        }
        int thickness = p.getInt(KEY_OVERLAY_THICKNESS, 5);
        boolean showPill = p.getBoolean(KEY_OVERLAY_PILL, true);
        String spinDir = p.getString(KEY_OVERLAY_SPIN, "auto");
        boolean alwaysOn = "always".equals(p.getString(KEY_OVERLAY_MODE, "auto"));
        overlayManager.updateStyle(color, thickness, showPill, spinDir, alwaysOn);
    }

    private void stopSelfAfterDelay() {
        new Thread(() -> {
            try { Thread.sleep(5300); } catch (InterruptedException ignored) {}
            if (!running) {
                stopSelf();
            }
        }).start();
    }

    private void startOverlayHttpServer() {
        if (overlayServerThread != null) return;
        overlayServerThread = new Thread(() -> {
            try {
                overlayServer = new ServerSocket(OVERLAY_PORT, 8, InetAddress.getByName("127.0.0.1"));
                while (!Thread.currentThread().isInterrupted() && overlayServer != null && !overlayServer.isClosed()) {
                    try (Socket client = overlayServer.accept()) {
                        client.setSoTimeout(1500);
                        BufferedReader br = new BufferedReader(new InputStreamReader(client.getInputStream()));
                        String reqLine = br.readLine();
                        if (reqLine != null) {
                            handleOverlayRequest(reqLine);
                        }
                        OutputStream out = client.getOutputStream();
                        out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".getBytes(StandardCharsets.UTF_8));
                        out.flush();
                    } catch (Exception ignored) {}
                }
            } catch (Exception ignored) {}
        });
        overlayServerThread.start();
    }

    private void handleOverlayRequest(String reqLine) {
        if (overlayManager == null) return;
        String mode = getPrefs().getString(KEY_OVERLAY_MODE, "auto");
        if ("off".equals(mode)) {
            overlayManager.hide();
            return;
        }
        String path = reqLine;
        int sp1 = reqLine.indexOf(' ');
        if (sp1 > 0) {
            int sp2 = reqLine.indexOf(' ', sp1 + 1);
            path = sp2 > sp1 ? reqLine.substring(sp1 + 1, sp2) : reqLine.substring(sp1 + 1);
        }
        if (path.startsWith("/overlay/off")) {
            if ("auto".equals(mode)) {
                overlayManager.hide();
            }
            return;
        }
        int displayId = parseIntQueryParam(path, "display",
            parseIntQueryParam(path, "displayId", android.view.Display.DEFAULT_DISPLAY));
        if (displayId < 0 || displayId > 1000) {
            displayId = overlayManager.getTargetDisplayId();
        }

        if (path.startsWith("/overlay/capture") || path.startsWith("/overlay/blink")) {
            if (getPrefs().getBoolean(KEY_OVERLAY_CAPTURE_FLASH, true)) {
                String label = parseStringQueryParam(path, "label", "Capturing screen");
                applyOverlayStyleFromPrefs();
                overlayManager.showCaptureFlash(label, displayId);
            }
            return;
        }
        if (path.startsWith("/overlay/thinking") || path.startsWith("/overlay/idle")) {
            String label = parseStringQueryParam(path, "label", "Thinking…");
            applyOverlayStyleFromPrefs();
            long duration = "always".equals(mode) ? 0L : 8000L;
            overlayManager.showState(ControlOverlayManager.OverlayState.THINKING, label, displayId, duration);
            return;
        }
        if (path.startsWith("/overlay/on")) {
            String label = parseStringQueryParam(path, "label", "Controlling screen");
            String stateParam = parseStringQueryParam(path, "state", "acting");
            ControlOverlayManager.OverlayState state = "thinking".equalsIgnoreCase(stateParam) || "idle".equalsIgnoreCase(stateParam)
                ? ControlOverlayManager.OverlayState.THINKING
                : ControlOverlayManager.OverlayState.ACTING;
            applyOverlayStyleFromPrefs();
            long duration = "always".equals(mode) ? 0L : 8000L;
            overlayManager.showState(state, label, displayId, duration);
        }
    }

    private String parseStringQueryParam(String path, String key, String fallback) {
        int qMark = path.indexOf('?');
        if (qMark < 0) return fallback;
        String query = path.substring(qMark + 1);
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(key)) {
                String raw = pair.substring(eq + 1);
                try {
                    return URLDecoder.decode(raw, "UTF-8");
                } catch (Exception ignored) {
                    return raw;
                }
            }
        }
        return fallback;
    }

    private int parseIntQueryParam(String path, String key, int fallback) {
        String val = parseStringQueryParam(path, key, "");
        if (val.isEmpty()) return fallback;
        try {
            return Integer.parseInt(val.replaceAll("[^0-9-]", ""));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private synchronized void startDaemon(String deviceName, String adbPort) {
        if (running && prootProcess != null && prootProcess.isAlive()) {
            broadcastStatus(true);
            return;
        }
        if (prootProcess != null) {
            try { prootProcess.destroyForcibly(); } catch (Exception ignored) {}
            prootProcess = null;
        }
        running = true;
        broadcastStatus(true);

        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null && wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PocketAGY::DaemonWakeLock");
                wakeLock.acquire(10 * 60 * 60 * 1000L);
            }
        } catch (Exception ignored) {}

        workerThread = new Thread(() -> {
            String safeName = deviceName.replace("'", "").replace("\"", "");
            String safePort = adbPort.replaceAll("[^0-9]", "");
            if (safePort.isEmpty() || safePort.length() > 5) safePort = "5555";

            String adbCmd = "adb connect 127.0.0.1:" + safePort + " >/dev/null 2>&1 || true; ";
            if (!"5555".equals(safePort)) {
                adbCmd += "adb connect 127.0.0.1:5555 >/dev/null 2>&1 || true; ";
            }
            String cmd =
                "pkill -9 -x agy >/dev/null 2>&1 || true; " +
                adbCmd +
                "agy remote-control start --name '" + safeName + "' >/dev/null 2>&1 || true; " +
                "if [ -f /root/.gemini/antigravity-cli/antigravity-cli-daemon.pid ]; then " +
                "  kill $(cat /root/.gemini/antigravity-cli/antigravity-cli-daemon.pid) 2>/dev/null || true; " +
                "  sleep 1; " +
                "fi; " +
                "pkill -9 -x agy >/dev/null 2>&1 || true; " +
                "exec agy remote-control serve";

            Process localProc = null;
            try (FileOutputStream logOut = new FileOutputStream(EngineManager.getLogFile(this), false)) {
                try {
                    EngineManager.writePhoneMemory(this, safeName, safePort);
                    EngineManager.installAdbOverlayWrapper(this);
                    EngineManager.installAndroidSkills(this);
                    SharedPreferences p = getPrefs();
                    EngineManager.syncCliSettings(
                        this,
                        p.getString(KEY_TOOL_PERMISSION, "request-review"),
                        p.getString(KEY_AGENT_MODE, ""),
                        p.getString(KEY_ARTIFACT_POLICY, "asks-for-review"),
                        p.getBoolean(KEY_ALLOW_NON_WORKSPACE, false)
                    );
                    logOut.write(("Synced phone memory, overlay wrapper & CLI settings for " + safeName + "\n").getBytes(StandardCharsets.UTF_8));
                } catch (Exception memEx) {
                    logOut.write(("WARN: startup sync failed: " + memEx.getMessage() + "\n").getBytes(StandardCharsets.UTF_8));
                }
                localProc = EngineManager.createProotProcess(this, cmd).start();
                prootProcess = localProc;
                try (BufferedReader br = new BufferedReader(new InputStreamReader(localProc.getInputStream()))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        logOut.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                        logOut.flush();
                    }
                }
                localProc.waitFor();
            } catch (Exception e) {
                try (FileOutputStream logOut = new FileOutputStream(EngineManager.getLogFile(this), true)) {
                    logOut.write(("INFO: " + e.getMessage() + "\n").getBytes(StandardCharsets.UTF_8));
                } catch (Exception ignored) {}
            } finally {
                if (prootProcess == localProc) {
                    prootProcess = null;
                    running = false;
                    if (overlayManager != null) overlayManager.hide();
                    broadcastStatus(false);
                }
            }
        });
        workerThread.start();
    }

    private synchronized void stopDaemon() {
        running = false;
        if (overlayManager != null) {
            overlayManager.hide();
        }
        if (prootProcess != null) {
            prootProcess.destroyForcibly();
            prootProcess = null;
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            try { wakeLock.release(); } catch (Exception ignored) {}
        }
        broadcastStatus(false);
    }

    private void broadcastStatus(boolean isRunning) {
        Intent i = new Intent(ACTION_STATUS);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_RUNNING, isRunning);
        sendBroadcast(i);
    }

    private Notification buildNotification(String text) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID, "Pocket AGY Local Daemon", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }

        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);

        return b.setContentTitle("Pocket AGY")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentIntent(pi)
            .setOngoing(true)
            .build();
    }

    @Override
    public void onDestroy() {
        if (connectivityManager != null && networkCallback != null) {
            try { connectivityManager.unregisterNetworkCallback(networkCallback); } catch (Exception ignored) {}
            networkCallback = null;
        }
        if (overlayServer != null) {
            try { overlayServer.close(); } catch (Exception ignored) {}
            overlayServer = null;
        }
        if (overlayServerThread != null) {
            overlayServerThread.interrupt();
            overlayServerThread = null;
        }
        stopDaemon();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
