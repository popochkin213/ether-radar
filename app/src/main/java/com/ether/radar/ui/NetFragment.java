package com.ether.radar.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.ether.radar.R;
import com.ether.radar.core.LanScanner;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class NetFragment extends Fragment {

    private LanScanner scanner;
    private MaterialButton btnScan;
    private MaterialButton btnRouter;
    private ProgressBar progress;
    private TextView tvStatus;
    private TextView tvSsid;
    private TextView tvIp;
    private TextView tvGateway;
    private TextView tvEmpty;
    private LinearLayout list;
    private String gateway = "";
    private boolean scanning;
    private boolean consentGiven;
    private final Map<String, LanScanner.Device> found = new LinkedHashMap<>();

    private final LanScanner.Callback callback = new LanScanner.Callback() {
        @Override
        public void onInfo(String ssid, String ip, String gw, String mask) {
            gateway = gw;
            tvSsid.setText("МОЯ СЕТЬ · " + ssid);
            tvIp.setText("IP " + ip + " · МАСКА " + mask);
            tvGateway.setText("GW " + gw);
            btnRouter.setEnabled(true);
            tvStatus.setText("СКАНИРУЮ " + ip.substring(0, ip.lastIndexOf('.') + 1) + "0/24…");
        }

        @Override
        public void onProgress(int done, int total, LanScanner.Device device) {
            progress.setMax(total);
            progress.setProgress(done);
            if (device != null && !found.containsKey(device.ip)) {
                found.put(device.ip, device);
                addRow(device);
            }
            tvStatus.setText(String.format(Locale.US, "ПРОВЕРЕНО %d / %d · НАЙДЕНО %d",
                    done, total, found.size()));
        }

        @Override
        public void onFinished(List<LanScanner.Device> devices) {
            if (!isAdded() || getView() == null) return;
            scanning = false;
            found.clear();
            list.removeAllViews();
            for (LanScanner.Device d : devices) {
                found.put(d.ip, d);
                addRow(d);
            }
            btnScan.setText("СКАНИРОВАТЬ СНОВА");
            progress.setProgress(progress.getMax());
            tvStatus.setText(devices.isEmpty()
                    ? "ГОТОВО · УСТРОЙСТВА НЕ ОТВЕТИЛИ"
                    : "ГОТОВО · НАЙДЕНО " + devices.size());
            tvEmpty.setVisibility(devices.isEmpty() ? View.VISIBLE : View.GONE);
            if (devices.isEmpty()) {
                tvEmpty.setText("НИКТО НЕ ОТВЕТИЛ\nПОПРОБУЙ ЕЩЁ РАЗ ИЛИ ПРОВЕРЬ WI-FI");
            }
        }

        @Override
        public void onError(String message) {
            if (!isAdded() || getView() == null) return;
            scanning = false;
            btnScan.setText("СКАНИРОВАТЬ СЕТЬ");
            tvStatus.setText("ОШИБКА · " + message);
            tvEmpty.setVisibility(View.VISIBLE);
            tvEmpty.setText(message.toUpperCase(Locale.getDefault()));
        }
    };

    public NetFragment() {
        super(R.layout.fragment_net);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        scanner = new LanScanner(requireContext());
        btnScan = view.findViewById(R.id.btn_lan_scan);
        btnRouter = view.findViewById(R.id.btn_router);
        progress = view.findViewById(R.id.lan_progress);
        tvStatus = view.findViewById(R.id.tv_lan_status);
        tvSsid = view.findViewById(R.id.tv_net_ssid);
        tvIp = view.findViewById(R.id.tv_net_ip);
        tvGateway = view.findViewById(R.id.tv_net_gateway);
        tvEmpty = view.findViewById(R.id.tv_net_empty);
        list = view.findViewById(R.id.list_net);

        btnScan.setOnClickListener(v -> {
            if (scanning) {
                scanner.cancel();
                scanning = false;
                btnScan.setText("СКАНИРОВАТЬ СНОВА");
                tvStatus.setText("ОСТАНОВЛЕНО");
                return;
            }
            confirmAndScan();
        });
        btnRouter.setOnClickListener(v -> {
            if (!gateway.isEmpty()) openBrowser("http://" + gateway);
        });
    }

    @Override
    public void onStop() {
        if (scanning) {
            scanner.cancel();
            scanning = false;
        }
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        if (scanner != null) scanner.cancel();
        super.onDestroyView();
    }

    private void confirmAndScan() {
        if (consentGiven) {
            startScan();
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Только своя сеть")
                .setMessage("Будут проверены приватные адреса текущей Wi-Fi-сети и несколько "
                        + "портов. Никаких атак, подбора паролей и внешних запросов.\n\n"
                        + "Подтверди, что это твоя сеть или у тебя есть разрешение владельца.")
                .setPositiveButton("ЭТО МОЯ СЕТЬ", (d, w) -> {
                    consentGiven = true;
                    startScan();
                })
                .setNegativeButton("ОТМЕНА", null)
                .show();
    }

    private void startScan() {
        if (!isAdded()) return;
        scanning = true;
        found.clear();
        list.removeAllViews();
        tvEmpty.setVisibility(View.GONE);
        btnScan.setText("ОСТАНОВИТЬ");
        progress.setProgress(0);
        tvStatus.setText("ПОДГОТОВКА…");
        scanner.scan(callback);
    }

    private void addRow(LanScanner.Device d) {
        if (!isAdded()) return;
        View row = getLayoutInflater().inflate(R.layout.item_net, list, false);
        TextView ip = row.findViewById(R.id.tv_ip);
        TextView label = row.findViewById(R.id.tv_label);
        TextView ports = row.findViewById(R.id.tv_ports);
        TextView vendor = row.findViewById(R.id.tv_vendor);
        TextView mac = row.findViewById(R.id.tv_mac);

        ip.setText(d.ip);
        label.setText(d.label());
        ports.setText(d.portsText());
        vendor.setText(d.vendor + " · " + d.mac);
        mac.setText(d.gateway ? "GW" : "");

        int color;
        if (d.gateway) {
            color = ContextCompat.getColor(requireContext(), R.color.amber);
            ip.setTextColor(color);
        } else if (d.ports.contains(554)) {
            color = ContextCompat.getColor(requireContext(), R.color.magenta);
            ip.setTextColor(color);
        } else if (!d.ports.isEmpty()) {
            color = ContextCompat.getColor(requireContext(), R.color.cyan);
            ip.setTextColor(color);
        } else {
            color = ContextCompat.getColor(requireContext(), R.color.dim);
            ip.setTextColor(ContextCompat.getColor(requireContext(), R.color.text));
        }
        label.setTextColor(color);

        if (d.ports.contains(80) || d.ports.contains(8080)) {
            row.setOnClickListener(v -> openBrowser("http://" + d.ip));
        } else if (d.ports.contains(443) || d.ports.contains(8443)) {
            row.setOnClickListener(v -> openBrowser("https://" + d.ip));
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(requireContext(), 8);
        list.addView(row, lp);
    }

    private void openBrowser(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(requireContext(), "Нет браузера", Toast.LENGTH_SHORT).show();
        }
    }
}
