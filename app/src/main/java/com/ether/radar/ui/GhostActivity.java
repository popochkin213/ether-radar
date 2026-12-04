package com.ether.radar.ui;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.ether.radar.MainActivity;
import com.ether.radar.R;
import com.ether.radar.core.BleDevice;
import com.ether.radar.core.CameraStatus;
import com.ether.radar.core.CompassMath;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.GhostMath;
import com.ether.radar.core.NearbyBuilder;
import com.ether.radar.core.NearbyItem;
import com.ether.radar.core.Snapshot;
import com.ether.radar.core.WifiNetwork;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * AR-режим «Призрак»: живая камера, компас, кольца вероятности по RSSI.
 * Никакого фальшивого пеленга: цель «где-то на этом кольце».
 */
public class GhostActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "ghost_id";

    private GhostView ghost;
    private SurfaceView surface;
    private TextView tvStatus;
    private TextView tvHeading;
    private TextView tvSelected;
    private TextView tvMeta;
    private TextView tvHint;
    private LinearLayout targetList;

    private EtherEngine engine;
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private Camera camera;
    private ActivityResultLauncher<String> cameraPermission;

    private float heading = -1;
    private float pitch;
    private String selectedId;
    private String chipSignature = "";
    private long lastChipBuild;
    private final List<GhostView.Target> targets = new ArrayList<>();

    private final EtherEngine.Listener engineListener = this::refresh;
    private final SensorEventListener sensorListener = new SensorEventListener() {
        private final float[] rotation = new float[9];
        private final float[] orientation = new float[3];

        @Override
        public void onSensorChanged(SensorEvent event) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values);
            SensorManager.getOrientation(rotation, orientation);
            float rawHeading = CompassMath.cameraAzimuth(rotation);
            float up = -rotation[8];
            up = Math.max(-1f, Math.min(1f, up));
            float rawPitch = (float) Math.toDegrees(Math.asin(up));
            if (rawHeading >= 0) {
                heading = CompassMath.smoothAngle(heading, rawHeading, 0.32f);
                pitch = pitch + (rawPitch - pitch) * 0.28f;
                ghost.setOrientation(heading, pitch);
                tvHeading.setText(String.format(Locale.US,
                        "КУРС %s · НАКЛОН %+.0f° · ТОЧНОСТЬ %s",
                        CompassMath.format(heading), pitch, CompassMath.accuracy(event.accuracy)));
            } else {
                heading = -1;
                ghost.setOrientation(-1, pitch);
                tvHeading.setText("ПОДНИМИ ТЕЛЕФОН ВЕРТИКАЛЬНО · КОМПАС ЖДЁТ");
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_ghost);

        View hud = findViewById(R.id.ghost_hud);
        ViewCompat.setOnApplyWindowInsetsListener(hud, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(Ui.dp(this, 14), bars.top + Ui.dp(this, 8),
                    Ui.dp(this, 14), bars.bottom + Ui.dp(this, 10));
            return insets;
        });

        ghost = findViewById(R.id.ghost_view);
        surface = findViewById(R.id.ghost_camera);
        tvStatus = findViewById(R.id.tv_ghost_status);
        tvHeading = findViewById(R.id.tv_ghost_heading);
        tvSelected = findViewById(R.id.tv_ghost_selected);
        tvMeta = findViewById(R.id.tv_ghost_meta);
        tvHint = findViewById(R.id.tv_ghost_hint);
        targetList = findViewById(R.id.ghost_targets);
        selectedId = getIntent().getStringExtra(EXTRA_ID);

        findViewById(R.id.btn_ghost_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_ghost_torch).setOnClickListener(v -> toggleTorch());

        engine = EtherEngine.get(this);
        if (MainActivity.hasCorePermissions(this)) engine.start();
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        rotationSensor = sensorManager == null ? null
                : sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);

        cameraPermission = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted) {
                        if (surface.getHolder().getSurface() != null) openCamera();
                    } else {
                        ghost.setCameraReady(false);
                        tvStatus.setText("AR · БЕЗ КАМЕРЫ");
                    }
                });

        surface.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
                if (hasCameraPermission()) openCamera();
            }

            @Override
            public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
            }

            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {
                releaseCamera();
            }
        });

        if (!hasCameraPermission()) cameraPermission.launch(Manifest.permission.CAMERA);
        refresh();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (engine != null) engine.addListener(engineListener);
        if (sensorManager != null && rotationSensor != null) {
            sensorManager.registerListener(sensorListener, rotationSensor,
                    SensorManager.SENSOR_DELAY_GAME);
        } else {
            tvHeading.setText("КОМПАС НЕДОСТУПЕН · НУЖЕН ДАТЧИК ВРАЩЕНИЯ");
            ghost.setOrientation(-1, 0);
        }
        if (hasCameraPermission() && surface.getHolder().getSurface() != null) openCamera();
    }

    @Override
    protected void onStop() {
        if (sensorManager != null) sensorManager.unregisterListener(sensorListener);
        releaseCamera();
        if (engine != null) engine.removeListener(engineListener);
        super.onStop();
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void openCamera() {
        if (camera != null || !hasCameraPermission()) return;
        try {
            camera = Camera.open();
            Camera.Parameters p = camera.getParameters();
            if (p.getSupportedFocusModes() != null && p.getSupportedFocusModes()
                    .contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)) {
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
            }
            Camera.Size best = null;
            if (p.getSupportedPreviewSizes() != null) {
                for (Camera.Size size : p.getSupportedPreviewSizes()) {
                    if (size.width == 1280 && size.height == 720) best = size;
                }
            }
            if (best != null) p.setPreviewSize(best.width, best.height);
            camera.setParameters(p);
            camera.setDisplayOrientation(90);
            camera.setPreviewDisplay(surface.getHolder());
            camera.startPreview();

            // В портретной ориентации ширина экрана — это вертикальный угол сенсора.
            float fovH = p.getVerticalViewAngle();
            float fovV = p.getHorizontalViewAngle();
            if (fovH < 25 || fovH > 100) fovH = 52f;
            if (fovV < 25 || fovV > 120) fovV = 66f;
            ghost.setFov(fovH, fovV);
            ghost.setCameraReady(true);
            tvStatus.setText("AR · LIVE");
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.neon));
        } catch (Exception e) {
            releaseCamera();
            ghost.setCameraReady(false);
            tvStatus.setText("AR · БЕЗ КАМЕРЫ");
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.amber));
        }
    }

    private void releaseCamera() {
        if (camera == null) return;
        try {
            camera.stopPreview();
            camera.release();
        } catch (Exception ignored) {
        }
        camera = null;
    }

    private void toggleTorch() {
        if (camera == null) {
            tvHint.setText("Фонарь недоступен: камера не открыта");
            return;
        }
        try {
            Camera.Parameters p = camera.getParameters();
            boolean torch = Camera.Parameters.FLASH_MODE_TORCH.equals(p.getFlashMode());
            p.setFlashMode(torch ? Camera.Parameters.FLASH_MODE_OFF
                    : Camera.Parameters.FLASH_MODE_TORCH);
            camera.setParameters(p);
            tvHint.setText(torch ? "Фонарь выключен" : "Фонарь включён · подсветка в темноте");
        } catch (Exception e) {
            tvHint.setText("Фонарь недоступен на этой камере");
        }
    }

    private void refresh() {
        if (engine == null) return;
        Snapshot s = engine.snapshot();
        targets.clear();

        for (BleDevice d : s.ble) {
            int signal = d.signal();
            if (signal < -105) continue;
            boolean tracker = d.looksLikeTracker() || d.isBeacon() || d.followed;
            boolean named = !"БЕЗ ИМЕНИ".equals(d.displayName());
            if (!tracker && !named && d.appleHint == null
                    && !NearbyBuilder.isPhoneLikely(d)) continue;
            String label;
            if (d.followed) label = "ХВОСТ · " + d.displayName();
            else if (d.isBeacon()) label = "МАЯК";
            else if (d.trackerKind != null) label = d.trackerKind + " · " + d.displayName();
            else label = d.displayName();
            float distance = GhostMath.distanceMeters(signal, d.txPower);
            targets.add(new GhostView.Target("ble:" + d.address, label,
                    tracker ? 2 : 1, signal, distance,
                    GhostMath.uncertaintyMeters(distance),
                    GhostMath.confidence(signal, d.sightings), tracker));
        }

        for (WifiNetwork n : s.wifi) {
            boolean cam = CameraStatus.isCamera(n);
            boolean hotspot = NearbyBuilder.isHotspotLike(n);
            if (!cam && !hotspot) continue;
            float distance = GhostMath.distanceMeters(n.signal(), GhostMath.DEFAULT_WIFI_TX);
            String label = cam ? "КАМЕРА · " + n.displaySsid() : n.displaySsid();
            targets.add(new GhostView.Target("wifi:" + n.bssid, label, 0,
                    n.signal(), distance, GhostMath.uncertaintyMeters(distance),
                    GhostMath.confidence(n.signal(), n.sightings), false));
        }

        GhostView.Target requested = findIn(targets, selectedId);
        Collections.sort(targets, new Comparator<GhostView.Target>() {
            @Override
            public int compare(GhostView.Target a, GhostView.Target b) {
                if (a.tracker != b.tracker) return a.tracker ? -1 : 1;
                return Integer.compare(b.rssi, a.rssi);
            }
        });
        if (targets.size() > 8) targets.subList(8, targets.size()).clear();
        // выбранная цель не должна выпадать из списка из-за лимита
        if (requested != null && findIn(targets, requested.id) == null) {
            if (targets.size() >= 8) targets.remove(targets.size() - 1);
            targets.add(requested);
        }

        if (selectedId == null || findIn(targets, selectedId) == null) {
            selectedId = targets.isEmpty() ? null : targets.get(0).id;
        }
        ghost.setSelectedId(selectedId);
        ghost.setTargets(targets);
        updateSelected();
        updateChips();
    }

    private GhostView.Target findIn(List<GhostView.Target> list, String id) {
        if (id == null) return null;
        for (GhostView.Target t : list) {
            if (t.id != null && t.id.equals(id)) return t;
        }
        return null;
    }

    private GhostView.Target find(String id) {
        return findIn(targets, id);
    }

    private void updateSelected() {
        GhostView.Target t = find(selectedId);
        if (t == null) {
            tvSelected.setText("ЦЕЛЕЙ НЕТ");
            tvMeta.setText("Сканирую эфир. Включи Bluetooth или подожди Wi-Fi-скан.");
            tvHint.setText("Призрак появится, когда рядом будет сигнал.");
            return;
        }
        String kind = t.tracker ? "МЕТКА / ХВОСТ"
                : t.kind == 0 ? "WI-FI" : "BLE-УСТРОЙСТВО";
        tvSelected.setText(t.label);
        tvMeta.setText(String.format(Locale.US,
                "%s · %d dBm · %s ± %s · уверенность %d%%",
                kind, t.rssi, GhostMath.distanceLabel(t.distance),
                GhostMath.distanceLabel(t.radius), t.confidence));
        tvHint.setText(t.tracker
                ? "Кольцо — где цель может быть. Иди в сторону 360°: чем сильнее сигнал, тем меньше кольцо."
                : "Одна антенна не даёт направление. Кольцо — честная зона вероятности. Двигайся и наблюдай за RSSI.");
    }

    private void updateChips() {
        StringBuilder sig = new StringBuilder();
        for (GhostView.Target t : targets) {
            sig.append(t.id).append(':').append(Math.round(t.distance)).append('|');
        }
        sig.append("sel=").append(selectedId);
        long now = System.currentTimeMillis();
        if (sig.toString().equals(chipSignature) || now - lastChipBuild < 900) return;
        chipSignature = sig.toString();
        lastChipBuild = now;

        List<GhostView.Target> ordered = new ArrayList<>(targets);
        GhostView.Target selected = find(selectedId);
        if (selected != null) {
            ordered.remove(selected);
            ordered.add(0, selected);
        }

        targetList.removeAllViews();
        int limit = Math.min(6, ordered.size());
        for (int i = 0; i < limit; i++) {
            GhostView.Target t = ordered.get(i);
            TextView chip = new TextView(this);
            int color = t.tracker ? R.color.magenta : t.kind == 0 ? R.color.neon : R.color.cyan;
            chip.setText((t.id.equals(selectedId) ? "◉ " : "○ ") + t.label
                    + " · " + GhostMath.distanceLabel(t.distance));
            chip.setTextSize(9);
            chip.setTypeface(android.graphics.Typeface.MONOSPACE);
            chip.setTextColor(ContextCompat.getColor(this, color));
            chip.setBackgroundResource(R.drawable.bg_live);
            chip.setPadding(Ui.dp(this, 10), Ui.dp(this, 6),
                    Ui.dp(this, 10), Ui.dp(this, 6));
            chip.setOnClickListener(v -> {
                selectedId = t.id;
                ghost.setSelectedId(selectedId);
                updateSelected();
                chipSignature = "";
                updateChips();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(Ui.dp(this, 6));
            targetList.addView(chip, lp);
        }
        if (targets.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("нет целей · сканирую");
            empty.setTextSize(9);
            empty.setTextColor(ContextCompat.getColor(this, R.color.dim));
            targetList.addView(empty);
        }
    }
}
