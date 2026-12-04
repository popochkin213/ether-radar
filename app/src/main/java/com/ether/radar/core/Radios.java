package com.ether.radar.core;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

/** Проверка и включение радиомодулей. */
public final class Radios {

    private Radios() {
    }

    public static boolean wifiEnabled(Context context) {
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            return wm != null && wm.isWifiEnabled();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean bluetoothSupported(Context context) {
        try {
            BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            return bm != null && bm.getAdapter() != null;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean bluetoothEnabled(Context context) {
        try {
            BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm == null ? null : bm.getAdapter();
            return adapter != null && adapter.isEnabled();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean locationEnabled(Context context) {
        return GpsTracker.locationEnabled(context);
    }

    public static void openLocationSettings(Activity activity) {
        try {
            activity.startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        } catch (Exception ignored) {
        }
    }

    public static void openWifiSettings(Activity activity) {
        try {
            activity.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
        } catch (Exception ignored) {
        }
    }

    public static void requestBluetooth(Activity activity) {
        boolean canAsk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || ContextCompat.checkSelfPermission(activity, Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
        if (!canAsk) {
            openBluetoothSettings(activity);
            return;
        }
        try {
            Intent intent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
            activity.startActivity(intent);
        } catch (Exception e) {
            openBluetoothSettings(activity);
        }
    }

    public static void openBluetoothSettings(Activity activity) {
        try {
            activity.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (Exception ignored) {
        }
    }

    public static String summary(Context context) {
        return "ГЕО " + (locationEnabled(context) ? "ВКЛ" : "ВЫКЛ")
                + " · WI-FI " + (wifiEnabled(context) ? "ВКЛ" : "ВЫКЛ")
                + " · BT " + (bluetoothEnabled(context) ? "ВКЛ" : "ВЫКЛ");
    }
}
