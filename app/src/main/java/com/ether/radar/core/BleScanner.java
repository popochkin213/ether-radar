package com.ether.radar.core;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.SparseArray;

import androidx.core.content.ContextCompat;

import java.util.List;
import java.util.Locale;

/** Пассивное BLE-сканирование: только реклама в эфире, без подключений. */
public final class BleScanner {

    public static final class Hit {
        public final String address;
        public final String name;
        public final String vendor;
        public final String trackerKind;
        public final String beaconMessage;
        public final String replyText;
        public final String appleHint;
        public final String serviceList;
        public final String manufacturerList;
        public final int rssi;
        public final int txPower;
        public final boolean connectable;
        public final boolean randomAddress;
        public final int serviceCount;
        public final long ts;

        Hit(String address, String name, String vendor, String trackerKind, String beaconMessage,
            String replyText, String appleHint, String serviceList, String manufacturerList,
            int rssi, int txPower, boolean connectable, boolean randomAddress,
            int serviceCount, long ts) {
            this.address = address;
            this.name = name;
            this.vendor = vendor;
            this.trackerKind = trackerKind;
            this.beaconMessage = beaconMessage;
            this.replyText = replyText;
            this.appleHint = appleHint;
            this.serviceList = serviceList;
            this.manufacturerList = manufacturerList;
            this.rssi = rssi;
            this.txPower = txPower;
            this.connectable = connectable;
            this.randomAddress = randomAddress;
            this.serviceCount = serviceCount;
            this.ts = ts;
        }
    }

    public interface Callback {
        void onBle(Hit hit);

        void onBleError(String message);
    }

    private final Context context;
    private final Callback callback;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final BeaconChunkAssembler beaconAssembler = new BeaconChunkAssembler();
    private BluetoothLeScanner scanner;
    private BluetoothAdapter adapter;
    private boolean started;
    private String lastError;
    private int scanMode = ScanSettings.SCAN_MODE_LOW_LATENCY;

    private final ScanCallback scanCallback = new ScanCallback() {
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
            error("BLE-сканер вернул ошибку " + errorCode);
        }
    };

    public BleScanner(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    public void start() {
        if (started) return;
        try {
            BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
            adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null) {
                error("Bluetooth недоступен");
                return;
            }
            if (!adapter.isEnabled()) {
                error("Bluetooth выключен");
                return;
            }
            scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) {
                error("BLE-сканер недоступен");
                return;
            }
            ScanSettings.Builder builder = new ScanSettings.Builder()
                    .setScanMode(scanMode)
                    .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                    .setReportDelay(0)
                    .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                    .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    builder.setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED);
                } catch (Exception ignored) {
                }
            }
            ScanSettings settings = builder.build();
            scanner.startScan(null, settings, scanCallback);
            started = true;
            lastError = null;
        } catch (SecurityException e) {
            error("Нет разрешения на Bluetooth-скан");
        } catch (Exception e) {
            error("Не удалось запустить BLE-сканер");
        }
    }

    public void stop() {
        if (!started) return;
        started = false;
        try {
            boolean canScan = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                    || ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN)
                    == PackageManager.PERMISSION_GRANTED;
            if (scanner != null && canScan) scanner.stopScan(scanCallback);
        } catch (Exception ignored) {
        }
    }

    public boolean isStarted() {
        return started;
    }

    public void setScanMode(int mode) {
        if (scanMode == mode) return;
        scanMode = mode;
        if (started) restart();
    }

    /** Перезапуск сканера, если OEM-прошивка тихо остановила BLE-скан. */
    public void restart() {
        stop();
        start();
    }

    private void handle(ScanResult result) {
        if (!started || result == null) return;
        try {
            final BluetoothDevice device = result.getDevice();
            String address;
            try {
                address = device.getAddress();
            } catch (SecurityException e) {
                address = "??:??:??:??:??:??";
            }
            ScanRecord record = result.getScanRecord();
            String name = record == null ? null : record.getDeviceName();
            if (name == null || name.trim().isEmpty()) {
                try {
                    name = device.getName();
                } catch (SecurityException ignored) {
                }
            }
            String trackerKind = TrackerSignatures.detect(record, name);
            String beaconMessage = null;
            String replyText = null;
            String appleHint = null;
            if (record != null) {
                byte[] apple = record.getManufacturerSpecificData(0x004C);
                if (apple != null && apple.length > 0) {
                    if (apple[0] == 0x10) appleHint = "APPLE NEARBY";
                    else if (apple[0] == 0x05) appleHint = "AIRDROP";
                    else if (apple[0] == 0x07 || apple[0] == 0x0E || apple[0] == 0x19) {
                        appleHint = "AIRPODS";
                    } else if (apple[0] != 0x12) appleHint = "APPLE";
                }
                byte[] custom = record.getManufacturerSpecificData(BeaconProtocol.COMPANY_ID);
                if (custom != null) {
                    replyText = BeaconProtocol.decodeReply(custom);
                    if (replyText == null) {
                        beaconMessage = BeaconProtocol.decode(custom);
                        if (beaconMessage == null) {
                            beaconMessage = beaconAssembler.accept(custom);
                        }
                    }
                }
            }
            int services = record == null || record.getServiceUuids() == null
                    ? 0 : record.getServiceUuids().size();
            String serviceList = serviceList(record);
            String manufacturerList = manufacturerList(record);
            boolean connectable = result.isConnectable();
            int txPower = record == null ? -127 : record.getTxPowerLevel();
            final Hit hit = new Hit(
                    address,
                    name == null ? "" : name,
                    VendorDb.fromMac(address),
                    trackerKind,
                    beaconMessage,
                    replyText,
                    appleHint,
                    serviceList,
                    manufacturerList,
                    result.getRssi(),
                    txPower,
                    connectable,
                    VendorDb.isRandomMac(address),
                    services,
                    System.currentTimeMillis());
            main.post(() -> callback.onBle(hit));
        } catch (Exception e) {
            error("Ошибка разбора BLE-пакета");
        }
    }

    private String serviceList(ScanRecord record) {
        if (record == null || record.getServiceUuids() == null
                || record.getServiceUuids().isEmpty()) return "—";
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (ParcelUuid p : record.getServiceUuids()) {
            if (p == null) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(p.getUuid().toString());
            if (++n >= 3) break;
        }
        if (n < record.getServiceUuids().size()) sb.append(" …");
        return sb.length() == 0 ? "—" : sb.toString();
    }

    private String manufacturerList(ScanRecord record) {
        if (record == null) return "—";
        SparseArray<byte[]> data = record.getManufacturerSpecificData();
        if (data == null || data.size() == 0) return "—";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < data.size(); i++) {
            int id = data.keyAt(i);
            if (sb.length() > 0) sb.append(", ");
            sb.append(VendorDb.companyName(id))
                    .append(String.format(Locale.US, " 0x%04X", id));
            if (i >= 2) break;
        }
        return sb.length() == 0 ? "—" : sb.toString();
    }

    private void error(String message) {
        if (message.equals(lastError)) return;
        lastError = message;
        final String m = String.format(Locale.ROOT, "%s", message);
        main.post(() -> callback.onBleError(m));
    }
}
