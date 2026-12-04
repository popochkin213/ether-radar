package com.ether.radar.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.ether.radar.R;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.GeoPoint;
import com.ether.radar.core.HeatmapExporter;
import com.ether.radar.core.ExportManager;
import com.ether.radar.core.RfPoint;
import com.ether.radar.core.ShareUtils;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Офлайн-карта: где и какие сигналы были сильнее. */
public class HeatmapActivity extends AppCompatActivity {

    private EtherEngine engine;
    private HeatmapView map;
    private TextView stats;
    private ChipGroup filterGroup;
    private int filter;

    private final EtherEngine.Listener listener = this::render;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_heatmap);

        View root = findViewById(R.id.heat_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, bars.top, 0, bars.bottom);
            return insets;
        });

        engine = EtherEngine.get(this);
        map = findViewById(R.id.heat_map);
        stats = findViewById(R.id.tv_heat_stats);
        filterGroup = findViewById(R.id.heat_filter);

        findViewById(R.id.btn_heat_back).setOnClickListener(v -> finish());
        filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            filter = 0;
            if (!checkedIds.isEmpty()) {
                int id = checkedIds.get(0);
                if (id == R.id.heat_wifi) filter = 1;
                else if (id == R.id.heat_ble) filter = 2;
                else if (id == R.id.heat_cells) filter = 3;
            }
            render();
        });
        findViewById(R.id.btn_heat_geojson).setOnClickListener(v -> export(true));
        findViewById(R.id.btn_heat_csv).setOnClickListener(v -> export(false));
        findViewById(R.id.btn_heat_clear).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(this)
                        .setTitle("Очистить карту?")
                        .setMessage("Все точки сигнала этой сессии исчезнут. Маршрут в журнале останется.")
                        .setPositiveButton("ОЧИСТИТЬ", (d, w) -> {
                            engine.clearRfPoints();
                            render();
                        })
                        .setNegativeButton("ОТМЕНА", null)
                        .show());
        render();
    }

    @Override
    protected void onStart() {
        super.onStart();
        engine.addListener(listener);
        render();
    }

    @Override
    protected void onStop() {
        engine.removeListener(listener);
        super.onStop();
    }

    private void render() {
        List<RfPoint> all = engine.rfPointsCopy();
        List<RfPoint> shown = new ArrayList<>();
        int wifi = 0, ble = 0, cells = 0;
        int min = 0, max = -127;
        boolean anyGeo = false;
        for (RfPoint p : all) {
            if (p.kind == 0) wifi++;
            else if (p.kind == 1) ble++;
            else cells++;
            if (p.hasGeo()) {
                min = anyGeo ? Math.min(min, p.rssi) : p.rssi;
                max = Math.max(max, p.rssi);
                anyGeo = true;
            }
            if (filter == 0 || (filter == 1 && p.kind == 0)
                    || (filter == 2 && p.kind == 1) || (filter == 3 && p.kind == 2)) {
                shown.add(p);
            }
        }
        List<GeoPoint> track = engine.trackCopy();
        map.setData(shown, track);
        stats.setText(String.format(Locale.US,
                "ТОЧЕК %d · WI-FI %d · BLE %d · СОТЫ %d · %d…%d dBm",
                all.size(), wifi, ble, cells, min, max));
        stats.setTextColor(ContextCompat.getColor(this,
                shown.isEmpty() ? R.color.dim : R.color.cyan));
    }

    private void export(boolean geoJson) {
        List<RfPoint> all = engine.rfPointsCopy();
        List<RfPoint> shown = new ArrayList<>();
        for (RfPoint p : all) {
            if (filter == 0 || (filter == 1 && p.kind == 0)
                    || (filter == 2 && p.kind == 1) || (filter == 3 && p.kind == 2)) {
                shown.add(p);
            }
        }
        if (shown.isEmpty()) {
            Toast.makeText(this, "Нет точек для экспорта", Toast.LENGTH_SHORT).show();
            return;
        }
        final String content = geoJson
                ? HeatmapExporter.geoJson(shown, engine.trackCopy())
                : HeatmapExporter.csv(shown);
        new Thread(() -> {
            try {
                File f = geoJson
                        ? ExportManager.saveHeatGeoJson(getApplicationContext(), content)
                        : ExportManager.saveHeatCsv(getApplicationContext(), content);
                runOnUiThread(() -> ShareUtils.shareFile(this, f,
                        geoJson ? "application/geo+json" : "text/csv", "Карта сигнала"));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Не удалось сохранить", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }
}
