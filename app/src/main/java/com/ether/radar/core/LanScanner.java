package com.ether.radar.core;

import android.content.Context;
import android.net.DhcpInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.FileReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Аудит ТОЛЬКО своей Wi-Fi-сети: /24, приватные адреса, семь портов.
 * Никаких эксплойтов, подбора паролей и обращений к внешним адресам.
 */
public final class LanScanner {

    private static final int[] PORTS = {80, 443, 22, 53, 554, 8080, 8443, 9100};
    private static final int CONNECT_TIMEOUT_MS = 220;

    public static final class Device {
        public final String ip;
        public final List<Integer> ports;
        public final boolean gateway;
        public String mac = "—";
        public String vendor = "—";

        public Device(String ip, List<Integer> ports, boolean gateway) {
            this.ip = ip;
            this.ports = ports;
            this.gateway = gateway;
        }

        public String label() {
            if (gateway) return "РОУТЕР / ШЛЮЗ";
            if (ports.contains(554)) return "КАМЕРА / RTSP";
            if (ports.contains(9100)) return "ПРИНТЕР";
            if (ports.contains(22)) return "SSH-ХОСТ";
            if (ports.contains(53)) return "DNS / РОУТЕР";
            if (ports.contains(80) || ports.contains(443)
                    || ports.contains(8080) || ports.contains(8443)) {
                return "ВЕБ-УСТРОЙСТВО";
            }
            return "УСТРОЙСТВО";
        }

