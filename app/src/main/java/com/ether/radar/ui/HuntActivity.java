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
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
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
import com.ether.radar.core.CompassMath;
import com.ether.radar.core.EtherSonar;
import com.ether.radar.core.ExportManager;
import com.ether.radar.core.HuntSession;
import com.ether.radar.core.NearbyBuilder;
import com.ether.radar.core.NearbyItem;
import com.ether.radar.core.RssiLocalizer;
import com.ether.radar.core.ShareUtils;
import com.ether.radar.core.SignalInfo;
import com.ether.radar.core.Suspicion;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Охота 2.0: цель, подозрительность, RSSI-тренд, GPS-трейл, засечки,
 * «горячо/холодно», статистика и отчёт. Только пассивное наблюдение.
 */
public class HuntActivity extends AppCompatActivity {

    public static final String EXTRA_ADDRESS = "hunt_address";
    public static final String EXTRA_NAME = "hunt_name";
    public static final String EXTRA_TX = "hunt_tx";
    public static final String EXTRA_TYPE = "hunt_type";
    public static final String EXTRA_RISK = "hunt_risk";
    public static final String EXTRA_REASON = "hunt_reason";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final EtherSonar sonar = new EtherSonar();
    private final HuntSession session = new HuntSession();

    private TextView tvName;
    private TextView tvAddress;
    private TextView tvType;
    private TextView tvHeading;
    private TextView tvRisk;
    private TextView tvReason;
    private TextView tvRssi;
    private TextView tvDistance;
    private TextView tvStatus;
    private TextView tvHint;
    private TextView tvMax;
    private TextView tvTrend;
    private TextView tvSeen;
    private TextView tvAvg;
    private TextView tvMin;
    private TextView tvSamples;
    private TextView tvDuration;
    private TextView tvInfo;
    private TextView tvEstimate;
    private SignalTraceView trace;
    private HuntMapView mapView;
    private RssiLocalizer.Estimate estimate;
    private long lastEstimateAt;
    private int lastEstimateCount = -1;

    private ActivityResultLauncher<String[]> permissionLauncher;
    private BluetoothLeScanner scanner;
    private LocationManager locationManager;
    private android.hardware.SensorManager sensorManager;
    private android.hardware.Sensor rotationSensor;

