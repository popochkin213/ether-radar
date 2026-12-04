package com.ether.radar.core;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.ether.radar.MainActivity;
import com.ether.radar.R;

/**
 * Фоновый скан: держит ЭФИР живым, пока экран выключен.
 * Это foreground-service с постоянным уведомлением — без скрытой работы.
 */
public class EtherService extends Service {

    public static final String ACTION_START = "com.ether.radar.START_SCAN";
    public static final String ACTION_STOP = "com.ether.radar.STOP_SCAN";
    public static final String ACTION_RECORD = "com.ether.radar.TOGGLE_RECORD";
    private static final String CHANNEL = "ether_scan";
    private static final int NOTIFICATION_ID = 41;

    private static volatile boolean running;

    private final Handler main = new Handler(Looper.getMainLooper());
    private EtherEngine engine;
    private long lastNotificationAt;

    private final EtherEngine.Listener listener = () -> {
        long now = System.currentTimeMillis();
        if (now - lastNotificationAt > 4000) {
            lastNotificationAt = now;
            updateNotification();
        }
    };

    public static boolean isRunning() {
        return running;
    }

    public static void start(Context context) {
        Intent intent = new Intent(context, EtherService.class).setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, EtherService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        engine = EtherEngine.get(this);
        engine.addListener(listener);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startInForeground();
        engine.start();
        if (intent != null && ACTION_RECORD.equals(intent.getAction())) {
            engine.toggleRecording();
        }
        updateNotification();
        return START_STICKY;
    }

    private void startInForeground() {
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void updateNotification() {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIFICATION_ID, buildNotification());
        } catch (Exception ignored) {
        }
    }

    private Notification buildNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    "Фоновый скан ЭФИРА", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Сканирование Wi-Fi/BLE, пока приложение свёрнуто");
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(channel);
        }

        Snapshot s = engine == null ? null : engine.snapshot();
        String text = s == null
                ? "Wi-Fi · BLE · соты"
                : s.wifi.size() + " Wi-Fi · " + s.ble.size() + " BLE · "
                + s.followed() + " тревог" + (s.recording ? " · REC" : "");
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, EtherService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent record = new Intent(this, EtherService.class).setAction(ACTION_RECORD);
        PendingIntent recordPi = PendingIntent.getService(this, 3, record,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_radar)
                .setContentTitle("ЭФИР · фоновый скан")
                .setContentText(text)
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW);
        boolean recording = s != null && s.recording;
        builder.addAction(new NotificationCompat.Action.Builder(
                R.drawable.ic_radar, recording ? "СТОП REC" : "REC", recordPi).build());
        builder.addAction(new NotificationCompat.Action.Builder(
                R.drawable.ic_radar, "СТОП", stopPi).build());
        return builder.build();
    }

    @Override
    public void onDestroy() {
        if (engine != null) {
            engine.removeListener(listener);
            engine.stop();
        }
        running = false;
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