        public String portsText() {
            if (ports.isEmpty()) return "ПОРТЫ НЕ ОТВЕЧАЮТ";
            StringBuilder sb = new StringBuilder();
            for (Integer p : ports) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(p);
            }
            return "ПОРТЫ " + sb;
        }
    }

    public interface Callback {
        void onInfo(String ssid, String ip, String gateway, String mask);

        void onProgress(int done, int total, Device device);

        void onFinished(List<Device> devices);

        void onError(String message);
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private ExecutorService pool;

    public LanScanner(Context context) {
        this.app = context.getApplicationContext();
    }

    public void scan(Callback callback) {
        cancelled.set(false);
        String ip;
        String gateway;
        String mask;
        String ssid;
        try {
            WifiManager wifi = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) {
                postError(callback, "Wi-Fi недоступен");
                return;
            }
            WifiInfo info = wifi.getConnectionInfo();
            int ipInt = info == null ? 0 : info.getIpAddress();
            ip = intToIp(ipInt);
            if (!isPrivate(ip)) {
                postError(callback, "Нужно подключиться к своей Wi-Fi-сети с приватным IP");
                return;
            }
            DhcpInfo dhcp = wifi.getDhcpInfo();
            gateway = dhcp == null ? "" : intToIp(dhcp.gateway);
            if (!isPrivate(gateway)) gateway = defaultGateway(ip);
            mask = dhcp == null ? "255.255.255.0" : intToIp(dhcp.netmask);
            ssid = info.getSSID();
            if (ssid == null || ssid.contains("unknown") || ssid.startsWith("0x")) {
                ssid = "МОЯ СЕТЬ";
            }
        } catch (Exception e) {
            postError(callback, "Не удалось прочитать Wi-Fi-соединение");
            return;
        }

        final String fSsid = ssid;
        final String fIp = ip;
        final String fGateway = gateway;
        final String fMask = mask;
        main.post(() -> callback.onInfo(fSsid, fIp, fGateway, fMask));

        final List<String> hosts = hostRange(ip, gateway);
        final int total = hosts.size();
        final AtomicInteger done = new AtomicInteger();
        final List<Device> found = Collections.synchronizedList(new ArrayList<>());
        pool = Executors.newFixedThreadPool(28, r -> {
            Thread t = new Thread(r, "lan-probe");
            t.setDaemon(true);
            return t;
        });

        for (String host : hosts) {
            if (cancelled.get()) break;
            final boolean isGateway = host.equals(gateway);
            pool.execute(() -> {
                if (!isPrivate(host)) return;
                List<Integer> ports = probe(host);
                int d = done.incrementAndGet();
                Device device = null;
                if (!ports.isEmpty() || isGateway) {
                    device = new Device(host, ports, isGateway);
                    found.add(device);
                }
                final Device fDevice = device;
                if (d % 5 == 0 || fDevice != null) {
                    main.post(() -> callback.onProgress(d, total, fDevice));
                }
            });
        }
        pool.shutdown();

        new Thread(() -> {
            try {
                pool.awaitTermination(120, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            Map<String, String> arp = readArp();
            for (Device d : found) {
                String mac = arp.get(d.ip);
                if (mac != null) {
                    d.mac = mac;
                    d.vendor = VendorDb.fromMac(mac);
                }
            }
            List<Device> sorted = new ArrayList<>(found);
            Collections.sort(sorted, new Comparator<Device>() {
                @Override
                public int compare(Device a, Device b) {
                    if (a.gateway != b.gateway) return a.gateway ? -1 : 1;
                    return Long.compare(ipToLong(a.ip), ipToLong(b.ip));
                }
            });
            main.post(() -> callback.onFinished(sorted));
        }, "lan-wait").start();
    }

    public void cancel() {
        cancelled.set(true);
        if (pool != null) pool.shutdownNow();
    }

    private void postError(Callback callback, String message) {
        main.post(() -> callback.onError(message));
    }

    private List<Integer> probe(String host) {
        List<Integer> open = new ArrayList<>();
        for (int port : PORTS) {
            if (cancelled.get()) break;
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
                open.add(port);
            } catch (Exception ignored) {
            } finally {
                try {
                    socket.close();
                } catch (Exception ignored) {
                }
            }
        }
        return open;
    }

    public static List<String> hostRange(String ip, String gateway) {
        Set<String> out = new LinkedHashSet<>();
        if (gateway != null && isPrivate(gateway)) out.add(gateway);
        int dot = ip.lastIndexOf('.');
        if (dot <= 0) return new ArrayList<>(out);
        String base = ip.substring(0, dot + 1);
        for (int i = 1; i <= 254; i++) {
            String host = base + i;
            if (!host.equals(ip)) out.add(host);
        }
        return new ArrayList<>(out);
    }

    public static boolean isPrivate(String ip) {
        int[] p = parse(ip);
        if (p == null) return false;
        if (p[0] == 10) return true;
        if (p[0] == 172 && p[1] >= 16 && p[1] <= 31) return true;
        if (p[0] == 192 && p[1] == 168) return true;
        return p[0] == 169 && p[1] == 254;
    }

    public static String intToIp(int value) {
        return (value & 0xff) + "." + ((value >>> 8) & 0xff) + "."
                + ((value >>> 16) & 0xff) + "." + ((value >>> 24) & 0xff);
    }

    public static long ipToLong(String ip) {
        int[] p = parse(ip);
        if (p == null) return 0;
        return ((long) p[0] << 24) | ((long) p[1] << 16) | ((long) p[2] << 8) | p[3];
    }

    public static Map<String, String> parseArp(String content) {
        Map<String, String> out = new HashMap<>();
        if (content == null) return out;
        for (String line : content.split("\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("IP address")) continue;
            String[] p = t.split("\\s+");
            if (p.length < 4) continue;
            if (!"0x2".equalsIgnoreCase(p[2])) continue;
            if (!p[3].contains(":")) continue;
            out.put(p[0], p[3].toUpperCase(Locale.ROOT));
        }
        return out;
    }

    private static Map<String, String> readArp() {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/net/arp"))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            return parseArp(sb.toString());
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    private static String defaultGateway(String ip) {
        int dot = ip.lastIndexOf('.');
        return dot <= 0 ? "" : ip.substring(0, dot + 1) + "1";
    }

    private static int[] parse(String ip) {
        if (ip == null) return null;
        String[] parts = ip.split("\\.");
        if (parts.length != 4) return null;
        int[] out = new int[4];
        try {
            for (int i = 0; i < 4; i++) {
                out[i] = Integer.parseInt(parts[i]);
                if (out[i] < 0 || out[i] > 255) return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return out;
    }
}
