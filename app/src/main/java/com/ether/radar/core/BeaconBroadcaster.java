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

import java.util.Collections;
import java.util.List;

/**
 * Активный BLE-маяк: короткий текст одним пакетом, длинный — кусками.
 * Только собственный тестовый формат, без подделки AirTag/Find My и без атак.
 */
public final class BeaconBroadcaster {

    public interface Callback {
        void onStarted(String message);

        void onStopped();

        void onError(String message);
    }

    private long lifetimeMs = 5 * 60_000L;
    private int minutes = 5;

    private final Context context;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private BluetoothLeAdvertiser advertiser;
    private AdvertiseSettings settings;
    private List<byte[]> chunks = Collections.emptyList();
    private int chunkIndex;
    private boolean announced;
    private boolean running;
    private String message;

    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            if (running) stop();
        }
    };

    private final Runnable rotate = new Runnable() {
        @Override
        public void run() {
            if (!running || chunks.size() < 2 || advertiser == null) return;
            chunkIndex = (chunkIndex + 1) % chunks.size();
            boolean can = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                    || ContextCompat.checkSelfPermission(context,
                    Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
            try {
                if (can) advertiser.stopAdvertising(advertiseCallback);
            } catch (Exception ignored) {
            }
            main.postDelayed(() -> {
                if (running) startChunk(chunkIndex);
            }, 80);
            main.postDelayed(this, 700);
        }
    };

    private final AdvertiseCallback advertiseCallback = new AdvertiseCallback() {
        @Override
        public void onStartSuccess(AdvertiseSettings settingsInEffect) {
            main.post(() -> {
                if (!running || announced) return;
                announced = true;
                callback.onStarted(message);
                main.removeCallbacks(timeout);
                main.postDelayed(timeout, lifetimeMs);
            });
        }

        @Override
        public void onStartFailure(int errorCode) {
            main.post(() -> {
                if (announced) return; // один кусок не ушёл — попробуем следующий
                running = false;
                message = null;
                callback.onError("BLE-реклама не запустилась (код " + errorCode + ")");
            });
        }
    };

    public BeaconBroadcaster(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    public boolean start(String text) {
        return start(text, 5);
    }

    public boolean start(String text, int minutes) {
        if (running) stop();
        this.minutes = Math.max(1, Math.min(60, minutes));
        this.lifetimeMs = this.minutes * 60_000L;
        String clean = BeaconProtocol.sanitize(text);
        if (clean.isEmpty()) {
            callback.onError("Пустое сообщение маяка");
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
            if (adapter == null) {
                callback.onError("Bluetooth недоступен");
                return false;
            }
            if (!adapter.isEnabled()) {
                callback.onError("Bluetooth выключен");
                return false;
            }
            if (!adapter.isMultipleAdvertisementSupported()) {
                callback.onError("Телефон не умеет BLE-рекламу");
                return false;
            }
            advertiser = adapter.getBluetoothLeAdvertiser();
            if (advertiser == null) {
                callback.onError("BLE-реклама недоступна");
                return false;
            }
            byte[] single = BeaconProtocol.encode(clean);
            if (single != null) {
                chunks = Collections.singletonList(single);
            } else {
                chunks = BeaconProtocol.encodeChunks(clean);
            }
            if (chunks == null || chunks.isEmpty()) {
                callback.onError("Сообщение не кодируется");
                return false;
            }
            settings = new AdvertiseSettings.Builder()
                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                    .setConnectable(false)
                    .setTimeout(0)
                    .build();
            message = clean;
            chunkIndex = 0;
            announced = false;
            running = true;
            startChunk(0);
            main.removeCallbacks(rotate);
            if (chunks.size() > 1) main.postDelayed(rotate, 750);
            return true;
        } catch (SecurityException e) {
            callback.onError("Нет разрешения на BLE-рекламу");
        } catch (Exception e) {
            callback.onError("Маяк не запустился");
        }
        running = false;
        message = null;
        return false;
    }

    private void startChunk(int index) {
        if (!running || advertiser == null || chunks.isEmpty() || settings == null) return;
        boolean can = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || ContextCompat.checkSelfPermission(context,
                Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
        if (!can) return;
        try {
            byte[] payload = chunks.get(Math.max(0, Math.min(index, chunks.size() - 1)));
            AdvertiseData data = new AdvertiseData.Builder()
                    .addManufacturerData(BeaconProtocol.COMPANY_ID, payload)
                    .setIncludeDeviceName(false)
                    .build();
            advertiser.startAdvertising(settings, data, advertiseCallback);
        } catch (Exception e) {
            if (!announced) {
                running = false;
                message = null;
                callback.onError("Маяк не запустился");
            }
        }
    }

    public void stop() {
        main.removeCallbacks(timeout);
        main.removeCallbacks(rotate);
        boolean was = running;
        running = false;
        message = null;
        announced = false;
        chunks = Collections.emptyList();
        try {
            boolean canAdvertise = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                    || ContextCompat.checkSelfPermission(context,
                    Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED;
            if (advertiser != null && canAdvertise) {
                advertiser.stopAdvertising(advertiseCallback);
            }
        } catch (Exception ignored) {
        }
        if (was) callback.onStopped();
    }

    public boolean isRunning() {
        return running;
    }

    public String message() {
        return message;
    }

    public int minutes() {
        return minutes;
    }
}
