package com.ether.radar.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.ether.radar.R;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.Event;
import com.ether.radar.core.ExportManager;
import com.ether.radar.core.GeoPoint;
import com.ether.radar.core.Place;
import com.ether.radar.core.PlaceMatcher;
import com.ether.radar.core.ShareUtils;
import com.ether.radar.core.Snapshot;
import com.ether.radar.core.WifiNetwork;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LogFragment extends Fragment {

    private EtherEngine engine;
    private TextView tvPlace;
    private TextView tvDuration;
    private TextView tvDistance;
    private TextView tvPoints;
    private TextView tvWifi;
    private TextView tvBle;
    private TextView tvAlerts;
    private TextView tvPlacesEmpty;
    private LinearLayout listPlaces;
    private LinearLayout listEvents;
    private MaterialButton btnRecord;
    private MaterialButton btnRename;
    private MaterialButton btnWigle;
    private MaterialButton btnGpx;
    private String placesSignature = "";
    private String eventsSignature = "";

    private final EtherEngine.Listener listener = this::render;

    public LogFragment() {
        super(R.layout.fragment_log);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        engine = EtherEngine.get(requireContext());
        tvPlace = view.findViewById(R.id.tv_log_place);
        tvDuration = view.findViewById(R.id.tv_duration);
        tvDistance = view.findViewById(R.id.tv_distance);
        tvPoints = view.findViewById(R.id.tv_points);
        tvWifi = view.findViewById(R.id.tv_wifi);
        tvBle = view.findViewById(R.id.tv_ble);
        tvAlerts = view.findViewById(R.id.tv_alerts);
        tvPlacesEmpty = view.findViewById(R.id.tv_places_empty);
        listPlaces = view.findViewById(R.id.list_places);
        listEvents = view.findViewById(R.id.list_events);
        btnRecord = view.findViewById(R.id.btn_log_record);
        btnRename = view.findViewById(R.id.btn_rename);
        btnWigle = view.findViewById(R.id.btn_export_wigle);
        btnGpx = view.findViewById(R.id.btn_export_gpx);
        view.findViewById(R.id.btn_heatmap).setOnClickListener(v ->
                startActivity(new android.content.Intent(requireContext(), HeatmapActivity.class)));

        btnRecord.setOnClickListener(v -> {
            engine.toggleRecording();
            render();
        });
        btnRename.setOnClickListener(v -> renamePlace());
        btnWigle.setOnClickListener(v -> exportWigle());
        btnGpx.setOnClickListener(v -> exportGpx());
        render();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (engine != null) {
            engine.addListener(listener);
            render();
        }
    }

    @Override
    public void onStop() {
        if (engine != null) engine.removeListener(listener);
        super.onStop();
    }

    private void render() {
        if (!isAdded() || getView() == null || engine == null) return;
        Snapshot s = engine.snapshot();
        tvPlace.setText(s.place == null ? "МЕСТО · —"
                : "МЕСТО · " + s.place.name.toUpperCase(Locale.getDefault()));
        long now = System.currentTimeMillis();
        tvDuration.setText(Ui.duration(s.sessionStart == 0 ? 0 : now - s.sessionStart));
        tvDistance.setText(EtherEngine.distanceLabel(s.distanceMeters));
        tvPoints.setText(String.valueOf(s.trackPoints));
        tvWifi.setText(String.valueOf(s.wifiSeen));
        tvBle.setText(String.valueOf(s.bleSeen));
        tvAlerts.setText(String.valueOf(s.trackerAlerts));

        if (s.recording) {
            btnRecord.setText("ОСТАНОВИТЬ ЗАПИСЬ");
            btnRecord.setTextColor(ContextCompat.getColor(requireContext(), R.color.danger));
        } else {
            btnRecord.setText("НАЧАТЬ ЗАПИСЬ МАРШРУТА");
            btnRecord.setTextColor(ContextCompat.getColor(requireContext(), R.color.amber));
        }
        btnRename.setEnabled(s.place != null);

        StringBuilder ps = new StringBuilder();
        for (Place p : s.places) {
            ps.append(p.id).append(':').append(p.name).append(':')
                    .append(p.visits).append(':').append(p.lastSeen).append('|');
        }
        if (!ps.toString().equals(placesSignature)) {
            placesSignature = ps.toString();
            renderPlaces(s.places);
        }

        StringBuilder es = new StringBuilder();
        es.append(s.events.size());
        if (!s.events.isEmpty()) {
            Event first = s.events.get(0);
            es.append(':').append(first.ts).append(':').append(first.text.hashCode());
        }
        if (!es.toString().equals(eventsSignature)) {
            eventsSignature = es.toString();
            renderEvents(s.events);
        }
    }

    private void renderPlaces(List<Place> places) {
        Context ctx = requireContext();
        listPlaces.removeAllViews();
        tvPlacesEmpty.setVisibility(places.isEmpty() ? View.VISIBLE : View.GONE);
        int n = 0;
        for (Place p : places) {
            if (n++ >= 12) break;
            View row = getLayoutInflater().inflate(R.layout.item_place, listPlaces, false);
            TextView name = row.findViewById(R.id.tv_name);
            TextView meta = row.findViewById(R.id.tv_meta);
            name.setText(p.name);
            meta.setText(String.format(Locale.US, "FP %s · %d визитов · %s",
                    PlaceMatcher.shortFingerprint(p.fingerprint),
                    p.visits, Ui.dateTime(p.lastSeen)));
            listPlaces.addView(row);
        }
        if (places.size() > 12) {
            TextView more = new TextView(ctx);
            more.setText("+ ещё " + (places.size() - 12));
            more.setTextColor(ContextCompat.getColor(ctx, R.color.dim));
            more.setTextSize(9);
            more.setPadding(0, Ui.dp(ctx, 4), 0, 0);
            listPlaces.addView(more);
        }
    }

    private void renderEvents(List<Event> events) {
        Context ctx = requireContext();
        listEvents.removeAllViews();
        if (events.isEmpty()) {
            TextView empty = new TextView(ctx);
            empty.setText("пока тихо");
            empty.setTextColor(ContextCompat.getColor(ctx, R.color.dim));
            empty.setTextSize(9);
            listEvents.addView(empty);
            return;
        }
        int n = 0;
        for (Event e : events) {
            if (n++ >= 30) break;
            TextView row = new TextView(ctx);
            row.setText("[" + Ui.time(e.ts) + "] " + e.text);
            row.setTextColor(Ui.eventColor(ctx, e.kind));
            row.setTextSize(9);
            row.setTypeface(Typeface.MONOSPACE);
            row.setPadding(0, Ui.dp(ctx, 2), 0, Ui.dp(ctx, 2));
            listEvents.addView(row);
        }
    }

    private void renamePlace() {
        Snapshot s = engine.snapshot();
        if (s.place == null) {
            toast("Сначала радар должен узнать место — нужно два скана Wi-Fi");
            return;
        }
        View content = getLayoutInflater().inflate(R.layout.dialog_rename, null);
        TextInputEditText input = content.findViewById(R.id.input_name);
        input.setText(s.place.name);
        if (s.place.name != null) input.setSelection(s.place.name.length());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Назвать место")
                .setMessage("Эфир запомнит его по отпечатку сетей. GPS не нужен.")
                .setView(content)
                .setPositiveButton("СОХРАНИТЬ", (dialog, which) -> {
                    if (engine.renameCurrentPlace(input.getText().toString())) {
                        toast("Место переименовано");
                    } else {
                        toast("Пустое имя не подойдёт");
                    }
                })
                .setNegativeButton("ОТМЕНА", null)
                .show();
    }

    private void exportWigle() {
        Snapshot s = engine.snapshot();
        if (s.wifi.isEmpty()) {
            toast("Нет Wi-Fi-сетей для экспорта");
            return;
        }
        final List<WifiNetwork> networks = new ArrayList<>(s.wifi);
        final List<GeoPoint> track = engine.trackCopy();
        final Context app = requireContext().getApplicationContext();
        btnWigle.setEnabled(false);
        engine.io().execute(() -> {
            try {
                File f = ExportManager.saveWigle(app, networks, track);
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnWigle.setEnabled(true);
                    ShareUtils.shareFile(this, f, "text/csv", "WiGLE CSV");
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnWigle.setEnabled(true);
                    toast("Не удалось создать CSV");
                });
            }
        });
    }

    private void exportGpx() {
        final List<GeoPoint> track = engine.trackCopy();
        if (track.isEmpty()) {
            toast("Нет GPS-точек. Включи запись и пройдись.");
            return;
        }
        final Context app = requireContext().getApplicationContext();
        btnGpx.setEnabled(false);
        engine.io().execute(() -> {
            try {
                File f = ExportManager.saveGpx(app, track);
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnGpx.setEnabled(true);
                    ShareUtils.shareFile(this, f, "application/gpx+xml", "GPX трек");
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnGpx.setEnabled(true);
                    toast("Не удалось создать GPX");
                });
            }
        });
    }

    private void toast(String text) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }
}
