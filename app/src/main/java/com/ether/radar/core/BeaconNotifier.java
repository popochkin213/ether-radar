package com.ether.radar.core;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import com.ether.radar.R;

/** Локальное уведомление, когда рядом кто-то ответил на маяк. */
public final class BeaconNotifier {

    private static final String CHANNEL = "beacon_replies";
    private static int counter;

    private BeaconNotifier() {
    }

    public static void notify(Context context, String text) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && ContextCompat.checkSelfPermission(context,
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            NotificationManager nm = (NotificationManager)
                    context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    "Сообщения в маяке", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Ответы других телефонов на твой BLE-маяк");
            nm.createNotificationChannel(channel);
            Notification n = new Notification.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_radar)
                    .setContentTitle("ЭФИР · сообщение в маяке")
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .build();
            nm.notify(++counter, n);
        } catch (Exception ignored) {
        }
    }
}
