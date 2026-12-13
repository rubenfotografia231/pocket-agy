package io.github.sombra335.pocketagy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.io.BufferedReader;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class DaemonService extends Service {

    public static final String ACTION_START = "io.github.sombra335.pocketagy.START_DAEMON";
    public static final String ACTION_STOP = "io.github.sombra335.pocketagy.STOP_DAEMON";
    public static final String ACTION_STATUS = "io.github.sombra335.pocketagy.DAEMON_STATUS";
    public static final String EXTRA_DEVICE_NAME = "device_name";
    public static final String EXTRA_ADB_PORT = "adb_port";
    public static final String EXTRA_RUNNING = "running";

    private static final String CHANNEL_ID = "pocket_agy_daemon";
    private static final int NOTIF_ID = 101;

    private static volatile boolean running = false;
    private Process prootProcess;
    private Thread workerThread;
    private PowerManager.WakeLock wakeLock;

    public static boolean isRunning() {
        return running;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            stopDaemon();
            stopSelf();
            return START_NOT_STICKY;
        }

        String deviceName = intent != null && intent.hasExtra(EXTRA_DEVICE_NAME)
            ? intent.getStringExtra(EXTRA_DEVICE_NAME)
            : EngineManager.getDefaultDeviceName(this);
        String adbPort = intent != null && intent.hasExtra(EXTRA_ADB_PORT)
            ? intent.getStringExtra(EXTRA_ADB_PORT)
            : "5555";

        startForeground(NOTIF_ID, buildNotification("Running as " + deviceName));
        startDaemon(deviceName, adbPort);
        return START_STICKY;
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

            // Clean any stale agy remote-control serve, connect self-ADB, register instance name, then exec serve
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
                    logOut.write(("Synced phone memory (/root/.gemini/GEMINI.md) for " + safeName + "\n").getBytes(StandardCharsets.UTF_8));
                } catch (Exception memEx) {
                    logOut.write(("WARN: phone memory sync failed: " + memEx.getMessage() + "\n").getBytes(StandardCharsets.UTF_8));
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
                    broadcastStatus(false);
                }
            }
        });
        workerThread.start();
    }

    private synchronized void stopDaemon() {
        running = false;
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
        stopDaemon();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
