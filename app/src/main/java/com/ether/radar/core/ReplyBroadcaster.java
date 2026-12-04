package com.ether.radar.core;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

/** Короткий ответ на маяк: ещё одна BLE-реклама, без подключения. */
public final class ReplyBroadcaster {

    public interface Callback {
        void onStarted();

        void onStopped();

        void onError(String message);
    }

    private final Context context;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private BluetoothLeAdvertiser advertiser;
    private boolean running;

    private final Runnable timeout = () -> {
        if (running) stop();
    };

    private final AdvertiseCallback advertiseCallback = new AdvertiseCallback() {
        @Override
        public void onStartSuccess(AdvertiseSettings settingsInEffect) {
            main.post(() -> {
                if (!running) return;
                callback.onStarted();
                main.removeCallbacks(timeout);
                main.postDelayed(timeout, 60_000L);
            });
        }

        @Override
        public void onStartFailure(int errorCode) {
            main.post(() -> {
                running = false;
                callback.onError("Ответ не ушёл в эфир (код " + errorCode + ")");
            });
        }
    };

    public ReplyBroadcaster(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    public boolean start(String message) {
        if (running) stop();
        byte[] payload = BeaconProtocol.encodeReply(message);
        if (payload == null) {
            callback.onError("Пустой ответ");
            return false;
        }
        boolean permission = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE)
                == PackageManager.PERMISSION_GRANTED;
        if (!permission) {
            callback.onError("Нет разрешения на BLE-рекламу");
            return false;
        }
        try {
            BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                callback.onError("Bluetooth выключен");
                return false;
            }
            advertiser = adapter.getBluetoothLeAdvertiser();
            if (advertiser == null) {
                callback.onError("BLE-реклама недоступна");
                return false;
            }
            AdvertiseData data = new AdvertiseData.Builder()
                    .addManufacturerData(BeaconProtocol.COMPANY_ID, payload)
                    .setIncludeDeviceName(false)
                    .build();
            AdvertiseSettings settings = new AdvertiseSettings.Builder()
                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                    .setConnectable(false)
                    .setTimeout(0)
                    .build();
            running = true;
            advertiser.startAdvertising(settings, data, advertiseCallback);
            return true;
        } catch (Exception e) {
            running = false;
            callback.onError("Ответ не запустился");
            return false;
        }
    }

    public void stop() {
        main.removeCallbacks(timeout);
        boolean was = running;
        running = false;
        try {
            boolean canAdvertise = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                    || ContextCompat.checkSelfPermission(context,
                    Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
            if (advertiser != null && canAdvertise) advertiser.stopAdvertising(advertiseCallback);
        } catch (Exception ignored) {
        }
        if (was) callback.onStopped();
    }

    public boolean isRunning() {
        return running;
    }
}
