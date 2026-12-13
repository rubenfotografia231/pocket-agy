package io.github.sombra335.pocketagy;

import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Handles inline 6-digit Wireless Debugging pairing code replies sent from the notification shade.
 */
public class PairingCodeReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !PairingNotificationHelper.ACTION_SUBMIT_CODE.equals(intent.getAction())) {
            return;
        }
        Bundle results = RemoteInput.getResultsFromIntent(intent);
        if (results == null) return;
        CharSequence raw = results.getCharSequence(PairingNotificationHelper.KEY_PAIRING_CODE);
        if (raw == null) return;

        final String code = raw.toString().replaceAll("[^0-9]", "").trim();
        if (code.length() < 6) {
            PairingNotificationHelper.showResultNotification(
                context,
                false,
                "Please enter the full 6-digit pairing code shown in Developer Options."
            );
            return;
        }

        final PendingResult pendingResult = goAsync();
        final Context appCtx = context.getApplicationContext();
        PairingNotificationHelper.showWorkingNotification(appCtx, "Pairing with code " + code + "...");

        new Thread(() -> {
            try {
                SharedPreferences prefs = appCtx.getSharedPreferences(DaemonService.PREFS_NAME, Context.MODE_PRIVATE);
                int pairPort = prefs.getInt(PairingNotificationHelper.KEY_LAST_PAIRING_PORT, 0);
                int connPortSaved = prefs.getInt(PairingNotificationHelper.KEY_LAST_CONNECT_PORT, 0);

                // If pairing port wasn't cached yet, briefly listen via mDNS before pairing
                if (pairPort <= 0) {
                    final AtomicInteger foundPair = new AtomicInteger(0);
                    final AtomicInteger foundConn = new AtomicInteger(0);
                    final CountDownLatch latch = new CountDownLatch(1);
                    AdbDiscoveryHelper helper = new AdbDiscoveryHelper(appCtx, new AdbDiscoveryHelper.Listener() {
                        @Override
                        public void onPairingPortFound(int port) {
                            foundPair.set(port);
                            prefs.edit().putInt(PairingNotificationHelper.KEY_LAST_PAIRING_PORT, port).apply();
                            latch.countDown();
                        }

                        @Override
                        public void onConnectPortFound(int port) {
                            foundConn.set(port);
                            prefs.edit().putInt(PairingNotificationHelper.KEY_LAST_CONNECT_PORT, port).apply();
                        }
                    });
                    helper.start();
                    try {
                        latch.await(2500, TimeUnit.MILLISECONDS);
                    } finally {
                        helper.stop();
                    }
                    pairPort = foundPair.get();
                    if (connPortSaved <= 0) connPortSaved = foundConn.get();
                }

                if (pairPort <= 0) {
                    String err = "Could not detect the Wireless Debugging pairing port. Keep 'Pair device with pairing code' open on screen and try again.";
                    PairingNotificationHelper.showResultNotification(appCtx, false, err);
                    broadcastResult(appCtx, false, err);
                    return;
                }

                String connPort = (connPortSaved > 0)
                    ? String.valueOf(connPortSaved)
                    : prefs.getString("adb_port", "5555");
                if (connPort == null || connPort.trim().isEmpty()) connPort = "5555";

                String out = EngineManager.pairAndConnectAdb(appCtx, String.valueOf(pairPort), code, connPort).trim();
                boolean ok = (out.contains("connected to") || out.contains("already connected") || out.contains("Successfully paired"))
                    && !out.contains("Failed") && !out.contains("cannot connect");

                String summary = out.isEmpty() ? (ok ? "Paired & connected!" : "No output from adb pair.") : out;
                PairingNotificationHelper.showResultNotification(appCtx, ok, summary);
                broadcastResult(appCtx, ok, summary);
            } catch (Exception e) {
                String err = "Pairing error: " + e.getMessage();
                PairingNotificationHelper.showResultNotification(appCtx, false, err);
                broadcastResult(appCtx, false, err);
            } finally {
                pendingResult.finish();
            }
        }).start();
    }

    private static void broadcastResult(Context ctx, boolean success, String message) {
        Intent i = new Intent(PairingNotificationHelper.ACTION_PAIRING_RESULT);
        i.setPackage(ctx.getPackageName());
        i.putExtra(PairingNotificationHelper.EXTRA_SUCCESS, success);
        i.putExtra(PairingNotificationHelper.EXTRA_MESSAGE, message);
        ctx.sendBroadcast(i);
    }
}
