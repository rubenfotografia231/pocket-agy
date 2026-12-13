package io.github.sombra335.pocketagy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;

/**
 * DroidDeck-style Wireless Debugging pairing notification with inline RemoteInput,
 * allowing users to type the 6-digit pairing code directly in the notification shade
 * while keeping Developer Options -> "Pair device with pairing code" open on screen.
 */
public final class PairingNotificationHelper {

    public static final String CHANNEL_ID = "pocket_agy_pairing";
    public static final int NOTIF_ID = 102;
    public static final String KEY_PAIRING_CODE = "pairing_code";
    public static final String KEY_LAST_PAIRING_PORT = "last_pairing_port";
    public static final String KEY_LAST_CONNECT_PORT = "last_connect_port";
    public static final String ACTION_SUBMIT_CODE = "io.github.sombra335.pocketagy.ACTION_SUBMIT_PAIRING_CODE";
    public static final String ACTION_PAIRING_RESULT = "io.github.sombra335.pocketagy.ACTION_PAIRING_RESULT";
    public static final String EXTRA_SUCCESS = "success";
    public static final String EXTRA_MESSAGE = "message";

    private PairingNotificationHelper() {}

    public static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID,
                "Wireless ADB Pairing",
                NotificationManager.IMPORTANCE_HIGH
            );
            ch.setDescription("Inline reply notification to enter Wireless Debugging 6-digit pairing code");
            ch.enableLights(true);
            ch.setLightColor(Color.parseColor("#8B5CF6"));
            nm.createNotificationChannel(ch);
        }
    }

    public static void showPairingInputNotification(Context ctx, int detectedPort) {
        ensureChannel(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        SharedPreferences prefs = ctx.getSharedPreferences(DaemonService.PREFS_NAME, Context.MODE_PRIVATE);
        if (detectedPort > 0) {
            prefs.edit().putInt(KEY_LAST_PAIRING_PORT, detectedPort).apply();
        }
        int savedPort = prefs.getInt(KEY_LAST_PAIRING_PORT, 0);

        String title = (savedPort > 0)
            ? "Wireless Debugging · Port " + savedPort
            : "Wireless Debugging · Enter Pairing Code";
        String body = (savedPort > 0)
            ? "Tap 'Enter Code' below, type the 6-digit code from Developer Options, and send."
            : "Open 'Pair device with pairing code' in Developer Options, then tap 'Enter Code' below.";

        Notification.Builder nb = buildInputNotification(ctx, title, body);
        nm.notify(NOTIF_ID, nb.build());
    }

    public static void showWorkingNotification(Context ctx, String message) {
        ensureChannel(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Notification.Builder nb = new Notification.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Pocket AGY · Pairing Wireless ADB")
            .setContentText(message)
            .setColor(Color.parseColor("#8B5CF6"))
            .setProgress(0, 0, true)
            .setOngoing(true);
        nm.notify(NOTIF_ID, nb.build());
    }

    public static void showResultNotification(Context ctx, boolean success, String message) {
        ensureChannel(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (success) {
            Intent openIntent = new Intent(ctx, MainActivity.class);
            openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            int openFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            PendingIntent openPi = PendingIntent.getActivity(ctx, 201, openIntent, openFlags);

            Notification.Builder nb = new Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("Wireless ADB Paired & Connected")
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setColor(Color.parseColor("#10B981"))
                .setContentIntent(openPi)
                .setAutoCancel(true);
            nm.notify(NOTIF_ID, nb.build());
        } else {
            Notification.Builder nb = buildInputNotification(
                ctx,
                "Pairing Failed — Tap Enter Code to Retry",
                message
            );
            nb.setColor(Color.parseColor("#EF4444"));
            nm.notify(NOTIF_ID, nb.build());
        }
    }

    private static Notification.Builder buildInputNotification(Context ctx, String title, String body) {
        RemoteInput remoteInput = new RemoteInput.Builder(KEY_PAIRING_CODE)
            .setLabel("6-digit pairing code")
            .build();

        Intent replyIntent = new Intent(ctx, PairingCodeReceiver.class);
        replyIntent.setAction(ACTION_SUBMIT_CODE);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags |= PendingIntent.FLAG_MUTABLE;
        }
        PendingIntent replyPi = PendingIntent.getBroadcast(ctx, 200, replyIntent, flags);

        Notification.Action replyAction = new Notification.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Enter Code",
            replyPi
        ).addRemoteInput(remoteInput).build();

        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openPi = PendingIntent.getActivity(
            ctx,
            202,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new Notification.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setColor(Color.parseColor("#8B5CF6"))
            .setContentIntent(openPi)
            .addAction(replyAction)
            .setOnlyAlertOnce(true)
            .setOngoing(false);
    }
}
