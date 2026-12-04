package com.ether.radar.core;

import android.content.Context;
import android.net.wifi.ScanResult;
import android.net.wifi.rtt.RangingRequest;
import android.net.wifi.rtt.RangingResult;
import android.net.wifi.rtt.RangingResultCallback;
import android.net.wifi.rtt.WifiRttManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import java.util.List;
import java.util.Locale;

/** Wi-Fi RTT (802.11mc): реальная дистанция до поддерживающей точки доступа. */
public final class WifiRttHelper {

    public interface Callback {
        void onResult(String text);
    }

    private WifiRttHelper() {
    }

    public static boolean supported(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
        try {
            WifiRttManager manager = (WifiRttManager)
                    context.getSystemService(Context.WIFI_RTT_RANGING_SERVICE);
            return manager != null && manager.isAvailable();
        } catch (Exception e) {
            return false;
        }
    }

    public static void range(Context context, ScanResult ap, Callback callback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            callback.onResult("RTT требует Android 9+");
            return;
        }
        if (ap == null) {
            callback.onResult("Точка доступа не найдена в последнем скане");
            return;
        }
        try {
            WifiRttManager manager = (WifiRttManager)
                    context.getSystemService(Context.WIFI_RTT_RANGING_SERVICE);
            if (manager == null || !manager.isAvailable()) {
                callback.onResult("RTT недоступен на этом телефоне");
                return;
            }
            RangingRequest request = new RangingRequest.Builder()
                    .addAccessPoint(ap)
                    .build();
            manager.startRanging(request, ContextCompat.getMainExecutor(context),
                    new RangingResultCallback() {
                        @Override
                        public void onRangingFailure(int code) {
                            callback.onResult("AP не поддерживает 802.11mc или RTT запрещён (код "
                                    + code + ")");
                        }

                        @Override
                        public void onRangingResults(List<RangingResult> results) {
                            if (results == null || results.isEmpty()) {
                                callback.onResult("Нет ответа RTT");
                                return;
                            }
                            RangingResult r = results.get(0);
                            if (r.getStatus() != RangingResult.STATUS_SUCCESS) {
                                callback.onResult("RTT не удался (статус " + r.getStatus() + ")");
                                return;
                            }
                            int mm = r.getDistanceMm();
                            int rssi = r.getRssi();
                            String dist = mm >= 0
                                    ? String.format(Locale.US, "%.2f м", mm / 1000.0)
                                    : "—";
                            callback.onResult("Дистанция RTT: " + dist
                                    + "\nRSSI: " + rssi + " dBm"
                                    + "\n\nЭто расстояние до AP, не направление. "
                                    + "Точность зависит от 802.11mc и калибровки.");
                        }
                    });
        } catch (SecurityException e) {
            callback.onResult("Нужна точная геолокация и включённый Wi-Fi");
        } catch (Exception e) {
            callback.onResult("RTT не запустился: " + e.getClass().getSimpleName());
        }
    }
}
