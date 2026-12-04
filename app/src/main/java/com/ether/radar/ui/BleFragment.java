package com.ether.radar.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.ether.radar.MainActivity;
import com.ether.radar.R;
import com.ether.radar.core.BleDevice;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.NearbyBuilder;
import com.ether.radar.core.NearbyItem;
import com.ether.radar.core.Radios;
import com.ether.radar.core.SignalInfo;
import com.ether.radar.core.Snapshot;
import com.ether.radar.core.Suspicion;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class BleFragment extends Fragment {

    private EtherEngine engine;
    private LinearLayout list;
    private TextView tvEmpty;
    private TextView tvTracker;
    private MaterialCardView cardTracker;
    private MaterialCardView cardBeacon;
    private TextView tvBeaconState;
    private TextView tvBeaconText;
    private MaterialButton btnBeacon;
    private MaterialButton btnBleAction;
    private String signature = "";
    private long lastRebuildAt;
    private int lastCount = -1;

    private final EtherEngine.Listener listener = this::render;

    public BleFragment() {
        super(R.layout.fragment_ble);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        engine = EtherEngine.get(requireContext());
        list = view.findViewById(R.id.list_ble);
        tvEmpty = view.findViewById(R.id.tv_empty);
        tvTracker = view.findViewById(R.id.tv_tracker);
        cardTracker = view.findViewById(R.id.card_tracker);
        cardBeacon = view.findViewById(R.id.card_beacon);
        tvBeaconState = view.findViewById(R.id.tv_beacon_state);
        tvBeaconText = view.findViewById(R.id.tv_beacon_text);
        btnBeacon = view.findViewById(R.id.btn_beacon);
        btnBleAction = view.findViewById(R.id.btn_ble_action);
        btnBleAction.setOnClickListener(v -> {
            Context ctx = requireContext();
            if (!MainActivity.hasAllPermissions(ctx)) {
                ((MainActivity) requireActivity()).requestScanPermissions();
            } else {
                Radios.requestBluetooth(requireActivity());
            }
        });
        btnBeacon.setOnClickListener(v -> {
            Context ctx = requireContext();
            if (engine.isBeaconActive()) {
                engine.stopBeacon();
                toast("Маяк выключен");
                return;
            }
            if (!MainActivity.hasAllPermissions(ctx)) {
                ((MainActivity) requireActivity()).requestScanPermissions();
                return;
            }
            if (!Radios.bluetoothEnabled(ctx)) {
                Radios.requestBluetooth(requireActivity());
                return;
            }
            showBeaconDialog();
        });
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
    public void onResume() {
        super.onResume();
        if (engine != null) engine.retryRadios();
    }

    @Override
    public void onStop() {
        if (engine != null) engine.removeListener(listener);
        super.onStop();
    }

    private void render() {
        if (!isAdded() || getView() == null || engine == null) return;
        Snapshot s = engine.snapshot();

        List<BleDevice> followed = new ArrayList<>();
        for (BleDevice d : s.ble) if (d.followed) followed.add(d);
        cardTracker.setVisibility(followed.isEmpty() ? View.GONE : View.VISIBLE);
        if (!followed.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            int n = 0;
            for (BleDevice d : followed) {
                if (n++ > 0) sb.append('\n');
                sb.append(d.displayName()).append(" · ").append(d.address)
                        .append(" · ").append(d.followReason);
                if (n >= 4) break;
            }
            tvTracker.setText(sb.toString());
        }

        boolean btSupported = Radios.bluetoothSupported(requireContext());
        cardBeacon.setVisibility(btSupported ? View.VISIBLE : View.GONE);
        if (btSupported) updateBeaconCard(s);

        StringBuilder sig = new StringBuilder();
        for (BleDevice d : s.ble) {
            sig.append(d.address).append(':').append(d.rssi).append(':')
                    .append(d.followed ? 1 : 0).append(':')
                    .append(d.trackerKind).append('|');
        }
        long now = System.currentTimeMillis();
        boolean structural = s.ble.size() != lastCount;
        if (!sig.toString().equals(signature)
                && (structural || now - lastRebuildAt > 1400)) {
            signature = sig.toString();
            lastCount = s.ble.size();
            lastRebuildAt = now;
            rebuild(s.ble);
        }
        tvEmpty.setVisibility(s.ble.isEmpty() ? View.VISIBLE : View.GONE);
        updateEmptyState(s.ble.isEmpty());
    }

    private void updateEmptyState(boolean empty) {
        if (!isAdded() || getView() == null) return;
        if (!empty) {
            btnBleAction.setVisibility(View.GONE);
            return;
        }
        Context ctx = requireContext();
        boolean supported = Radios.bluetoothSupported(ctx);
        boolean allowed = MainActivity.hasAllPermissions(ctx);
        boolean enabled = Radios.bluetoothEnabled(ctx);
        if (!supported) {
            tvEmpty.setText("BLUETOOTH НЕ ПОДДЕРЖИВАЕТСЯ\nБУДЕТ ТОЛЬКО WI-FI И СОТЫ");
            btnBleAction.setVisibility(View.GONE);
        } else if (!allowed) {
            tvEmpty.setText("НЕТ ДОСТУПА К BLUETOOTH\nРАЗРЕШИ «УСТРОЙСТВА ПОБЛИЗОСТИ»");
            btnBleAction.setText("РАЗРЕШИТЬ");
            btnBleAction.setVisibility(View.VISIBLE);
        } else if (!enabled) {
            tvEmpty.setText("BLUETOOTH ВЫКЛЮЧЕН\nВКЛЮЧИ, ЧТОБЫ УВИДЕТЬ МЕТКИ");
            btnBleAction.setText("ВКЛЮЧИТЬ");
            btnBleAction.setVisibility(View.VISIBLE);
        } else {
            tvEmpty.setText("ПОКА НИКОГО НЕ ВИДНО\nBLE ОБНОВЛЯЕТСЯ ПОСТОЯННО");
            btnBleAction.setVisibility(View.GONE);
        }
    }

    private void updateBeaconCard(Snapshot s) {
        Context ctx = requireContext();
        boolean allowed = MainActivity.hasAllPermissions(ctx);
        if (!allowed) {
            tvBeaconState.setText("НЕТ ДОСТУПА");
            tvBeaconState.setTextColor(ContextCompat.getColor(ctx, R.color.amber));
            tvBeaconText.setText("Разреши «Устройства поблизости» — и телефон сможет говорить в эфир.");
            btnBeacon.setText("РАЗРЕШИТЬ ДОСТУП");
            return;
        }
        if (s.beaconActive) {
            tvBeaconState.setText("АКТИВЕН · " + Math.max(1, s.beaconMinutes) + " МИН");
            tvBeaconState.setTextColor(ContextCompat.getColor(ctx, R.color.neon));
            String msg = s.beaconMessage == null ? "…" : s.beaconMessage;
            tvBeaconText.setText("В эфире: «" + msg + "». Другие ЭФИРы рядом увидят сообщение.");
            btnBeacon.setText("ВЫКЛЮЧИТЬ МАЯК");
        } else {
            tvBeaconState.setText("ВЫКЛЮЧЕН");
            tvBeaconState.setTextColor(ContextCompat.getColor(ctx, R.color.cyan));
            tvBeaconText.setText("Оставь сообщение в эфире. Его увидят другие телефоны с ЭФИРом рядом. 5 минут, без интернета.");
            btnBeacon.setText("СОЗДАТЬ МАЯК");
        }
    }

    private void showBeaconDialog() {
        View content = getLayoutInflater().inflate(R.layout.dialog_beacon, null);
        TextInputEditText input = content.findViewById(R.id.input_beacon);
        TextInputEditText inputMinutes = content.findViewById(R.id.input_minutes);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Маяк в эфире")
                .setView(content)
                .setPositiveButton("ВКЛЮЧИТЬ", (dialog, which) -> {
                    String msg = input.getText() == null ? "" : input.getText().toString();
                    int minutes = 5;
                    try {
                        if (inputMinutes.getText() != null) {
                            minutes = Integer.parseInt(inputMinutes.getText().toString().trim());
                        }
                    } catch (Exception ignored) {
                    }
                    minutes = Math.max(1, Math.min(60, minutes));
                    if (!engine.startBeacon(msg, minutes)) {
                        toast("Не удалось включить маяк — смотри журнал");
                    } else {
                        toast("Маяк включён на " + minutes + " мин");
                    }
                })
                .setNegativeButton("ОТМЕНА", null)
                .show();
    }

    private void rebuild(List<BleDevice> devices) {
        Context ctx = requireContext();
        list.removeAllViews();
        for (BleDevice d : devices) {
            View row = getLayoutInflater().inflate(R.layout.item_ble, list, false);
            bind(row, d);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(ctx, 8);
            list.addView(row, lp);
        }
    }

    private void bind(View row, BleDevice d) {
        TextView name = row.findViewById(R.id.tv_name);
        TextView address = row.findViewById(R.id.tv_address);
        TextView meta = row.findViewById(R.id.tv_meta);
        TextView tags = row.findViewById(R.id.tv_tags);
        TextView rssi = row.findViewById(R.id.tv_rssi);
        View stripe = row.findViewById(R.id.stripe);

        name.setText(d.isBeacon() ? "МАЯК ЭФИРА" : d.displayName());
        address.setText(d.address);
        String metaText = d.isBeacon()
                ? "СООБЩЕНИЕ В ЭФИРЕ · " + d.beaconMessage
                : d.vendor + " · " + (d.connectable ? "connectable" : "passive")
                + (d.randomAddress ? " · private" : "");
        meta.setText(metaText);

        StringBuilder tagText = new StringBuilder();
        if (d.followed) {
            tagText.append("ХВОСТ");
            if (d.followReason != null) tagText.append(" · ").append(d.followReason);
        } else if (d.isBeacon()) {
            tagText.append("МАЯК · ").append(d.beaconMessage);
        } else if (d.trackerKind != null) {
            tagText.append(d.trackerKind).append(" · МЕТКА");
        } else {
            tagText.append("BLE");
        }
        tags.setText(tagText.toString());

        int color;
        if (d.followed) color = ContextCompat.getColor(requireContext(), R.color.magenta);
        else if (d.isBeacon()) color = ContextCompat.getColor(requireContext(), R.color.neon);
        else if (d.trackerKind != null) color = ContextCompat.getColor(requireContext(), R.color.amber);
        else color = ContextCompat.getColor(requireContext(), R.color.cyan);
        tags.setTextColor(color);
        stripe.setBackgroundColor(color);
        rssi.setText(String.valueOf(d.rssi));
        rssi.setTextColor(color);

        row.setOnClickListener(v -> details(d));
    }

    private void details(BleDevice d) {
        StringBuilder b = new StringBuilder();
        b.append("АДРЕС    ").append(d.address).append('\n');
        b.append("ВЕНДОР   ").append(d.vendor).append('\n');
        b.append("СИГНАЛ   ").append(d.rssi).append(" dBm\n");
        b.append("СГЛАЖ.   ").append(d.rssiSmooth).append(" dBm\n");
        b.append("КАЧЕСТВО ").append(d.quality()).append("% · шум ±")
                .append(d.rssiDeviation).append(" dB\n");
        b.append("МАКС.    ").append(d.maxRssi).append(" dBm\n");
        b.append("ВИДЕН    ").append(d.sightings).append(" раз · с ")
                .append(Ui.dateTime(d.firstSeen)).append('\n');
        b.append("TX POWER ").append(d.txPower == -127 ? "—" : d.txPower + " dBm").append('\n');
        b.append("РЕЖИМ    ").append(d.connectable ? "connectable" : "broadcast only").append('\n');
        b.append("АДРЕС    ").append(d.randomAddress ? "приватный / рандомизируется" : "публичный").append('\n');
        b.append("СЕРВИСЫ  ").append(d.serviceList).append('\n');
        b.append("MANUF.   ").append(d.manufacturerList).append('\n');
        if (d.appleHint != null) {
            b.append("APPLE    ").append(d.appleHint).append('\n');
        }
        b.append("МЕТКА    ").append(d.trackerKind == null ? "не распознана" : d.trackerKind).append('\n');
        if (d.isBeacon()) {
            b.append("МАЯК     «").append(d.beaconMessage).append("»\n");
            b.append("Это не метка слежки, а сообщение от другого телефона с ЭФИРом.\n");
        }
        if (d.followed) {
            b.append("\nВОЗМОЖНЫЙ ХВОСТ\n").append(d.followReason).append('\n');
            b.append("Если это не твоя метка — проверь сумку, куртку, машину. ")
                    .append("Чужую метку лучше не трогать, а уйти в людное место.\n");
        } else if (d.trackerKind != null) {
            b.append("\nЭто похоже на метку, но она не «ходит» за тобой по базе. ")
                    .append("Может быть своя или соседская.\n");
        }
        String kind;
        if (d.isBeacon()) kind = NearbyItem.BEACON;
        else if (d.trackerKind != null) kind = NearbyItem.TRACKER;
        else kind = NearbyBuilder.typeFromName(d.displayName());
        if (kind == null) {
            NearbyItem nearby = NearbyBuilder.fromBle(d);
            kind = nearby == null ? NearbyItem.UNKNOWN : nearby.type;
        }
        SignalInfo.Info info = SignalInfo.of(kind);
        b.append("\nЧТО ЭТО · ").append(info.title).append('\n').append(info.full());
        b.append("\n\nПодключения нет — только пассивный приём рекламы.");

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(d.displayName())
                .setMessage(b.toString())
                .setNeutralButton("ОХОТА", (dialog, which) -> {
                    Intent intent = new Intent(requireContext(), HuntActivity.class);
                    intent.putExtra(HuntActivity.EXTRA_ADDRESS, d.address);
                    intent.putExtra(HuntActivity.EXTRA_NAME,
                            d.isBeacon() ? "МАЯК" : d.displayName());
                    intent.putExtra(HuntActivity.EXTRA_TX, d.txPower);
                    String huntKind;
                    if (d.isBeacon()) huntKind = NearbyItem.BEACON;
                    else if (d.trackerKind != null) huntKind = NearbyItem.TRACKER;
                    else huntKind = NearbyBuilder.typeFromName(d.displayName());
                    if (huntKind == null) {
                        NearbyItem nearby = NearbyBuilder.fromBle(d);
                        huntKind = nearby == null ? NearbyItem.UNKNOWN : nearby.type;
                    }
                    Suspicion suspicion = Suspicion.of(d);
                    intent.putExtra(HuntActivity.EXTRA_TYPE, huntKind);
                    intent.putExtra(HuntActivity.EXTRA_RISK, suspicion.score);
                    intent.putExtra(HuntActivity.EXTRA_REASON, suspicion.reason);
                    startActivity(intent);
                })
                .setNegativeButton("ЗАКРЫТЬ", null);
        if (d.isBeacon()) {
            builder.setPositiveButton("ОТВЕТИТЬ", (dialog, which) -> showReplyDialog());
        } else if (d.followed) {
            builder.setPositiveButton("ЭТО МОЁ", (dialog, which) -> {
                engine.ignoreDevice(d.address);
                toast("Больше не считаю это хвостом");
            });
        }
        builder.show();
    }

    private void showReplyDialog() {
        View content = getLayoutInflater().inflate(R.layout.dialog_reply, null);
        TextInputEditText input = content.findViewById(R.id.input_reply);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Ответ на маяк")
                .setView(content)
                .setPositiveButton("ОТПРАВИТЬ", (dialog, which) -> {
                    String text = input.getText() == null ? "" : input.getText().toString();
                    if (!engine.sendBeaconReply(text)) {
                        toast("Ответ не отправился");
                    } else {
                        toast("Ответ ушёл в эфир на 1 минуту");
                    }
                })
                .setNegativeButton("ОТМЕНА", null)
                .show();
    }

    private void toast(String text) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }
}
