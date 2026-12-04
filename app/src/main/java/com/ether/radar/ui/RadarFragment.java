package com.ether.radar.ui;

import android.content.Context;
import android.content.Intent;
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
import com.ether.radar.core.CameraStatus;
import com.ether.radar.core.CellTower;
import com.ether.radar.core.CompassMath;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.EtherService;
import com.ether.radar.core.EtherSonar;
import com.ether.radar.core.Event;
import com.ether.radar.core.ExportManager;
import com.ether.radar.core.GeoPoint;
import com.ether.radar.core.NearbyBuilder;
import com.ether.radar.core.NearbyItem;
import com.ether.radar.core.Radios;
import com.ether.radar.core.SecurityAudit;
import com.ether.radar.core.ShareUtils;
import com.ether.radar.core.SignalInfo;
import com.ether.radar.core.Snapshot;
import com.ether.radar.core.Suspicion;
import com.ether.radar.core.WifiNetwork;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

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
    private float cameraHeading = -1;
    private ChipGroup filterGroup;
    private int filter;
    private MaterialCardView cardPermission;
    private MaterialCardView cardAlert;
    private MaterialButton btnFix;
    private MaterialButton btnSound;
    private MaterialButton btnRecord;
    private MaterialButton btnBackground;
    private MaterialButton btnProfile;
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
        filterGroup = view.findViewById(R.id.radar_filter);
        cardPermission = view.findViewById(R.id.card_permission);
        cardAlert = view.findViewById(R.id.card_alert);
        btnFix = view.findViewById(R.id.btn_fix);
        btnSound = view.findViewById(R.id.btn_sound);
        btnRecord = view.findViewById(R.id.btn_record);
        btnBackground = view.findViewById(R.id.btn_background);
        btnProfile = view.findViewById(R.id.btn_profile);
        view.findViewById(R.id.btn_sweep).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SweepActivity.class)));
        view.findViewById(R.id.btn_ghost).setOnClickListener(v -> openGhost(null));
        view.findViewById(R.id.btn_ghost_top).setOnClickListener(v -> openGhost(null));
        view.findViewById(R.id.btn_cameras).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CameraFinderActivity.class)));

        view.findViewById(R.id.btn_permission).setOnClickListener(v ->
                ((MainActivity) requireActivity()).requestScanPermissions());
        btnFix.setOnClickListener(v -> fixRadios());
        view.findViewById(R.id.btn_snapshot).setOnClickListener(v -> makeSnapshot());
        btnSound.setOnClickListener(v -> toggleSound());
        btnRecord.setOnClickListener(v -> {
            engine.toggleRecording();
            render();
        });
        btnProfile.setOnClickListener(v -> {
            int next = (engine.profile() + 1) % 4;
            engine.setProfile(next);
            toast("Режим скана: " + EtherEngine.profileLabel(next));
            render();
        });
        btnBackground.setOnClickListener(v -> {
            Context ctx = requireContext();
            if (EtherService.isRunning()) {
                EtherService.stop(ctx);
                toast("Фоновый скан выключен");
            } else {
                if (!MainActivity.hasAllPermissions(ctx)) {
                    ((MainActivity) requireActivity()).requestScanPermissions();
                    return;
                }
                EtherService.start(ctx);
                toast("Фоновый скан включён · уведомление в шторке");
            }
            render();
        });
        view.findViewById(R.id.btn_alert).setOnClickListener(v ->
                ((MainActivity) requireActivity()).selectTab(R.id.nav_ble));
        view.findViewById(R.id.card_nearby).setOnClickListener(v ->
                ((MainActivity) requireActivity()).openNearby());
        tvPhoneChip.setOnClickListener(v ->
                ((MainActivity) requireActivity()).openNearby());
        filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            filter = 0;
            int id = checkedIds.get(0);
            if (id == R.id.chip_phones) filter = 1;
            else if (id == R.id.chip_wifi) filter = 2;
            else if (id == R.id.chip_ble) filter = 3;
            else if (id == R.id.chip_threats) filter = 4;
            render();
        });
        radar.setOnBlipTapListener(this::showBlipDetails);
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
            radar.setCameraHeading(-1);
            return;
        }
        sensorManager.registerListener(compassListener, rotationSensor, SensorManager.SENSOR_DELAY_UI);
    }

    private final SensorEventListener compassListener = new SensorEventListener() {
        private final float[] rotation = new float[9];

        @Override
        public void onSensorChanged(SensorEvent event) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values);
            float screen = CompassMath.screenAzimuth(rotation);
            float camera = CompassMath.cameraAzimuth(rotation);
            heading = CompassMath.smoothAngle(heading, screen, 0.28f);
            cameraHeading = CompassMath.smoothAngle(cameraHeading, camera, 0.22f);
            radar.setHeading(heading);
            radar.setCameraHeading(cameraHeading);
            tvCompass.setText("ЭКРАН " + CompassMath.format(heading)
                    + " · КАМЕРА " + CompassMath.format(cameraHeading)
                    + "\nТОЧНОСТЬ " + CompassMath.accuracy(event.accuracy));
            // orientation массива больше не нужен, оставлен для совместимости
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };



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
        tvGps.setText(gpsText(s, core));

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
        updateBackgroundButton();
        btnProfile.setText("РЕЖИМ СКАНА: " + EtherEngine.profileLabel(engine.profile()));
        radar.setBlips(buildBlips(s));
    }

    private void setStatus(String text, int color) {
        tvStatus.setText(text);
        tvStatus.setTextColor(ContextCompat.getColor(requireContext(), color));
    }

    private String gpsText(Snapshot s, boolean permission) {
        if (!permission) return "GPS · НЕТ ДОСТУПА";
        GeoPoint p = s.location;
        if (p == null) return "GPS · ЖДУ СИГНАЛ";
        return String.format(Locale.US, "GPS %.5f, %.5f ±%.0f м",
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

    private void updateBackgroundButton() {
        boolean running = EtherService.isRunning();
        btnBackground.setText(running ? "ФОН: ВКЛ · СКАН ИДЁТ" : "ФОН: ВЫКЛ");
        btnBackground.setTextColor(ContextCompat.getColor(requireContext(),
                running ? R.color.neon : R.color.cyan));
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
            if (filter == 3) continue;
            boolean phone = NearbyBuilder.isHotspotLike(n);
            if (filter == 1 && !phone) continue;
            if (filter == 4 && !n.evilTwin) continue;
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
            if (filter == 2) continue;
            boolean phone = NearbyBuilder.isPhoneLikely(d);
            boolean threat = d.followed || d.looksLikeTracker();
            if (filter == 1 && !phone) continue;
            if (filter == 4 && !threat) continue;
            String type = NearbyBuilder.typeFromName(d.displayName());
            String label;
            if (d.followed) label = "ХВОСТ";
            else if (d.isBeacon()) label = "МАЯК";
            else if (phone) label = "БЕЗ ИМЕНИ".equals(d.displayName())
                    ? "ТЕЛЕФОН?" : d.displayName();
            else if (type != null) {
                label = NearbyBuilder.shortType(type) + " · " + d.displayName();
            } else label = d.displayName();
            out.add(new RadarView.Blip(d.address, label, d.signal(), 1, threat, phone));
        }
        int cell = 0;
        if (filter == 0) {
            for (CellTower c : s.cells) {
                if (cell++ >= 6) break;
                out.add(new RadarView.Blip(c.id, c.type, c.dbm, 2, false));
            }
        }
        return out;
    }

    private void showBlipDetails(RadarView.Blip b) {
        Snapshot s = engine.snapshot();
        if (b.kind == 1) {
            BleDevice found = null;
            for (BleDevice d : s.ble) if (d.address.equalsIgnoreCase(b.id)) found = d;
            if (found == null) {
                toast("Устройство уже пропало из эфира");
                return;
            }
            final BleDevice target = found;
            StringBuilder text = new StringBuilder();
            text.append("ТИП      ")
                    .append(NearbyBuilder.shortType(NearbyBuilder.typeFromName(target.displayName())))
                    .append('\n');
            text.append("АДРЕС    ").append(target.address).append('\n');
            text.append("ВЕНДОР   ").append(target.vendor).append('\n');
            text.append("СИГНАЛ   ").append(target.rssi).append(" dBm · сглаж. ")
                    .append(target.rssiSmooth).append('\n');
            text.append("МАКС.    ").append(target.maxRssi).append(" dBm · видел ")
                    .append(target.sightings).append(" раз\n");
            text.append("СЕРВИСЫ  ").append(target.serviceList).append('\n');
            text.append("MANUF.   ").append(target.manufacturerList).append('\n');
            if (target.trackerKind != null) {
                text.append("МЕТКА    ").append(target.trackerKind).append('\n');
            }
            if (target.isBeacon()) {
                text.append("МАЯК     «").append(target.beaconMessage).append("»\n");
            }
            String kind;
            if (target.isBeacon()) kind = NearbyItem.BEACON;
            else if (target.trackerKind != null) kind = NearbyItem.TRACKER;
            else kind = NearbyBuilder.typeFromName(target.displayName());
            if (kind == null) {
                NearbyItem nearby = NearbyBuilder.fromBle(target);
                kind = nearby == null ? NearbyItem.UNKNOWN : nearby.type;
            }
            SignalInfo.Info info = SignalInfo.of(kind);
            text.append("\nЧТО ЭТО · ").append(info.title).append('\n').append(info.full());
            text.append("\n\nТап по сигналу — детали. «ОХОТА» — искать по шагам.");
            final String huntKind = kind;
            final Suspicion suspicion = Suspicion.of(target);
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(target.displayName())
                    .setMessage(text.toString())
                    .setNeutralButton("ОХОТА", (dialog, which) -> {
                        Intent intent = new Intent(requireContext(), HuntActivity.class);
                        intent.putExtra(HuntActivity.EXTRA_ADDRESS, target.address);
                        intent.putExtra(HuntActivity.EXTRA_NAME,
                                target.isBeacon() ? "МАЯК" : target.displayName());
                        intent.putExtra(HuntActivity.EXTRA_TX, target.txPower);
                        intent.putExtra(HuntActivity.EXTRA_TYPE, huntKind);
                        intent.putExtra(HuntActivity.EXTRA_RISK, suspicion.score);
                        intent.putExtra(HuntActivity.EXTRA_REASON, suspicion.reason);
                        startActivity(intent);
                    })
                    .setNegativeButton("AR-ПРИЗРАК", (dialog, which) ->
                            openGhost("ble:" + target.address))
                    .setPositiveButton("ЗАКРЫТЬ", null)
                    .show();
            return;
        }

        if (b.kind == 0) {
            WifiNetwork found = null;
            for (WifiNetwork n : s.wifi) if (n.bssid.equalsIgnoreCase(b.id)) found = n;
            if (found == null) return;
            StringBuilder text = new StringBuilder();
            text.append("BSSID   ").append(found.bssid).append('\n');
            text.append("КАНАЛ   ").append(found.channel).append(" · ").append(found.band)
                    .append(" · ").append(found.frequency).append(" МГц\n");
            text.append("СИГНАЛ  ").append(found.rssi).append(" dBm · сглаж. ")
                    .append(found.rssiSmooth).append('\n');
            text.append("ЗАЩИТА  ").append(found.security)
                    .append(found.wps ? " + WPS" : "").append('\n');
            text.append("ВЕНДОР  ").append(found.vendor).append('\n');
            text.append("РИСК    ").append(found.riskLabel()).append('\n');
            text.append("ТИП     ")
                    .append(NearbyBuilder.shortType(
                            NearbyBuilder.typeFromSsid(found.displaySsid()))).append('\n');
            for (String issue : SecurityAudit.issues(found)) {
                text.append("• ").append(issue).append('\n');
            }
            if (CameraStatus.isCamera(found)) {
                final String cameraBssid = found.bssid;
                text.append("\nКАМЕРА   ").append(CameraStatus.kind(found)).append('\n');
                text.append("СТАТУС   ")
                        .append(CameraStatus.airLine(found, System.currentTimeMillis()))
                        .append('\n');
                text.append("ЗАПИСЬ   ").append(CameraStatus.recordingState()).append('\n');
                text.append("ОТКЛИК   проверяется только в своей сети\n\n");
                text.append(CameraStatus.meaning());
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(found.displaySsid())
                        .setMessage(text.toString())
                        .setNeutralButton("AR-ПРИЗРАК", (dialog, which) ->
                                openGhost("wifi:" + cameraBssid))
                        .setNegativeButton("ПОИСК КАМЕР", (dialog, which) ->
                                startActivity(new Intent(requireContext(),
                                        CameraFinderActivity.class)))
                        .setPositiveButton("ЗАКРЫТЬ", null)
                        .show();
                return;
            }
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(found.displaySsid())
                    .setMessage(text.toString())
                    .setPositiveButton("ЗАКРЫТЬ", null)
                    .show();
            return;
        }

        for (CellTower c : s.cells) {
            if (c.id.equalsIgnoreCase(b.id)) {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("СОТА · " + c.type)
                        .setMessage("ID: " + c.id + "\nОПЕРАТОР: " + c.operator
                                + (c.mccMnc.isEmpty() ? "" : " · MCC/MNC " + c.mccMnc)
                                + "\nСИГНАЛ: " + c.dbm + " dBm")
                        .setPositiveButton("ЗАКРЫТЬ", null)
                        .show();
                return;
            }
        }
    }

    private void openGhost(String id) {
        Intent intent = new Intent(requireContext(), GhostActivity.class);
        if (id != null) intent.putExtra(GhostActivity.EXTRA_ID, id);
        startActivity(intent);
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
