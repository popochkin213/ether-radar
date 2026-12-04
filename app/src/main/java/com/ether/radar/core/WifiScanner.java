package com.ether.radar.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import java.util.Collections;
import java.util.List;

/** Пассивный приём результатов Wi-Fi-сканирования. */
public final class WifiScanner {

    public interface Callback {
        void onWifi(List<ScanResult> results, boolean cached);

        void onWifiError(String message);
    }

    private final Context context;
    private final WifiManager wifi;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean started;
    private long lastRequest;
    private String lastError;
    private int lastHash;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent intent) {
            deliver(false);
        }
    };

    public WifiScanner(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
        this.wifi = (WifiManager) this.context.getSystemService(Context.WIFI_SERVICE);
    }

    public void start() {
        if (started) return;
        started = true;
        try {
            IntentFilter filter = new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
            ContextCompat.registerReceiver(context, receiver, filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED);
        } catch (Exception e) {
            callback.onWifiError("Не удалось подписаться на сканер Wi-Fi");
        }
        requestScan();
        // Кэш прошлого скана полезен сразу, пока идёт новый.
        main.postDelayed(() -> deliver(true), 1200);
    }

    public void stop() {
        if (!started) return;
        started = false;
        try {
            context.unregisterReceiver(receiver);
        } catch (Exception ignored) {
        }
    }

    /** Отдать последний системный кэш без нового startScan (быстрее обновляет UI). */
    public void refreshCached() {
        if (started) deliver(true);
    }

    public boolean requestScan() {
        long now = System.currentTimeMillis();
        if (now - lastRequest < 15_000) return false;
        lastRequest = now;
        try {
            if (wifi == null) {
                error("Wi-Fi недоступен на этом устройстве");
                return false;
            }
            if (!wifi.isWifiEnabled()) {
                error("Wi-Fi выключен");
                return false;
            }
            boolean ok = wifi.startScan();
            if (!ok) {
                // Система часто отвечает false из-за лимита сканов — отдадим кэш.
                main.postDelayed(() -> deliver(true), 1500);
            }
            return ok;
        } catch (SecurityException e) {
            error("Нет разрешения на Wi-Fi-скан");
            return false;
        } catch (Exception e) {
            error("Сканер Wi-Fi не ответил");
            return false;
        }
    }

    private void deliver(boolean cached) {
        if (!started) return;
        try {
            List<ScanResult> results = wifi == null ? null : wifi.getScanResults();
            if (results == null) results = Collections.emptyList();
            int hash = 17;
            for (ScanResult r : results) {
                hash = hash * 31 + (r.BSSID == null ? 0 : r.BSSID.hashCode()) * 31 + r.level;
            }
            if (cached && hash == lastHash) return;
            lastHash = hash;
            callback.onWifi(results, cached);
            lastError = null;
        } catch (SecurityException e) {
            error("Геолокация нужна для Wi-Fi-скана");
        } catch (Exception e) {
            error("Не удалось прочитать результаты Wi-Fi");
        }
    }

    private void error(String message) {
        if (message.equals(lastError)) return;
        lastError = message;
        callback.onWifiError(message);
    }
}
