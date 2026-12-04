package com.ether.wear;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.widget.Button;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Wear OS: карманный BLE-радар на часах. */
public class WearActivity extends Activity {

    private final Map<String, Item> items = new LinkedHashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private BluetoothLeScanner scanner;
    private boolean scanning;
    private TextView status;
    private TextView count;
    private TextView strong;
    private TextView list;
    private Button button;

    private static final class Item {
        String name;
        int rssi;
        boolean tracker;
    }

    private final ScanCallback callback = new ScanCallback() {
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            handle(result);
        }

        @Override
        public void onBatchScanResults(List<ScanResult> results) {
            if (results == null) return;
            for (ScanResult r : results) handle(r);
        }

        @Override
        public void onScanFailed(int errorCode) {
            main.post(() -> {
                scanning = false;
                status.setText("ОШИБКА " + errorCode);
                button.setText("СКАН");
            });
        }
    };

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            render();
            if (scanning) main.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wear);
        status = findViewById(R.id.tv_wear_status);
        count = findViewById(R.id.tv_wear_count);
        strong = findViewById(R.id.tv_wear_strong);
        list = findViewById(R.id.tv_wear_list);
        button = findViewById(R.id.btn_wear_scan);
        button.setOnClickListener(v -> {
            if (scanning) stopScan();
            else startScan();
        });
        if (!hasPermission()) {
            requestPermissions(new String[]{
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.ACCESS_FINE_LOCATION
            }, 7);
        } else {
            startScan();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!scanning && hasPermission()) startScan();
    }

    @Override
    protected void onPause() {
        stopScan();
        super.onPause();
    }

    private boolean hasPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (hasPermission()) startScan();
        else status.setText("НЕТ РАЗРЕШЕНИЙ");
    }

    private void startScan() {
        if (scanning) return;
        try {
            BluetoothManager manager = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null) {
                status.setText("BT НЕТ");
                return;
            }
            if (!adapter.isEnabled()) {
                status.setText("ВКЛЮЧИ BT");
                return;
            }
            scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) {
                status.setText("BLE НЕТ");
                return;
            }
            ScanSettings.Builder b = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    b.setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED);
                } catch (Exception ignored) {
                }
            }
            scanner.startScan(null, b.build(), callback);
            scanning = true;
            status.setText("LIVE");
            button.setText("СТОП");
            main.removeCallbacks(refresh);
            main.post(refresh);
        } catch (Exception e) {
            status.setText("НЕТ ДОСТУПА");
        }
    }

    private void stopScan() {
        if (!scanning) return;
        scanning = false;
        try {
            if (scanner != null) scanner.stopScan(callback);
        } catch (Exception ignored) {
        }
        status.setText("ПАУЗА");
        button.setText("СКАН");
        main.removeCallbacks(refresh);
    }

    private void handle(ScanResult result) {
        if (result == null || result.getDevice() == null) return;
        BluetoothDevice device = result.getDevice();
        String address;
        try {
            address = device.getAddress();
        } catch (Exception e) {
            return;
        }
        ScanRecord record = result.getScanRecord();
        String name = record == null ? null : record.getDeviceName();
        if (name == null) {
            try {
                name = device.getName();
            } catch (Exception ignored) {
            }
        }
        String lower = name == null ? "" : name.toLowerCase();
        boolean tracker = lower.contains("airtag") || lower.contains("tile")
                || lower.contains("smarttag") || lower.contains("tracker");
        if (record != null && record.getManufacturerSpecificData() != null) {
            byte[] apple = record.getManufacturerSpecificData(0x004C);
            if (apple != null && apple.length > 0 && apple[0] == 0x12) tracker = true;
            if (record.getManufacturerSpecificData(0x0117) != null) tracker = true;
        }
        final Item item = new Item();
        item.name = name == null || name.isEmpty() ? address : name;
        item.rssi = result.getRssi();
        item.tracker = tracker;
        boolean isNew = !items.containsKey(address);
        items.put(address, item);
        if (isNew && tracker) vibrate();
        main.post(this::render);
    }

    private void render() {
        List<Item> sorted = new ArrayList<>(items.values());
        sorted.sort(Comparator.comparingInt(a -> -a.rssi));
        count.setText(String.valueOf(sorted.size()));
        if (sorted.isEmpty()) {
            strong.setText("СИЛЬНЕЙШИЙ · —");
            list.setText("");
            return;
        }
        strong.setText("СИЛЬНЕЙШИЙ · " + sorted.get(0).rssi + " dBm");
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Item i : sorted) {
            if (n++ > 0) sb.append('\n');
            if (i.tracker) sb.append("! ");
            sb.append(i.name).append("  ").append(i.rssi);
            if (n >= 5) break;
        }
        list.setText(sb.toString());
    }

    private void vibrate() {
        try {
            Vibrator v;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE);
                v = vm == null ? null : vm.getDefaultVibrator();
            } else {
                v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            }
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(60);
            }
        } catch (Exception ignored) {
        }
    }
}
