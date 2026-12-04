package com.ether.radar.ui;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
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
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.ether.radar.R;
import com.ether.radar.core.EtherSonar;

import java.util.List;
import java.util.Locale;

/**
 * Активная охота за сигналом: идёшь и смотришь, растёт RSSI или падает.
 * Это не пеленгатор с антенной решёткой, а честный «горячо/холодно».
 */
public class HuntActivity extends AppCompatActivity {

    public static final String EXTRA_ADDRESS = "hunt_address";
    public static final String EXTRA_NAME = "hunt_name";
    public static final String EXTRA_TX = "hunt_tx";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final EtherSonar sonar = new EtherSonar();

    private TextView tvName;
    private TextView tvAddress;
    private TextView tvRssi;
    private TextView tvDistance;
    private TextView tvStatus;
    private TextView tvHint;
    private TextView tvMax;
    private TextView tvTrend;
    private TextView tvSeen;
    private SignalTraceView trace;

    private ActivityResultLauncher<String[]> permissionLauncher;
    private BluetoothLeScanner scanner;
    private String address;
    private String deviceName;
    private int txPower = -127;
    private int maxRssi = -127;
    private float ema = -127;
    private float trendRef = -127;
    private long lastSeen;
    private long trendAt;
    private boolean scanning;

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
            runOnUiThread(() -> setStatus("ОШИБКА BLE-СКАНЕРА " + errorCode, R.color.danger));
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            if (lastSeen == 0) {
                setStatus("ИЩУ СИГНАЛ…", R.color.amber);
                tvSeen.setText("—");
            } else if (now - lastSeen > 5000) {
                setStatus("ПОТЕРЯЛ · ПОДОЙДИ БЛИЖЕ", R.color.magenta);
                tvSeen.setText("ПОТЕРЯН");
                tvHint.setText("Сигнал пропал: метка могла сменить MAC или ты ушёл. "
                        + "Вернись на шаг назад и подожди.");
            } else {
                if (now - trendAt > 2000) {
                    float delta = trendRef == -127 ? 0 : ema - trendRef;
                    trendRef = ema;
                    trendAt = now;
                    showTrend(delta);
                }
                tvSeen.setText(String.format(Locale.US, "%.1f с назад",
                        (now - lastSeen) / 1000f));
                tvHint.setText("Иди 2–3 шага и смотри на тренд. "
                        + "Сигнал вырос — курс верный, упал — развернись.");
            }
            updateSoundButton();
            main.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_hunt);

        View root = findViewById(R.id.hunt_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, bars.top, 0, bars.bottom);
            return insets;
        });

        address = getIntent().getStringExtra(EXTRA_ADDRESS);
        deviceName = getIntent().getStringExtra(EXTRA_NAME);
        txPower = getIntent().getIntExtra(EXTRA_TX, -127);
        if (address == null || address.isEmpty()) {
            finish();
            return;
        }
        if (deviceName == null || deviceName.isEmpty()) deviceName = "BLE";

        tvName = findViewById(R.id.tv_hunt_name);
        tvAddress = findViewById(R.id.tv_hunt_address);
        tvRssi = findViewById(R.id.tv_hunt_rssi);
        tvDistance = findViewById(R.id.tv_hunt_distance);
        tvStatus = findViewById(R.id.tv_hunt_status);
        tvHint = findViewById(R.id.tv_hunt_hint);
        tvMax = findViewById(R.id.tv_hunt_max);
        tvTrend = findViewById(R.id.tv_hunt_trend);
        tvSeen = findViewById(R.id.tv_hunt_seen);
        trace = findViewById(R.id.hunt_trace);

        tvName.setText(deviceName);
        tvAddress.setText(address);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        permissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                    if (canScan()) startScan();
                    else setStatus("НЕТ ДОСТУПА К BLUETOOTH", R.color.danger);
                });

        findViewById(R.id.btn_hunt_stop).setOnClickListener(v -> finish());
        findViewById(R.id.btn_hunt_sound).setOnClickListener(v -> toggleSound());

        if (!canScan()) {
            permissionLauncher.launch(scanPermissions());
        }
        main.post(tick);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (canScan()) startScan();
    }

    @Override
    protected void onStop() {
        stopScan();
        if (sonar.isRunning()) sonar.stop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacks(tick);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onDestroy();
    }

    private boolean canScan() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private String[] scanPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[]{Manifest.permission.BLUETOOTH_SCAN};
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }

    private void startScan() {
        if (scanning) return;
        try {
            BluetoothManager manager = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null) {
                setStatus("BLUETOOTH НЕДОСТУПЕН", R.color.danger);
                return;
            }
            if (!adapter.isEnabled()) {
                setStatus("ВКЛЮЧИ BLUETOOTH", R.color.amber);
                return;
            }
            scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) {
                setStatus("BLE-СКАНЕР НЕДОСТУПЕН", R.color.danger);
                return;
            }
            ScanSettings settings = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0)
                    .build();
            scanner.startScan(null, settings, scanCallback);
            scanning = true;
            setStatus("ИЩУ СИГНАЛ…", R.color.amber);
        } catch (SecurityException e) {
            setStatus("НЕТ РАЗРЕШЕНИЯ НА BLE", R.color.danger);
        } catch (Exception e) {
            setStatus("НЕ УДАЛОСЬ ЗАПУСТИТЬ СКАНЕР", R.color.danger);
        }
    }

    private void stopScan() {
        if (!scanning) return;
        scanning = false;
        try {
            boolean perm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ? ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN)
                    == PackageManager.PERMISSION_GRANTED
                    : ContextCompat.checkSelfPermission(this,
                    Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
            if (scanner != null && perm) scanner.stopScan(scanCallback);
        } catch (Exception ignored) {
        }
    }

    private void handle(ScanResult result) {
        if (result == null || result.getDevice() == null) return;
        String found;
        try {
            found = result.getDevice().getAddress();
        } catch (Exception e) {
            return;
        }
        if (!address.equalsIgnoreCase(found)) return;
        final int rssi = result.getRssi();
        ScanRecord record = result.getScanRecord();
        final int tx = record == null ? -127 : record.getTxPowerLevel();
        runOnUiThread(() -> onSignal(rssi, tx));
    }

    private void onSignal(int rssi, int tx) {
        long now = System.currentTimeMillis();
        lastSeen = now;
        if (tx > -100) txPower = tx;

        boolean newMax = rssi > maxRssi;
        maxRssi = Math.max(maxRssi, rssi);
        ema = ema == -127 ? rssi : ema * 0.65f + rssi * 0.35f;
        if (trendRef == -127) trendRef = ema;
        trace.add(rssi);

        tvRssi.setText(String.valueOf(rssi));
        tvRssi.setTextColor(ContextCompat.getColor(this, colorFor(rssi)));
        tvMax.setText(maxRssi + " dBm");
        tvDistance.setText(distanceLabel(rssi));
        if (newMax && rssi > -75) vibrate(35);
    }

    private int colorFor(int rssi) {
        if (rssi >= -55) return R.color.neon;
        if (rssi >= -70) return R.color.cyan;
        if (rssi >= -82) return R.color.amber;
        return R.color.magenta;
    }

    private String distanceLabel(int rssi) {
        if (txPower <= -100) return "~? м · грубо";
        double meters = Math.pow(10, (txPower - rssi) / 20.0);
        meters = Math.max(0.2, Math.min(80, meters));
        if (meters < 10) {
            return String.format(Locale.US, "~%.1f м · грубо", meters);
        }
        return String.format(Locale.US, "~%.0f м · грубо", meters);
    }

    private void showTrend(float delta) {
        if (Math.abs(delta) < 1.5f) {
            tvTrend.setText("→ 0 дБ");
            tvTrend.setTextColor(ContextCompat.getColor(this, R.color.cyan));
            setStatus("СТАБИЛЬНО · ИДИ МЕДЛЕННО", R.color.cyan);
        } else if (delta > 0) {
            tvTrend.setText(String.format(Locale.US, "↑ +%.1f дБ", delta));
            tvTrend.setTextColor(ContextCompat.getColor(this, R.color.neon));
            setStatus("СИГНАЛ РАСТЁТ · КУРС ВЕРНЫЙ", R.color.neon);
        } else {
            tvTrend.setText(String.format(Locale.US, "↓ %.1f дБ", delta));
            tvTrend.setTextColor(ContextCompat.getColor(this, R.color.magenta));
            setStatus("СИГНАЛ ПАДАЕТ · РАЗВЕРНИСЬ", R.color.magenta);
        }
    }

    private void setStatus(String text, int color) {
        tvStatus.setText(text);
        tvStatus.setTextColor(ContextCompat.getColor(this, color));
    }

    private void toggleSound() {
        if (sonar.isRunning()) {
            sonar.stop();
        } else {
            sonar.start(new EtherSonar.Feed() {
                @Override
                public int count() {
                    return Math.max(0, Math.round(ema + 95));
                }

                @Override
                public int strongest() {
                    return Math.round(ema);
                }
            });
        }
        updateSoundButton();
    }

    private void updateSoundButton() {
        TextView button = findViewById(R.id.btn_hunt_sound);
        boolean on = sonar.isRunning();
        button.setText(on ? "ЗВУК: ВКЛ" : "ЗВУК: ВЫКЛ");
        button.setTextColor(ContextCompat.getColor(this, on ? R.color.neon : R.color.cyan));
    }

    private void vibrate(int ms) {
        try {
            Vibrator vibrator;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE);
                vibrator = vm == null ? null : vm.getDefaultVibrator();
            } else {
                vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            }
            if (vibrator == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms,
                        VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(ms);
            }
        } catch (Exception ignored) {
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