    private String address;
    private String deviceName;
    private String type;
    private int txPower = -127;
    private int suspicionScore;
    private String suspicionReason;
    private int maxRssi = -127;
    private int lastRssi = -127;
    private float ema = -127;
    private float trendRef = -127;
    private float heading = -1;
    private float cameraHeading = -1;
    private double lat;
    private double lon;
    private float accuracy;
    private long lastSeen;
    private long lastTrendAt;
    private long lastSampleAt;
    private boolean scanning;
    private boolean gpsStarted;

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

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            if (location == null) return;
            lat = location.getLatitude();
            lon = location.getLongitude();
            accuracy = location.hasAccuracy() ? location.getAccuracy() : 0f;
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }
    };

    private final android.hardware.SensorEventListener compassListener =
            new android.hardware.SensorEventListener() {
                private final float[] rotation = new float[9];

                @Override
                public void onSensorChanged(android.hardware.SensorEvent event) {
                    android.hardware.SensorManager.getRotationMatrixFromVector(rotation, event.values);
                    float screen = CompassMath.screenAzimuth(rotation);
                    float camera = CompassMath.cameraAzimuth(rotation);
                    heading = CompassMath.smoothAngle(heading, screen, 0.28f);
                    cameraHeading = CompassMath.smoothAngle(cameraHeading, camera, 0.22f);
                    tvHeading.setText("ЭКРАН " + CompassMath.format(heading)
                            + " · КАМЕРА " + CompassMath.format(cameraHeading)
                            + " · " + CompassMath.accuracy(event.accuracy));
                }

                @Override
                public void onAccuracyChanged(android.hardware.Sensor sensor, int accuracy) {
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
                tvHint.setText("Сигнал пропал: цель могла сменить MAC или ты ушёл. "
                        + "Вернись на шаг назад и подожди.");
            } else {
                if (now - lastTrendAt > 2000) {
                    float delta = trendRef == -127 ? 0 : ema - trendRef;
                    trendRef = ema;
                    lastTrendAt = now;
                    showTrend(delta);
                }
                tvSeen.setText(String.format(Locale.US, "%.1f с назад",
                        (now - lastSeen) / 1000f));
                tvHint.setText("Иди 2–3 шага и смотри на тренд. "
                        + "Сигнал вырос — курс верный, упал — развернись.");
            }
            updateStats();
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
        type = getIntent().getStringExtra(EXTRA_TYPE);
        suspicionScore = getIntent().getIntExtra(EXTRA_RISK, -1);
        suspicionReason = getIntent().getStringExtra(EXTRA_REASON);
        if (address == null || address.isEmpty()) {
            finish();
            return;
        }
        if (deviceName == null || deviceName.isEmpty()) deviceName = "ЦЕЛЬ";
        if (type == null) type = NearbyBuilder.typeFromName(deviceName);
        if (type == null) type = NearbyItem.UNKNOWN;
        if (suspicionScore < 0) {
            Suspicion s = Suspicion.rough(type, NearbyItem.TRACKER.equals(type), false,
                    suspicionReason);
            suspicionScore = s.score;
            suspicionReason = s.reason;
        }

        tvName = findViewById(R.id.tv_hunt_name);
        tvAddress = findViewById(R.id.tv_hunt_address);
        tvType = findViewById(R.id.tv_hunt_type);
        tvHeading = findViewById(R.id.tv_hunt_heading);
        tvRisk = findViewById(R.id.tv_hunt_risk);
        tvReason = findViewById(R.id.tv_hunt_reason);
        tvRssi = findViewById(R.id.tv_hunt_rssi);
        tvDistance = findViewById(R.id.tv_hunt_distance);
        tvStatus = findViewById(R.id.tv_hunt_status);
        tvHint = findViewById(R.id.tv_hunt_hint);
        tvMax = findViewById(R.id.tv_hunt_max);
        tvTrend = findViewById(R.id.tv_hunt_trend);
        tvSeen = findViewById(R.id.tv_hunt_seen);
        tvAvg = findViewById(R.id.tv_hunt_avg);
        tvMin = findViewById(R.id.tv_hunt_min);
        tvSamples = findViewById(R.id.tv_hunt_samples);
        tvDuration = findViewById(R.id.tv_hunt_duration);
        tvInfo = findViewById(R.id.tv_hunt_info);
        tvEstimate = findViewById(R.id.tv_hunt_estimate);
        trace = findViewById(R.id.hunt_trace);
        mapView = findViewById(R.id.hunt_map);

        tvName.setText(deviceName);
        tvAddress.setText(address);
        SignalInfo.Info info = SignalInfo.of(type);
        tvType.setText("ТИП · " + info.title + " · BLE");
        tvInfo.setText(info.full());
        tvRisk.setText("ПОДОЗРИТЕЛЬНОСТЬ " + suspicionScore + "/100 · "
                + Suspicion.level(suspicionScore));
        tvRisk.setTextColor(ContextCompat.getColor(this,
                suspicionScore >= 80 ? R.color.magenta
                        : suspicionScore >= 50 ? R.color.amber : R.color.cyan));
        tvReason.setText(suspicionReason == null ? "оценка по типу сигнала" : suspicionReason);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        session.start(System.currentTimeMillis());

        permissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                    if (canScan()) startScan();
                    if (canLocate()) startGps();
                });

        findViewById(R.id.btn_hunt_stop).setOnClickListener(v -> {
            session.stop(System.currentTimeMillis());
            finish();
        });
        findViewById(R.id.btn_hunt_sound).setOnClickListener(v -> toggleSound());
        findViewById(R.id.btn_hunt_mark).setOnClickListener(v -> mark());
        findViewById(R.id.btn_hunt_export).setOnClickListener(v -> exportDialog());

        if (!canScan() || !canLocate()) permissionLauncher.launch(permissions());
        main.post(tick);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (canScan()) startScan();
        if (canLocate()) startGps();
        startCompass();
    }

    @Override
    protected void onStop() {
        stopScan();
        stopGps();
        if (sensorManager != null) sensorManager.unregisterListener(compassListener);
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

    private boolean canLocate() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private String[] permissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[]{Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.ACCESS_FINE_LOCATION};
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
            ScanSettings.Builder b = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0)
                    .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
                    .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    b.setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED);
                } catch (Exception ignored) {
                }
            }
            scanner.startScan(null, b.build(), scanCallback);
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

    private void startGps() {
        if (gpsStarted || !canLocate()) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
            if (locationManager == null) return;
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER,
                        4000, 3f, locationListener, Looper.getMainLooper());
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,
                        5000, 5f, locationListener, Looper.getMainLooper());
            }
            gpsStarted = true;
        } catch (Exception ignored) {
        }
    }

    private void stopGps() {
        if (!gpsStarted || locationManager == null) return;
        gpsStarted = false;
        try {
            locationManager.removeUpdates(locationListener);
        } catch (Exception ignored) {
        }
    }

    private void startCompass() {
        sensorManager = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        rotationSensor = sensorManager == null ? null
                : sensorManager.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR);
        if (rotationSensor == null) {
            tvHeading.setText("КОМПАС · ДАТЧИК НЕДОСТУПЕН");
            return;
        }
        sensorManager.registerListener(compassListener, rotationSensor,
                android.hardware.SensorManager.SENSOR_DELAY_UI);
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
        lastRssi = rssi;
        if (tx > -100) txPower = tx;
        boolean newMax = rssi > maxRssi;
        maxRssi = Math.max(maxRssi, rssi);
        ema = ema == -127 ? rssi : ema * 0.65f + rssi * 0.35f;
        if (trendRef == -127) trendRef = ema;
        trace.add(rssi);

        if (now - lastSampleAt > 1000 || newMax) {
            lastSampleAt = now;
            session.add(now, rssi, lat, lon, accuracy, false);
        }

        tvRssi.setText(String.valueOf(rssi));
        tvRssi.setTextColor(ContextCompat.getColor(this, colorFor(rssi)));
        tvDistance.setText(distanceLabel(rssi));
        tvMax.setText(maxRssi + " dBm");
        updateStats();
        if (newMax && rssi > -75) vibrate(35);
    }

    private void updateStats() {
        tvAvg.setText(session.avgRssi() + " dBm");
        tvMin.setText(session.minRssi() + " dBm");
        tvSamples.setText(String.valueOf(session.count()));
        tvDuration.setText(HuntSession.formatDuration(session.durationMs()));
        List<HuntSession.Sample> samples = session.samples();
        HuntSession.Sample last = samples.isEmpty() ? null : samples.get(samples.size() - 1);
        long now = System.currentTimeMillis();
        if (samples.size() >= 4
                && (samples.size() != lastEstimateCount || now - lastEstimateAt > 3000)) {
            lastEstimateCount = samples.size();
            lastEstimateAt = now;
            estimate = RssiLocalizer.estimate(samples, txPower);
        }
        if (estimate != null) {
            tvEstimate.setText("ЛОКАЛИЗАЦИЯ · " + estimate.line()
                    + " · ОЦЕНКА, НЕ ТОЧНЫЙ ПЕЛЕНГ");
        } else {
            tvEstimate.setText("ЛОКАЛИЗАЦИЯ · НУЖНО 4+ GPS-ТОЧКИ И ДВИЖЕНИЕ");
        }
        mapView.setData(samples, session.best(), last, estimate);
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
        return meters < 10
                ? String.format(Locale.US, "~%.1f м · грубо", meters)
                : String.format(Locale.US, "~%.0f м · грубо", meters);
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

    private void mark() {
        if (lastRssi <= -127) {
            Toast.makeText(this, "Нет сигнала для засечки", Toast.LENGTH_SHORT).show();
            return;
        }
        long now = System.currentTimeMillis();
        session.add(now, lastRssi, lat, lon, accuracy, true);
        lastSampleAt = now;
        updateStats();
        Toast.makeText(this, "Засечка сохранена в отчёт", Toast.LENGTH_SHORT).show();
    }

    private void exportDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Отчёт охоты")
                .setItems(new String[]{"CSV (точки)", "GPX (трейл)", "Текст"},
                        (dialog, which) -> {
                            if (which == 0) export("csv");
                            else if (which == 1) export("gpx");
                            else ShareUtils.shareText(this, session.summary(), "Отчёт охоты");
                        })
                .show();
    }

    private void export(String kind) {
        final String content = "csv".equals(kind) ? session.csv() : session.gpx();
        new Thread(() -> {
            try {
                File f = "csv".equals(kind)
                        ? ExportManager.saveHuntCsv(getApplicationContext(), content)
                        : ExportManager.saveHuntGpx(getApplicationContext(), content);
                runOnUiThread(() -> ShareUtils.shareFile(this, f,
                        "csv".equals(kind) ? "text/csv" : "application/gpx+xml",
                        "Охота ЭФИР"));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Не удалось сохранить отчёт", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void toggleSound() {
        if (sonar.isRunning()) sonar.stop();
        else sonar.start(new EtherSonar.Feed() {
            @Override
            public int count() {
                return Math.max(0, Math.round(ema + 95));
            }

            @Override
            public int strongest() {
                return Math.round(ema);
            }
        });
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

}
