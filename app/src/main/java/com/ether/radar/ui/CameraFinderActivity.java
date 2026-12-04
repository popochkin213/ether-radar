package com.ether.radar.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.ether.radar.R;
import com.ether.radar.core.CameraProbe;
import com.ether.radar.core.CameraStatus;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.LanScanner;
import com.ether.radar.core.SecurityAudit;
import com.ether.radar.core.Snapshot;
import com.ether.radar.core.WifiNetwork;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Поиск камер: Wi-Fi-камеры в эфире + RTSP/HTTP-отклик в СВОЕЙ сети.
 * Честно разделяет «включена» (вещает Wi-Fi) и «пишет» (не определяется).
 */
public class CameraFinderActivity extends AppCompatActivity {

    private EtherEngine engine;
    private TextView tvAirCount;
    private TextView tvAirHint;
    private LinearLayout listAir;
    private TextView tvNetStatus;
    private LinearLayout listNet;
    private com.google.android.material.button.MaterialButton btnScan;

    private LanScanner lanScanner;
    private boolean netRunning;
    private String currentSsid;
    private String currentGateway;
    private String airSignature = "";
    private long lastAirBuild;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "camera-probe");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, LanScanner.Device> devices = new LinkedHashMap<>();
    private final Map<String, TextView> netRows = new LinkedHashMap<>();
    private final Map<String, CameraProbe.Result> results = new LinkedHashMap<>();
    private final Set<String> probed = new LinkedHashSet<>();

    private final EtherEngine.Listener engineListener = this::renderAir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_camera_finder);

        View root = findViewById(R.id.camera_finder_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, bars.top, 0, bars.bottom);
            return insets;
        });

        engine = EtherEngine.get(this);
        if (com.ether.radar.MainActivity.hasCorePermissions(this)) engine.start();
        tvAirCount = findViewById(R.id.tv_cam_air_count);
        tvAirHint = findViewById(R.id.tv_cam_air_hint);
        listAir = findViewById(R.id.list_cam_air);
        tvNetStatus = findViewById(R.id.tv_cam_net_status);
        listNet = findViewById(R.id.list_cam_net);
        btnScan = findViewById(R.id.btn_cam_scan);

        findViewById(R.id.btn_cam_back).setOnClickListener(v -> finish());
        btnScan.setOnClickListener(v -> {
            if (netRunning) {
                if (lanScanner != null) lanScanner.cancel();
                netRunning = false;
                tvNetStatus.setText("АУДИТ ОСТАНОВЛЕН");
                btnScan.setText("ПРОВЕРИТЬ СВОЮ СЕТЬ");
                return;
            }
            confirmScan();
        });

        renderAir();
        renderNetEmpty("НЕ СКАНИРОВАНО · нажми «Проверить свою сеть»");
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (engine != null) engine.addListener(engineListener);
        renderAir();
    }

    @Override
    protected void onStop() {
        if (engine != null) engine.removeListener(engineListener);
        if (lanScanner != null) lanScanner.cancel();
        netRunning = false;
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        pool.shutdownNow();
        super.onDestroy();
    }

    private void renderAir() {
        if (engine == null) return;
        Snapshot s = engine.snapshot();
        List<WifiNetwork> cameras = new ArrayList<>();
        for (WifiNetwork n : s.wifi) {
            if (CameraStatus.isCamera(n)) cameras.add(n);
        }
        Collections.sort(cameras, new Comparator<WifiNetwork>() {
            @Override
            public int compare(WifiNetwork a, WifiNetwork b) {
                return Integer.compare(b.signal(), a.signal());
            }
        });

        StringBuilder sig = new StringBuilder();
        for (WifiNetwork n : cameras) sig.append(n.bssid).append(':').append(n.signal()).append('|');
        long now = System.currentTimeMillis();
        boolean due = now - lastAirBuild > 1200;
        if (cameras.isEmpty()) {
            tvAirCount.setText("0");
            tvAirHint.setText("Камер по SSID/вендору пока не видно. "
                    + "Проверь свою сеть — камера может не вещать свой SSID.");
            if (!airSignature.isEmpty()) {
                listAir.removeAllViews();
                airSignature = "";
            }
            return;
        }
        tvAirCount.setText(String.valueOf(cameras.size()));
        tvAirHint.setText("Камера вещает Wi-Fi → она включена. Запись так не определяется.");
        if (!sig.toString().equals(airSignature) && due) {
            airSignature = sig.toString();
            lastAirBuild = now;
            listAir.removeAllViews();
            for (WifiNetwork n : cameras) listAir.addView(airRow(n), rowParams());
        }
    }

    private TextView airRow(WifiNetwork n) {
        TextView row = baseRow();
        long now = System.currentTimeMillis();
        String state = CameraStatus.airState(n, now);
        row.setText(n.displaySsid() + "\n"
                + CameraStatus.kind(n) + " · " + state + " · " + n.signal() + " dBm\n"
                + n.security + " · канал " + n.channel + " · " + n.vendor);
        row.setTextColor(ContextCompat.getColor(this, R.color.amber));
        row.setOnClickListener(v -> showAirDetails(n));
        return row;
    }

    private void showAirDetails(WifiNetwork n) {
        long now = System.currentTimeMillis();
        StringBuilder b = new StringBuilder();
        b.append("SSID      ").append(n.displaySsid()).append('\n');
        b.append("BSSID     ").append(n.bssid).append('\n');
        b.append("ТИП       ").append(CameraStatus.kind(n)).append('\n');
        b.append("В ЭФИРЕ   ").append(CameraStatus.airLine(n, now)).append('\n');
        b.append("СИГНАЛ    ").append(n.signal()).append(" dBm\n");
        b.append("КАНАЛ     ").append(n.channel).append(" · ").append(n.band).append('\n');
        b.append("ЗАЩИТА    ").append(n.security).append(n.wps ? " + WPS" : "").append('\n');
        b.append("ВЕНДОР    ").append(n.vendor).append('\n');
        b.append("ЗАПИСЬ    ").append(CameraStatus.recordingState()).append('\n');
        b.append("СВЯЗЬ     ").append(CameraStatus.connectedNote(currentSsid, n.displaySsid()))
                .append('\n');
        for (String issue : SecurityAudit.issues(n)) {
            b.append("• ").append(issue).append('\n');
        }
        b.append('\n').append(CameraStatus.meaning());
        new MaterialAlertDialogBuilder(this)
                .setTitle(n.displaySsid())
                .setMessage(b.toString())
                .setNeutralButton("AR-ПРИЗРАК", (d, w) -> {
                    Intent intent = new Intent(this, GhostActivity.class);
                    intent.putExtra(GhostActivity.EXTRA_ID, "wifi:" + n.bssid);
                    startActivity(intent);
                })
                .setPositiveButton("ЗАКРЫТЬ", null)
                .show();
    }

    private void confirmScan() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Только своя сеть")
                .setMessage("Будут проверены приватные адреса текущей Wi-Fi-сети, "
                        + "типовые порты камер и RTSP-отклик. Это аудит твоей сети. "
                        + "Чужие устройства не трогаем, трафик не перехватываем.")
                .setPositiveButton("ЭТО МОЯ СЕТЬ", (d, w) -> startNetScan())
                .setNegativeButton("ОТМЕНА", null)
                .show();
    }

    private void startNetScan() {
        netRunning = true;
        devices.clear();
        netRows.clear();
        results.clear();
        probed.clear();
        listNet.removeAllViews();
        renderNetEmpty("СКАНИРУЮ СВОЮ СЕТЬ…");
        btnScan.setText("ОСТАНОВИТЬ АУДИТ");
        if (lanScanner == null) lanScanner = new LanScanner(this);
        lanScanner.scan(new LanScanner.Callback() {
            @Override
            public void onInfo(String ssid, String ip, String gateway, String mask) {
                currentSsid = ssid;
                currentGateway = gateway;
                tvNetStatus.setText("СЕТЬ " + ssid + " · IP " + ip + " · ШЛЮЗ " + gateway);
                if (gateway != null && !gateway.isEmpty()) probeHost(gateway, "ШЛЮЗ");
            }

            @Override
            public void onProgress(int done, int total, LanScanner.Device device) {
                if (device != null && deviceIsCamera(device)) {
                    addDevice(device);
                }
            }

            @Override
            public void onFinished(List<LanScanner.Device> found) {
                netRunning = false;
                btnScan.setText("ПРОВЕРИТЬ ЕЩЁ РАЗ");
                if (netRows.isEmpty()) {
                    renderNetEmpty("ТИПОВЫХ КАМЕР НЕ НАЙДЕНО · RTSP-порты не отвечают");
                } else {
                    tvNetStatus.setText("НАЙДЕНО КАМЕР: " + netRows.size()
                            + " · ПРОВЕРЯЮ RTSP…");
                }
            }

            @Override
            public void onError(String message) {
                netRunning = false;
                btnScan.setText("ПРОВЕРИТЬ СВОЮ СЕТЬ");
                renderNetEmpty("ОШИБКА · " + message);
            }
        });
    }

    private void addDevice(LanScanner.Device device) {
        if (devices.containsKey(device.ip)) return;
        devices.put(device.ip, device);
        TextView row = baseRow();
        row.setText(device.ip + " · " + device.label() + "\n"
                + device.portsText() + " · " + device.vendor);
        row.setTextColor(ContextCompat.getColor(this, R.color.neon));
        row.setOnClickListener(v -> showNetDetails(device.ip));
        netRows.put(device.ip, row);
        listNet.addView(row, rowParams());
        probeHost(device.ip, device.label());
    }

    private void probeHost(String ip, String label) {
        if (ip == null || ip.isEmpty() || !probed.add(ip)) return;
        pool.execute(() -> {
            CameraProbe.Result result = CameraProbe.probe(ip);
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                results.put(ip, result);
                if (result.cameraLikely()) {
                    devices.computeIfAbsent(ip, k -> new LanScanner.Device(k,
                            new ArrayList<>(result.ports), false));
                    TextView row = netRows.get(ip);
                    if (row == null) {
                        addDeviceRowOnly(ip);
                        row = netRows.get(ip);
                    }
                    if (row != null) {
                        row.setText(ip + " · " + label + "\n" + result.state()
                                + "\n" + result.portsText());
                        row.setTextColor(ContextCompat.getColor(CameraFinderActivity.this,
                                result.rtsp ? R.color.neon : R.color.amber));
                    }
                    tvNetStatus.setText("КАМЕР В СЕТИ: " + netRows.size()
                            + " · RTSP " + (result.rtsp ? "ОТВЕЧАЕТ" : "ПРОВЕРЕН"));
                } else if (ip.equals(currentGateway) && netRows.isEmpty()) {
                    tvNetStatus.setText("ШЛЮЗ " + ip + " · " + result.state()
                            + " · не похож на камеру");
                }
            });
        });
    }

    private void addDeviceRowOnly(String ip) {
        if (netRows.containsKey(ip)) return;
        TextView row = baseRow();
        row.setText(ip + " · КАМЕРА?");
        row.setTextColor(ContextCompat.getColor(this, R.color.amber));
        row.setOnClickListener(v -> showNetDetails(ip));
        netRows.put(ip, row);
        listNet.addView(row, rowParams());
    }

    private void showNetDetails(String ip) {
        LanScanner.Device device = devices.get(ip);
        CameraProbe.Result result = results.get(ip);
        StringBuilder b = new StringBuilder();
        b.append("IP       ").append(ip).append('\n');
        if (device != null) {
            b.append("ТИП      ").append(device.label()).append('\n');
            b.append("MAC      ").append(device.mac).append('\n');
            b.append("ВЕНДОР   ").append(device.vendor).append('\n');
            b.append("ПОРТЫ    ").append(device.ports.isEmpty() ? "—"
                    : device.ports.toString()).append('\n');
        }
        if (result != null) {
            b.append("ОТКЛИК   ").append(result.state()).append('\n');
            b.append("RTSP     ").append(result.rtsp ? "ОТВЕЧАЕТ" : "НЕТ ОТВЕТА").append('\n');
        } else {
            b.append("ОТКЛИК   проверяется…\n");
        }
        b.append("ЗАПИСЬ   ").append(CameraStatus.recordingState()).append('\n');
        b.append("\n").append(CameraStatus.meaning());
        new MaterialAlertDialogBuilder(this)
                .setTitle("КАМЕРА · " + ip)
                .setMessage(b.toString())
                .setPositiveButton("ЗАКРЫТЬ", null)
                .show();
    }

    private static boolean deviceIsCamera(LanScanner.Device d) {
        if (d == null) return false;
        return d.ports.contains(554) || d.ports.contains(8554)
                || d.ports.contains(37777) || d.ports.contains(34567)
                || CameraProbe.cameraVendor(d.vendor);
    }

    private TextView baseRow() {
        TextView row = new TextView(this);
        row.setTextSize(9);
        row.setTypeface(android.graphics.Typeface.MONOSPACE);
        row.setTextColor(ContextCompat.getColor(this, R.color.text));
        row.setBackgroundResource(R.drawable.bg_cam_row);
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 9),
                Ui.dp(this, 10), Ui.dp(this, 9));
        row.setLineSpacing(Ui.dp(this, 2), 1f);
        return row;
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 7);
        return lp;
    }

    private void renderNetEmpty(String text) {
        listNet.removeAllViews();
        netRows.clear();
        tvNetStatus.setText(text);
    }
}
