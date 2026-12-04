package com.ether.radar.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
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

import com.ether.radar.MainActivity;
import com.ether.radar.R;
import com.ether.radar.core.BleDevice;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.LanScanner;
import com.ether.radar.core.ShareUtils;
import com.ether.radar.core.Snapshot;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.Locale;

/** Антижучок: RF, Wi-Fi, своя сеть, ИК-камера и отчёт. */
public class SweepActivity extends AppCompatActivity {

    private TextView tvRisk;
    private TextView tvReasons;
    private TextView tvRf;
    private TextView tvWifi;
    private TextView tvNet;
    private TextView tvNetList;
    private TextView tvCameraStatus;
    private TextView btnTorch;
    private SurfaceView surfaceView;
    private Camera camera;
    private boolean torch;
    private boolean netBusy;
    private EtherEngine engine;
    private LanScanner lanScanner;
    private int netCount;
    private ActivityResultLauncher<String> cameraPermission;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_sweep);

        View root = findViewById(R.id.sweep_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, bars.top, 0, bars.bottom);
            return insets;
        });

        engine = EtherEngine.get(this);
        tvRisk = findViewById(R.id.tv_sweep_risk);
        tvReasons = findViewById(R.id.tv_sweep_reasons);
        tvRf = findViewById(R.id.tv_sweep_rf);
        tvWifi = findViewById(R.id.tv_sweep_wifi);
        tvNet = findViewById(R.id.tv_sweep_net);
        tvNetList = findViewById(R.id.tv_sweep_net_list);
        tvCameraStatus = findViewById(R.id.tv_sweep_camera_status);
        btnTorch = findViewById(R.id.btn_sweep_torch);
        surfaceView = findViewById(R.id.sweep_camera);
        lanScanner = new LanScanner(this);

        findViewById(R.id.btn_sweep_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_sweep_ble).setOnClickListener(v -> openTab(R.id.nav_ble));
        findViewById(R.id.btn_sweep_wifi).setOnClickListener(v -> openTab(R.id.nav_wifi));
        findViewById(R.id.btn_sweep_net).setOnClickListener(v -> confirmNetScan());
        findViewById(R.id.btn_sweep_report).setOnClickListener(v -> report());
        btnTorch.setOnClickListener(v -> toggleTorch());

        cameraPermission = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted) openCamera();
                    else tvCameraStatus.setText("Нет разрешения на камеру · остальные проверки работают");
                });

        surfaceView.getHolder().addCallback(new SurfaceHolder.Callback() {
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
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        if (hasCameraPermission() && surfaceView.getHolder().getSurface() != null) openCamera();
    }

    @Override
    protected void onPause() {
        releaseCamera();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (lanScanner != null) lanScanner.cancel();
        super.onStop();
    }

    private void render() {
        Snapshot s = engine.snapshot();
        int trackers = 0;
        int followed = 0;
        for (BleDevice d : s.ble) {
            if (d.trackerKind != null) trackers++;
            if (d.followed) followed++;
        }
        int open = s.openWifi();
        int twins = s.twinWifi();
        int wps = 0;
        for (com.ether.radar.core.WifiNetwork n : s.wifi) if (n.wps) wps++;
        int risk = Math.min(100, followed * 35 + trackers * 12 + twins * 25 + open * 8 + wps * 5);
        tvRisk.setText(risk + "/100 · " + com.ether.radar.core.Suspicion.level(risk));
        tvRisk.setTextColor(ContextCompat.getColor(this,
                risk >= 80 ? R.color.magenta : risk >= 50 ? R.color.amber
                        : risk >= 20 ? R.color.cyan : R.color.neon));
        StringBuilder reasons = new StringBuilder();
        if (followed > 0) reasons.append("хвостов: ").append(followed).append(" · ");
        if (trackers > 0) reasons.append("меток: ").append(trackers).append(" · ");
        if (twins > 0) reasons.append("двойников: ").append(twins).append(" · ");
        if (open > 0) reasons.append("открытых Wi-Fi: ").append(open).append(" · ");
        if (wps > 0) reasons.append("WPS: ").append(wps).append(" · ");
        tvReasons.setText(reasons.length() == 0 ? "Явных признаков нет. Проверь ИК-камеру и свою сеть."
                : reasons.substring(0, reasons.length() - 3));
        tvRf.setText("МЕТОК " + trackers + " · ХВОСТОВ " + followed
                + " · BLE " + s.ble.size());
        tvWifi.setText("ОТКРЫТЫХ " + open + " · ДВОЙНИКОВ " + twins + " · WPS " + wps
                + " · СЕТЕЙ " + s.wifi.size());
    }

    private void confirmNetScan() {
        if (netBusy) {
            lanScanner.cancel();
            netBusy = false;
            tvNet.setText("АУДИТ ОСТАНОВЛЕН");
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Только своя сеть")
                .setMessage("Будут проверены приватные адреса текущей Wi-Fi-сети и порты. "
                        + "Подтверди, что сеть твоя или есть разрешение владельца. "
                        + "Трафик чужих устройств не перехватывается.")
                .setPositiveButton("ЭТО МОЯ СЕТЬ", (d, w) -> startNetScan())
                .setNegativeButton("ОТМЕНА", null)
                .show();
    }

    private void startNetScan() {
        netBusy = true;
        netCount = 0;
        tvNet.setText("СКАНИРУЮ СВОЮ СЕТЬ…");
        tvNetList.setText("");
        lanScanner.scan(new LanScanner.Callback() {
            @Override
            public void onInfo(String ssid, String ip, String gateway, String mask) {
                tvNet.setText("СЕТЬ " + ssid + " · " + ip);
            }

            @Override
            public void onProgress(int done, int total, LanScanner.Device device) {
                if (device != null) {
                    netCount++;
                    String line = device.ip + " · " + device.label();
                    String old = tvNetList.getText().toString();
                    if (old.length() < 600) {
                        tvNetList.setText(old + (old.isEmpty() ? "" : "\n") + line);
                    }
                }
            }

            @Override
            public void onFinished(List<LanScanner.Device> devices) {
                netBusy = false;
                tvNet.setText("НАЙДЕНО " + devices.size() + " УСТРОЙСТВ");
            }

            @Override
            public void onError(String message) {
                netBusy = false;
                tvNet.setText("ОШИБКА · " + message);
            }
        });
    }

    private void report() {
        Snapshot s = engine.snapshot();
        String text = "ЭФИР · антижучок\n"
                + tvRisk.getText() + "\n"
                + tvReasons.getText() + "\n"
                + tvRf.getText() + "\n"
                + tvWifi.getText() + "\n"
                + tvNet.getText() + "\n"
                + tvNetList.getText() + "\n"
                + "ИК-камера: визуальная проверка.\n"
                + "Пассивное наблюдение, без перехвата трафика.";
        ShareUtils.shareText(this, text, "Отчёт антижучка");
    }

    private void openTab(int tab) {
        Intent intent = new Intent(this, MainActivity.class)
                .putExtra(MainActivity.EXTRA_TAB, tab)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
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
            if (p.getSupportedFocusModes() != null
                    && p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)) {
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
            }
            camera.setParameters(p);
            camera.setDisplayOrientation(90);
            camera.setPreviewDisplay(surfaceView.getHolder());
            camera.startPreview();
            tvCameraStatus.setText("Смотри на ИК-точки в темноте. Фонарь — для подсветки.");
        } catch (Exception e) {
            releaseCamera();
            tvCameraStatus.setText("Камера недоступна: " + e.getClass().getSimpleName());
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
        torch = false;
        btnTorch.setText("ФОНАРЬ: ВЫКЛ");
    }

    private void toggleTorch() {
        if (camera == null) {
            Toast.makeText(this, "Камера не готова", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Camera.Parameters p = camera.getParameters();
            List<String> modes = p.getSupportedFlashModes();
            if (modes == null || (!modes.contains(Camera.Parameters.FLASH_MODE_TORCH)
                    && !modes.contains(Camera.Parameters.FLASH_MODE_ON))) {
                Toast.makeText(this, "Фонарь недоступен", Toast.LENGTH_SHORT).show();
                return;
            }
            torch = !torch;
            p.setFlashMode(torch ? Camera.Parameters.FLASH_MODE_TORCH
                    : Camera.Parameters.FLASH_MODE_OFF);
            camera.setParameters(p);
            btnTorch.setText(torch ? "ФОНАРЬ: ВКЛ" : "ФОНАРЬ: ВЫКЛ");
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось переключить фонарь", Toast.LENGTH_SHORT).show();
        }
    }
}
