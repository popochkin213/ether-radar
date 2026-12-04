package com.ether.radar.ui;

import android.content.Context;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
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
import com.ether.radar.core.ChannelMath;
import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.NearbyBuilder;
import com.ether.radar.core.NearbyItem;
import com.ether.radar.core.SecurityAudit;
import com.ether.radar.core.SignalInfo;
import com.ether.radar.core.Snapshot;
import com.ether.radar.core.WifiNetwork;
import com.ether.radar.core.WifiRttHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class WifiFragment extends Fragment {

    private EtherEngine engine;
    private LinearLayout list;
    private TextView tvCount;
    private TextView tvOpen;
    private TextView tvTwins;
    private TextView tv5g;
    private TextView tvEmpty;
    private TextView tvHint;
    private ChannelView channelView;
    private MaterialButton btnFilter;
    private boolean openOnly;
    private String signature = "";

    private final EtherEngine.Listener listener = this::render;

    public WifiFragment() {
        super(R.layout.fragment_wifi);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        engine = EtherEngine.get(requireContext());
        list = view.findViewById(R.id.list_wifi);
        tvCount = view.findViewById(R.id.tv_count);
        tvOpen = view.findViewById(R.id.tv_open);
        tvTwins = view.findViewById(R.id.tv_twins);
        tv5g = view.findViewById(R.id.tv_5g);
        tvEmpty = view.findViewById(R.id.tv_empty);
        tvHint = view.findViewById(R.id.tv_hint);
        channelView = view.findViewById(R.id.channel_view);
        btnFilter = view.findViewById(R.id.btn_filter);

        view.findViewById(R.id.btn_scan).setOnClickListener(v -> {
            boolean ok = engine.rescanWifi();
            if (ok) {
                tvHint.setText("СКАН ЗАПРОШЕН");
                toast("Сканирую эфир…");
            } else {
                toast("Android лимитирует сканы — подожди около 30 секунд");
            }
        });
        btnFilter.setOnClickListener(v -> {
            openOnly = !openOnly;
            updateFilterButton();
            signature = "";
            render();
        });
        updateFilterButton();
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
        int open = 0;
        int twins = 0;
        int five = 0;
        int six = 0;
        int hotspots = 0;
        int[] channels = new int[14];
        for (WifiNetwork n : s.wifi) {
            if (n.isOpen()) open++;
            if (n.evilTwin) twins++;
            if (ChannelMath.is5(n.frequency)) five++;
            if (ChannelMath.is6(n.frequency)) six++;
            if (NearbyBuilder.isHotspotLike(n)) hotspots++;
            if (ChannelMath.is24(n.frequency)
                    && n.channel >= 1 && n.channel <= 14) {
                channels[n.channel - 1]++;
            }
        }
        tvCount.setText(String.valueOf(s.wifi.size()));
        tvOpen.setText(String.valueOf(open));
        tvTwins.setText(String.valueOf(twins));
        tv5g.setText(String.valueOf(five));
        tvHint.setText(hotspots > 0
                ? "ХОТСПОТОВ: " + hotspots + " · СЕТЬ → ДЕТАЛИ"
                : "СЕТЬ → ДЕТАЛИ");
        channelView.setData(channels, five, six);

        List<WifiNetwork> shown = new ArrayList<>();
        for (WifiNetwork n : s.wifi) {
            if (!openOnly || n.isOpen()) shown.add(n);
        }
        StringBuilder sig = new StringBuilder(openOnly ? "1|" : "0|");
        for (WifiNetwork n : shown) {
            sig.append(n.bssid).append(':').append(n.rssi).append(':')
                    .append(n.evilTwin ? 1 : 0).append(':').append(n.security).append('|');
        }
        if (!sig.toString().equals(signature)) {
            signature = sig.toString();
            rebuild(shown);
        }
        tvEmpty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        if (shown.isEmpty()) {
            tvEmpty.setText(openOnly
                    ? "ОТКРЫТЫХ СЕТЕЙ НЕТ\nХОРОШИЙ ЗНАК"
                    : "СЕТИ НЕ НАЙДЕНЫ\nВКЛЮЧИ WI-FI И ГЕОЛОКАЦИЮ");
        }
    }

    private void rebuild(List<WifiNetwork> networks) {
        Context ctx = requireContext();
        list.removeAllViews();
        for (WifiNetwork n : networks) {
            View row = getLayoutInflater().inflate(R.layout.item_wifi, list, false);
            bind(row, n);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(ctx, 8);
            list.addView(row, lp);
        }
    }

    private void bind(View row, WifiNetwork n) {
        Context ctx = requireContext();
        TextView ssid = row.findViewById(R.id.tv_ssid);
        TextView bssid = row.findViewById(R.id.tv_bssid);
        TextView meta = row.findViewById(R.id.tv_meta);
        TextView tags = row.findViewById(R.id.tv_tags);
        TextView rssi = row.findViewById(R.id.tv_rssi);
        View stripe = row.findViewById(R.id.stripe);

        ssid.setText(n.displaySsid());
        bssid.setText(n.bssid);
        String width = n.channelWidthMhz > 0 ? " · " + n.channelWidthMhz + " МГц" : "";
        meta.setText("CH " + n.channel + " · " + n.band + width + " · " + n.vendor);

        StringBuilder tagText = new StringBuilder(n.security);
        if (n.wps) tagText.append(" · WPS");
        if (n.evilTwin) tagText.append(" · ДВОЙНИК?");
        if (n.isOpen()) tagText.append(" · ОТКРЫТА");
        String kind = NearbyBuilder.typeFromSsid(n.displaySsid());
        if (kind != null && !"PHONE".equals(kind)) {
            tagText.append(" · ").append(NearbyBuilder.shortType(kind));
        }
        if (NearbyBuilder.isHotspotLike(n)) tagText.append(" · ХОТСПОТ?");
        tags.setText(tagText.toString());
        int riskColor = riskColor(n);
        tags.setTextColor(riskColor);
        stripe.setBackgroundColor(riskColor);
        rssi.setText(String.valueOf(n.rssi));
        rssi.setTextColor(signalColor(n.rssi));

        row.setOnClickListener(v -> details(n));
    }

    private int riskColor(WifiNetwork n) {
        Context ctx = requireContext();
        if (n.evilTwin) return ContextCompat.getColor(ctx, R.color.magenta);
        switch (n.risk()) {
            case 3:
                return ContextCompat.getColor(ctx, R.color.danger);
            case 2:
                return ContextCompat.getColor(ctx, R.color.amber);
            case 1:
                return ContextCompat.getColor(ctx, R.color.cyan);
            default:
                return ContextCompat.getColor(ctx, R.color.neon);
        }
    }

    private int signalColor(int rssi) {
        Context ctx = requireContext();
        if (rssi >= -55) return ContextCompat.getColor(ctx, R.color.neon);
        if (rssi >= -70) return ContextCompat.getColor(ctx, R.color.cyan);
        if (rssi >= -82) return ContextCompat.getColor(ctx, R.color.amber);
        return ContextCompat.getColor(ctx, R.color.danger);
    }

    private void details(WifiNetwork n) {
        StringBuilder b = new StringBuilder();
        b.append("BSSID   ").append(n.bssid).append('\n');
        b.append("ЗАЩИТА  ").append(n.security);
        if (n.wps) b.append(" + WPS");
        b.append('\n');
        b.append("КАНАЛ   ").append(n.channel).append(" · ").append(n.band);
        if (n.channelWidthMhz > 0) b.append(" · ").append(n.channelWidthMhz).append(" МГц");
        b.append('\n');
        b.append("СИГНАЛ  ").append(n.rssi).append(" dBm");
        b.append(" · сглаж. ").append(n.rssiSmooth).append(" dBm\n");
        b.append("МАКС.   ").append(n.maxRssi).append(" dBm · виден ")
                .append(n.sightings).append(" раз\n");
        b.append("КАЧЕСТВО ").append(n.quality()).append("% · шум ±")
                .append(n.rssiDeviation).append(" dB\n");
        b.append("ЧАСТОТА ").append(n.frequency).append(" МГц\n");
        b.append("ВЕНДОР  ").append(n.vendor).append('\n');
        b.append("РИСК    ").append(n.riskLabel()).append('\n');
        double meters = Math.pow(10, (-40 - n.signal()) / 20.0);
        meters = Math.max(0.5, Math.min(100, meters));
        b.append(String.format(Locale.US, "ДИСТАНЦИЯ ~%.0f м (очень грубо)\n", meters));
        b.append("CAPS    ").append(n.capabilities == null ? "—" : n.capabilities).append('\n');
        b.append("ВПЕРВЫЕ ").append(Ui.dateTime(n.firstSeen)).append('\n');
        if (n.evilTwin) b.append("\nВНИМАНИЕ: тот же SSID с другой защитой — возможен двойник.\n");
        b.append('\n');
        for (String issue : SecurityAudit.issues(n)) {
            b.append("• ").append(issue).append('\n');
        }
        String kind = NearbyBuilder.typeFromSsid(n.displaySsid());
        if (kind == null && NearbyBuilder.isHotspotLike(n)) kind = NearbyItem.PHONE;
        SignalInfo.Info info = SignalInfo.of(kind);
        b.append("\nЧТО ЭТО · ").append(info.title).append('\n').append(info.full());
        b.append("\n\nПриложение не подключается к сети.");
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(n.displaySsid())
                .setMessage(b.toString())
                .setPositiveButton("ЗАКРЫТЬ", null);
        if (WifiRttHelper.supported(requireContext())) {
            builder.setNeutralButton("RTT", (dialog, which) -> rtt(n));
        }
        builder.show();
    }

    private void rtt(WifiNetwork n) {
        if (ContextCompat.checkSelfPermission(requireContext(),
                android.Manifest.permission.ACCESS_FINE_LOCATION)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            toast("Для RTT нужна точная геолокация");
            return;
        }
        ScanResult ap = null;
        try {
            WifiManager wm = (WifiManager) requireContext().getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                for (ScanResult r : wm.getScanResults()) {
                    if (r.BSSID != null && r.BSSID.equalsIgnoreCase(n.bssid)) {
                        ap = r;
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (ap == null) {
            toast("Нет свежего ScanResult для RTT");
            return;
        }
        final ScanResult target = ap;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("RTT · измеряю")
                .setMessage("Проверяю 802.11mc до " + n.displaySsid() + "…")
                .setPositiveButton("OK", null)
                .show();
        WifiRttHelper.range(requireContext(), target, text -> {
            if (!isAdded()) return;
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("RTT · " + n.displaySsid())
                    .setMessage(text)
                    .setPositiveButton("ЗАКРЫТЬ", null)
                    .show();
        });
    }

    private void updateFilterButton() {
        btnFilter.setText(openOnly ? "ВСЕ СЕТИ" : "ТОЛЬКО ОТКРЫТЫЕ");
        btnFilter.setTextColor(ContextCompat.getColor(requireContext(),
                openOnly ? R.color.neon : R.color.dim));
    }

    private void toast(String text) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
    }
}
