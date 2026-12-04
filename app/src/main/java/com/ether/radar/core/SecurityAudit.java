package com.ether.radar.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Разбор возможностей Wi-Fi-сети и оценка риска. Пассивно, без подключения. */
public final class SecurityAudit {

    private SecurityAudit() {
    }

    public static String security(String capabilities) {
        String c = capabilities == null ? "" : capabilities.toUpperCase(Locale.ROOT);
        boolean wpa3 = c.contains("WPA3") || c.contains("SAE");
        boolean wpa2 = c.contains("WPA2");
        if (wpa3 && wpa2) return "WPA2/3";
        if (wpa3) return "WPA3";
        if (c.contains("OWE")) return "OWE";
        if (wpa2) return "WPA2";
        if (c.contains("WPA")) return "WPA";
        if (c.contains("WEP")) return "WEP";
        return "OPEN";
    }

    public static boolean hasWps(String capabilities) {
        return capabilities != null
                && capabilities.toUpperCase(Locale.ROOT).contains("WPS");
    }

    public static void markEvilTwins(List<WifiNetwork> networks) {
        Map<String, Set<String>> bySsid = new HashMap<>();
        for (WifiNetwork n : networks) {
            String ssid = n.displaySsid();
            if ("<СКРЫТА>".equals(ssid)) continue;
            Set<String> set = bySsid.get(ssid);
            if (set == null) {
                set = new HashSet<>();
                bySsid.put(ssid, set);
            }
            set.add(n.security);
        }
        for (WifiNetwork n : networks) {
            n.evilTwin = false;
            String ssid = n.displaySsid();
            Set<String> set = bySsid.get(ssid);
            if (set != null && set.size() > 1) {
                // WPA2/WPA3-переход — это норма. Тревожно, когда та же сеть
                // одновременно открыта или на WEP и при этом закрыта иначе.
                boolean mixedOpen = set.contains("OPEN");
                boolean mixedWep = set.contains("WEP");
                n.evilTwin = mixedOpen || mixedWep;
            }
        }
    }

    public static List<String> issues(WifiNetwork n) {
        List<String> out = new ArrayList<>();
        if ("OPEN".equals(n.security)) {
            out.add("Сеть без пароля: трафик виден любому рядом.");
        }
        if ("WEP".equals(n.security)) {
            out.add("WEP взламывается за минуты. Не используй для важного.");
        }
        if ("WPA".equals(n.security)) {
            out.add("Старый WPA. Лучше WPA2/WPA3.");
        }
        if (n.wps) {
            out.add("Включён WPS — это дополнительная дыра в защите.");
        }
        if (n.evilTwin) {
            out.add("Похоже на двойника: тот же SSID, но другая защита. Проверь BSSID.");
        }
        if (out.isEmpty()) {
            out.add("Явных проблем не видно. Это не значит, что сеть безопасна.");
        }
        return out;
    }

    public static String authMode(WifiNetwork n) {
        String c = n.capabilities == null ? "" : n.capabilities;
        return c.replace(',', ' ');
    }
}
