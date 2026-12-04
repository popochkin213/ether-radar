package com.ether.radar.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.ether.radar.MainActivity;
import com.ether.radar.R;
import com.ether.radar.core.BleDevice;
import com.ether.radar.core.CellTower;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.EtherSonar;
import com.ether.radar.core.Event;
import com.ether.radar.core.ExportManager;
import com.ether.radar.core.GeoPoint;
import com.ether.radar.core.NearbyBuilder;
import com.ether.radar.core.NearbyItem;
import com.ether.radar.core.Radios;
import com.ether.radar.core.ShareUtils;
import com.ether.radar.core.Snapshot;
import com.ether.radar.core.WifiNetwork;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RadarFragment extends Fragment {

    private EtherEngine engine;
    private RadarView radar;
    private TextView tvStatus;
    private TextView tvPlace;
    private TextView tvGps;
    private TextView tvRadios;
    private TextView tvWifiCount;
    private TextView tvBleCount;
    private TextView tvCellCount;
    private TextView tvFeed;
    private TextView tvAlert;
    private TextView tvAlertText;
    private TextView tvNearbySummary;
    private TextView tvPhoneChip;
    private TextView tvCompass;
    private TextView tvPulseRate;
    private PulseView pulseView;
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private float heading = -1;
    private MaterialCardView cardPermission;
    private MaterialCardView cardAlert;
    private MaterialButton btnFix;
    private MaterialButton btnSound;
    private MaterialButton btnRecord;
    private final EtherSonar sonar = new EtherSonar();

    private final EtherEngine.Listener listener = this::render;

    public RadarFragment() {
        super(R.layout.fragment_radar);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        engine = EtherEngine.get(requireContext());
        radar = view.findViewById(R.id.radar);
        tvStatus = view.findViewById(R.id.tv_status);
        tvPlace = view.findViewById(R.id.tv_place);
        tvGps = view.findViewById(R.id.tv_gps);
        tvRadios = view.findViewById(R.id.tv_radios);
        tvWifiCount = view.findViewById(R.id.tv_wifi_count);
        tvBleCount = view.findViewById(R.id.tv_ble_count);
        tvCellCount = view.findViewById(R.id.tv_cell_count);
        tvFeed = view.findViewById(R.id.tv_feed);
        tvAlert = view.findViewById(R.id.tv_alert);
        tvAlertText = view.findViewById(R.id.tv_alert_text);
        tvNearbySummary = view.findViewById(R.id.tv_nearby_summary);
        tvPhoneChip = view.findViewById(R.id.tv_phone_chip);
        tvCompass = view.findViewById(R.id.tv_compass);
        tvPulseRate = view.findViewById(R.id.tv_pulse_rate);
        pulseView = view.findViewById(R.id.pulse_view);
        cardPermission = view.findViewById(R.id.card_permission);
        cardAlert = view.findViewById(R.id.card_alert);
        btnFix = view.findViewById(R.id.btn_fix);
        btnSound = view.findViewById(R.id.btn_sound);
        btnRecord = view.findViewById(R.id.btn_record);

        view.findViewById(R.id.btn_permission).setOnClickListener(v ->
                ((MainActivity) requireActivity()).requestScanPermissions());
        btnFix.setOnClickListener(v -> fixRadios());
        view.findViewById(R.id.btn_snapshot).setOnClickListener(v -> makeSnapshot());
        btnSound.setOnClickListener(v -> toggleSound());
        btnRecord.setOnClickListener(v -> {
            engine.toggleRecording();
            render();
        });
        view.findViewById(R.id.btn_alert).setOnClickListener(v ->
                ((MainActivity) requireActivity()).selectTab(R.id.nav_ble));
        view.findViewById(R.id.card_nearby).setOnClickListener(v ->
                ((MainActivity) requireActivity()).openNearby());
        tvPhoneChip.setOnClickListener(v ->
                ((MainActivity) requireActivity()).openNearby());
        tvFeed.setOnClickListener(v ->
                ((MainActivity) requireActivity()).selectTab(R.id.nav_log));

        render();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (engine != null) {
            engine.addListener(listener);
            render();
        }
        startCompass();
    }

    @Override
    public void onStop() {
        if (sensorManager != null) sensorManager.unregisterListener(compassListener);
        if (sonar.isRunning()) sonar.stop();
        if (engine != null) engine.removeListener(listener);
        super.onStop();
    }

    private void startCompass() {
        sensorManager = (SensorManager) requireContext().getSystemService(Context.SENSOR_SERVICE);
        rotationSensor = sensorManager == null ? null
                : sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rotationSensor == null) {
            tvCompass.setText("КОМПАС · ДАТЧИК НЕДОСТУПЕН");
            radar.setHeading(-1);
            return;
        }
        sensorManager.registerListener(compassListener, rotationSensor, SensorManager.SENSOR_DELAY_UI);
    }

    private final SensorEventListener compassListener = new SensorEventListener() {
        private final float[] rotation = new float[9];
        private final float[] orientation = new float[3];

        @Override
        public void onSensorChanged(SensorEvent event) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values);
            SensorManager.getOrientation(rotation, orientation);
            float deg = (float) Math.toDegrees(orientation[0]);
            if (deg < 0) deg += 360;
            heading = deg;
            radar.setHeading(deg);
            tvCompass.setText(String.format(Locale.US, "КОМПАС · %03d° %s",
                    Math.round(deg), cardinal(deg)));
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private static String cardinal(float deg) {
        String[] dirs = {"С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ"};
        return dirs[Math.round(deg / 45f) % 8];
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getActivity() != null) {
            getActivity().getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        if (engine != null) engine.retryRadios();
        render();
    }

    @Override
    public void onPause() {
        if (getActivity() != null) {
            getActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        super.onPause();
    }

    private void render() {
        if (!isAdded() || getView() == null || engine == null) return;
        Context ctx = requireContext();
        Snapshot s = engine.snapshot();
        boolean core = MainActivity.hasCorePermissions(ctx);
        boolean all = MainActivity.hasAllPermissions(ctx);

        cardPermission.setVisibility(all ? View.GONE : View.VISIBLE);
        if (!core) {
            setStatus("НЕТ ДОСТУПА", R.color.amber);
        } else if (s.scanning) {
            setStatus("LIVE", R.color.neon);
        } else {
            setStatus("ПАУЗА", R.color.amber);
        }

        tvPlace.setText(s.place == null
                ? "МЕСТО · ПОИСК ОТПЕЧАТКА…"
                : "МЕСТО · " + s.place.name.toUpperCase(Locale.getDefault()));
        tvGps.setText(gpsText(s.location, core));

        tvWifiCount.setText(String.valueOf(s.wifi.size()));
        tvBleCount.setText(String.valueOf(s.ble.size()));
        tvCellCount.setText(String.valueOf(s.cells.size()));

        tvRadios.setText(Radios.summary(ctx));
        boolean radioOff = !Radios.locationEnabled(ctx) || !Radios.wifiEnabled(ctx)
                || (Radios.bluetoothSupported(ctx) && !Radios.bluetoothEnabled(ctx));
        btnFix.setVisibility(core && radioOff ? View.VISIBLE : View.GONE);

        List<NearbyItem> nearby = NearbyBuilder.build(s);
        tvNearbySummary.setText(NearbyBuilder.summary(nearby));
        int phones = NearbyBuilder.count(nearby, NearbyItem.PHONE);
        tvPhoneChip.setText("ТЕЛ " + phones);
        tvPhoneChip.setTextColor(ContextCompat.getColor(requireContext(),
                phones > 0 ? R.color.neon : R.color.dim));
        tvPulseRate.setText(s.pulseRate + "/с");
        pulseView.setRate(s.pulseRate);
        updateAlert(s);
        updateFeed(s);
        updateRecordButton(s);
        updateSoundButton();
        radar.setBlips(buildBlips(s));
    }

    private void setStatus(String text, int color) {
        tvStatus.setText(text);
        tvStatus.setTextColor(ContextCompat.getColor(requireContext(), color));
    }

    private String gpsText(GeoPoint p, boolean permission) {
        if (!permission) return "GPS · НЕТ ДОСТУПА";
        if (p == null) return "GPS · ЖДУ СИГНАЛ";
        return String.format(Locale.US, "GPS · %.5f, %.5f · ±%.0f м",
                p.lat, p.lon, p.accuracy);
    }

    private void updateAlert(Snapshot s) {
        List<BleDevice> followed = new ArrayList<>();
        for (BleDevice d : s.ble) if (d.followed) followed.add(d);
        boolean has = !followed.isEmpty();
        tvAlert.setVisibility(has ? View.VISIBLE : View.GONE);
        cardAlert.setVisibility(has ? View.VISIBLE : View.GONE);
        if (!has) return;
        tvAlert.setText("⚠ " + followed.size());
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (BleDevice d : followed) {
            if (n++ > 0) sb.append('\n');
            sb.append(d.displayName()).append(" · ").append(d.address);
            if (d.followReason != null) sb.append(" · ").append(d.followReason);
            if (n >= 3) break;
        }
        tvAlertText.setText(sb.toString());
    }

    private void updateFeed(Snapshot s) {
        if (s.events.isEmpty()) {
            tvFeed.setText("ожидание сигналов…");
            return;
        }
        int dim = ContextCompat.getColor(requireContext(), R.color.dim);
        SpannableStringBuilder b = new SpannableStringBuilder();
        int n = 0;
        for (Event e : s.events) {
            if (n > 0) b.append('\n');
            String prefix = "[" + Ui.time(e.ts) + "] ";
            int start = b.length();
            b.append(prefix);
            b.setSpan(new ForegroundColorSpan(dim), start, b.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            int textStart = b.length();
            b.append(e.text);
            b.setSpan(new ForegroundColorSpan(Ui.eventColor(requireContext(), e.kind)),
                    textStart, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (++n >= 4) break;
        }
        tvFeed.setText(b);
    }

    private void updateRecordButton(Snapshot s) {
        if (s.recording) {
            btnRecord.setText("СТОП ЗАПИСИ");
            btnRecord.setTextColor(ContextCompat.getColor(requireContext(), R.color.danger));
        } else {
            btnRecord.setText("ЗАПИСЬ");
            btnRecord.setTextColor(ContextCompat.getColor(requireContext(), R.color.amber));
        }
    }

    private void updateSoundButton() {
        boolean on = sonar.isRunning();
        btnSound.setText(on ? "ЗВУК: ВКЛ" : "ЗВУК: ВЫКЛ");
        btnSound.setTextColor(ContextCompat.getColor(requireContext(),
                on ? R.color.neon : R.color.cyan));
    }

    private List<RadarView.Blip> buildBlips(Snapshot s) {
        List<RadarView.Blip> out = new ArrayList<>();
        int wifi = 0;
        for (WifiNetwork n : s.wifi) {
            if (wifi++ >= 28) break;
            boolean phone = NearbyBuilder.isHotspotLike(n);
            String type = NearbyBuilder.typeFromSsid(n.displaySsid());
            String label = n.displaySsid();
            if (type != null && !NearbyItem.PHONE.equals(type)
                    && !NearbyItem.TABLET.equals(type)) {
                label = NearbyBuilder.shortType(type) + " · " + n.displaySsid();
            }
            out.add(new RadarView.Blip(n.bssid, label, n.signal(), 0, false, phone));
        }
        for (BleDevice d : s.ble) {
            if (out.size() >= 55) break;
            boolean phone = NearbyBuilder.isPhoneLikely(d);
            String type = NearbyBuilder.typeFromName(d.displayName());
            String label;
            if (d.followed) label = "ХВОСТ";
            else if (d.isBeacon()) label = "МАЯК";
            else if (phone) label = "БЕЗ ИМЕНИ".equals(d.displayName())
                    ? "ТЕЛЕФОН?" : d.displayName();
            else if (type != null) {
                label = NearbyBuilder.shortType(type) + " · " + d.displayName();
            } else label = d.displayName();
            out.add(new RadarView.Blip(d.address, label, d.signal(), 1,
                    d.followed || d.looksLikeTracker(), phone));
        }
        int cell = 0;
        for (CellTower c : s.cells) {
            if (cell++ >= 6) break;
            out.add(new RadarView.Blip(c.id, c.type, c.dbm, 2, false));
        }
        return out;
    }

    private void toggleSound() {
        if (sonar.isRunning()) {
            sonar.stop();
        } else {
            sonar.start(new EtherSonar.Feed() {
                @Override
                public int count() {
                    return engine.signalCount();
                }

                @Override
                public int strongest() {
                    return engine.strongestRssi();
                }
            });
        }
        updateSoundButton();
    }

    private void makeSnapshot() {
        Snapshot s = engine.snapshot();
        if (s.wifi.isEmpty() && s.ble.isEmpty() && s.cells.isEmpty()) {
            toast("Пока нечего снимать — ждём эфир");
            return;
        }
        Bitmap bitmap = radar.snapshot(s.place == null ? null : s.place.name,
                s.wifi.size(), s.ble.size(), s.cells.size());
        Context app = requireContext().getApplicationContext();
        engine.io().execute(() -> {
            try {
                File file = ExportManager.saveSnapshot(app, bitmap);
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() ->
                        ShareUtils.shareFile(this, file, "image/png", "Снимок эфира"));
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> toast("Не удалось сохранить снимок"));
            }
        });
    }

    private void fixRadios() {
        Context ctx = requireContext();
        if (!Radios.locationEnabled(ctx)) {
            Radios.openLocationSettings(requireActivity());
        } else if (!Radios.wifiEnabled(ctx)) {
            Radios.openWifiSettings(requireActivity());
        } else if (Radios.bluetoothSupported(ctx) && !Radios.bluetoothEnabled(ctx)) {
            if (!MainActivity.hasAllPermissions(ctx)) {
                ((MainActivity) requireActivity()).requestScanPermissions();
            } else {
                Radios.requestBluetooth(requireActivity());
            }
        } else {
            toast("Все радио уже включены");
        }
    }

    private void toast(String text) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }
}
