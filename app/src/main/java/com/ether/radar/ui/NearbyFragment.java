package com.ether.radar.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.ether.radar.R;
import com.ether.radar.core.BleDevice;
import com.ether.radar.core.CameraStatus;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.NearbyBuilder;
import com.ether.radar.core.NearbyItem;
import com.ether.radar.core.SecurityAudit;
import com.ether.radar.core.SignalInfo;
import com.ether.radar.core.Suspicion;
import com.ether.radar.core.Snapshot;
import com.ether.radar.core.WifiNetwork;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class NearbyFragment extends Fragment {

    private EtherEngine engine;
    private TextView tvPhoneCount;
    private TextView tvPhoneLabel;
    private TextView tvSummary;
    private TextView tvEmpty;
    private LinearLayout list;
    private MaterialButton btnFilter;
    private boolean phonesOnly;
    private String query = "";
    private String signature = "";
    private long lastRebuild;

    private final EtherEngine.Listener listener = this::render;

    public NearbyFragment() {
        super(R.layout.fragment_nearby);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        engine = EtherEngine.get(requireContext());
        tvPhoneCount = view.findViewById(R.id.tv_nearby_phone_count);
        tvPhoneLabel = view.findViewById(R.id.tv_nearby_phone_label);
        tvSummary = view.findViewById(R.id.tv_nearby_summary);
        tvEmpty = view.findViewById(R.id.tv_nearby_empty);
        list = view.findViewById(R.id.list_nearby);
        btnFilter = view.findViewById(R.id.btn_nearby_filter);
        TextInputEditText search = view.findViewById(R.id.input_nearby_search);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString();
                signature = "";
                render();
            }
        });

        view.findViewById(R.id.btn_nearby_back).setOnClickListener(v ->
                getParentFragmentManager().popBackStack());
        btnFilter.setOnClickListener(v -> {
            phonesOnly = !phonesOnly;
            updateFilter();
            signature = "";
            render();
        });
        updateFilter();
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
        List<NearbyItem> all = NearbyBuilder.build(s);
        int phones = NearbyBuilder.count(all, NearbyItem.PHONE);
        tvPhoneCount.setText(String.valueOf(phones));
        tvPhoneLabel.setText(NearbyBuilder.phoneWord(phones));
        tvSummary.setText(NearbyBuilder.summary(all));

        List<NearbyItem> shown = new ArrayList<>();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (NearbyItem i : all) {
            if (phonesOnly && !NearbyItem.PHONE.equals(i.type)) continue;
            if (!q.isEmpty()) {
                String haystack = (i.name + " " + i.vendor + " " + i.typeLabel() + " "
                        + i.source + " " + i.detail).toLowerCase(Locale.ROOT);
                if (!haystack.contains(q)) continue;
            }
            shown.add(i);
        }
        StringBuilder sig = new StringBuilder(phonesOnly ? "1|" : "0|");
        for (NearbyItem i : shown) {
            sig.append(i.id).append(':').append(i.rssi).append(':')
                    .append(i.type).append('|');
        }
        long now = System.currentTimeMillis();
        if (!sig.toString().equals(signature) && now - lastRebuild > 1000) {
            signature = sig.toString();
            lastRebuild = now;
            rebuild(shown);
        }
        tvEmpty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        if (shown.isEmpty()) {
            tvEmpty.setText(phonesOnly
                    ? "ТЕЛЕФОНОВ ПОКА НЕ ВИДНО\nВКЛЮЧИ BLUETOOTH И ХОТСПОТ НА ДРУГОМ ТЕЛЕФОНЕ"
                    : "НИКОГО НЕ РАСПОЗНАЛ\nBLE-ИМЕНА И SSID ХОТСПОТОВ ПОЯВЯТСЯ ЗДЕСЬ");
        }
    }

    private void rebuild(List<NearbyItem> items) {
        list.removeAllViews();
        for (NearbyItem item : items) {
            View row = getLayoutInflater().inflate(R.layout.item_nearby, list, false);
            bind(row, item);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(requireContext(), 8);
            list.addView(row, lp);
        }
    }

    private void bind(View row, NearbyItem item) {
        TextView type = row.findViewById(R.id.tv_nearby_type);
        TextView name = row.findViewById(R.id.tv_nearby_name);
        TextView meta = row.findViewById(R.id.tv_nearby_meta);
        TextView rssi = row.findViewById(R.id.tv_nearby_rssi);

        int color = colorFor(item.type);
        type.setText(item.typeLabel() + " · " + item.source);
        type.setTextColor(color);
        name.setText(item.name);
        StringBuilder m = new StringBuilder(item.meta());
        if (item.detail != null && !item.detail.isEmpty()) {
            m.append(" · ").append(item.detail);
        }
        meta.setText(m.toString());
        rssi.setText(String.valueOf(item.rssi));
        rssi.setTextColor(color);
        row.setOnClickListener(v -> details(item));
    }

    private int colorFor(String type) {
        switch (type) {
            case NearbyItem.PHONE:
                return ContextCompat.getColor(requireContext(), R.color.neon);
            case NearbyItem.TABLET:
            case NearbyItem.TV:
            case NearbyItem.AUDIO:
                return ContextCompat.getColor(requireContext(), R.color.cyan);
            case NearbyItem.WEARABLE:
            case NearbyItem.CAMERA:
            case NearbyItem.CAR:
                return ContextCompat.getColor(requireContext(), R.color.amber);
            case NearbyItem.TRACKER:
                return ContextCompat.getColor(requireContext(), R.color.magenta);
            case NearbyItem.BEACON:
                return ContextCompat.getColor(requireContext(), R.color.neon);
            default:
                return ContextCompat.getColor(requireContext(), R.color.dim);
        }
    }

    private void details(NearbyItem item) {
        if (item.isBle()) {
            BleDevice d = null;
            for (BleDevice x : engine.snapshot().ble) {
                if (x.address.equalsIgnoreCase(item.address)) d = x;
            }
            StringBuilder b = new StringBuilder();
            b.append("ТИП      ").append(item.typeLabel()).append('\n');
            b.append("АДРЕС    ").append(item.address).append('\n');
            b.append("ВЕНДОР   ").append(item.vendor).append('\n');
            b.append("СИГНАЛ   ").append(item.rssi).append(" dBm\n");
            b.append("ДАЛЬНОСТЬ ").append(item.distanceLabel()).append(" (грубо)\n");
            if (d != null) {
                b.append("МЕТКА    ").append(d.trackerKind == null ? "—" : d.trackerKind).append('\n');
                if (d.followed && d.followReason != null) {
                    b.append("ХВОСТ    ").append(d.followReason).append('\n');
                }
            }
            if (item.detail != null) b.append("ДЕТАЛИ   ").append(item.detail).append('\n');
            SignalInfo.Info si = SignalInfo.of(item.type);
            b.append("\nЧТО ЭТО · ").append(si.title).append('\n').append(si.full());
            b.append("\n\nИмя взято из BLE-рекламы. Не номера и не IMEI.");

            final Suspicion suspicion = d != null ? Suspicion.of(d)
                    : Suspicion.rough(item.type, NearbyItem.TRACKER.equals(item.type),
                    false, item.detail);
            MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(item.name)
                    .setMessage(b.toString())
                    .setNeutralButton("ОХОТА", (dialog, which) -> {
                        Intent intent = new Intent(requireContext(), HuntActivity.class);
                        intent.putExtra(HuntActivity.EXTRA_ADDRESS, item.address);
                        intent.putExtra(HuntActivity.EXTRA_NAME, item.name);
                        intent.putExtra(HuntActivity.EXTRA_TX, item.txPower);
                        intent.putExtra(HuntActivity.EXTRA_TYPE, item.type);
                        intent.putExtra(HuntActivity.EXTRA_RISK, suspicion.score);
                        intent.putExtra(HuntActivity.EXTRA_REASON, suspicion.reason);
                        startActivity(intent);
                    })
                    .setNegativeButton("AR-ПРИЗРАК", (dialog, which) ->
                            openGhost("ble:" + item.address));
            if (d != null && d.isBeacon()) {
                builder.setPositiveButton("ОТВЕТИТЬ", (dialog, which) -> showReplyDialog());
            } else if (d != null && d.followed) {
                builder.setPositiveButton("ЭТО МОЁ", (dialog, which) -> {
                    engine.ignoreDevice(item.address);
                    toast("Больше не считаю это хвостом");
                });
            } else {
                builder.setPositiveButton("ЗАКРЫТЬ", null);
            }
            builder.show();
            return;
        }

        WifiNetwork n = null;
        for (WifiNetwork x : engine.snapshot().wifi) {
            if (x.bssid.equalsIgnoreCase(item.address)) n = x;
        }
        StringBuilder b = new StringBuilder();
        b.append("SSID     ").append(item.name).append('\n');
        b.append("BSSID    ").append(item.address).append('\n');
        b.append("ВЕНДОР   ").append(item.vendor).append('\n');
        b.append("СИГНАЛ   ").append(item.rssi).append(" dBm\n");
        b.append("ТИП      ").append(item.typeLabel()).append('\n');
        if (n != null) {
            b.append("КАНАЛ    ").append(n.channel).append(" · ").append(n.band).append('\n');
            b.append("ЗАЩИТА   ").append(n.security).append('\n');
            for (String issue : SecurityAudit.issues(n)) {
                b.append("• ").append(issue).append('\n');
            }
        }
        SignalInfo.Info si = SignalInfo.of(item.type);
        b.append("\nЧТО ЭТО · ").append(si.title).append('\n').append(si.full());
        b.append("\n\nЭто публичный SSID, который сеть сама транслирует. Сеть не взламывается.");
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(item.name)
                .setMessage(b.toString());
        if (n != null && CameraStatus.isCamera(n)) {
            final String cameraBssid = n.bssid;
            b.append("\n\nКАМЕРА   ").append(CameraStatus.kind(n)).append('\n');
            b.append("СТАТУС   ")
                    .append(CameraStatus.airLine(n, System.currentTimeMillis())).append('\n');
            b.append("ЗАПИСЬ   ").append(CameraStatus.recordingState()).append('\n');
            b.append(CameraStatus.meaning());
            builder.setMessage(b.toString())
                    .setNeutralButton("AR-ПРИЗРАК", (dialog, which) ->
                            openGhost("wifi:" + cameraBssid))
                    .setPositiveButton("ЗАКРЫТЬ", null);
        } else {
            builder.setPositiveButton("ЗАКРЫТЬ", null);
        }
        builder.show();
    }

    private void openGhost(String id) {
        Intent intent = new Intent(requireContext(), GhostActivity.class);
        if (id != null) intent.putExtra(GhostActivity.EXTRA_ID, id);
        startActivity(intent);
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

    private void updateFilter() {
        btnFilter.setText(phonesOnly ? "ВСЕ УСТРОЙСТВА" : "ТОЛЬКО ТЕЛЕФОНЫ");
        btnFilter.setTextColor(ContextCompat.getColor(requireContext(),
                phonesOnly ? R.color.neon : R.color.dim));
    }

    private void toast(String text) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }
}
