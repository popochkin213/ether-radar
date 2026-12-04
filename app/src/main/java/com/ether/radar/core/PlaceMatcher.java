package com.ether.radar.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Узнавание места по облаку Wi-Fi-сетей. Без GPS — только отпечаток эфира. */
public final class PlaceMatcher {

    private PlaceMatcher() {
    }

    public static Set<String> topBssids(List<WifiNetwork> networks, int limit) {
        List<WifiNetwork> copy = new ArrayList<>(networks);
        Collections.sort(copy, new Comparator<WifiNetwork>() {
            @Override
            public int compare(WifiNetwork a, WifiNetwork b) {
                return Integer.compare(b.rssi, a.rssi);
            }
        });
        Set<String> out = new LinkedHashSet<>();
        for (WifiNetwork n : copy) {
            if (n.bssid == null || n.bssid.isEmpty()) continue;
            out.add(n.bssid.toUpperCase(Locale.ROOT));
            if (out.size() >= limit) break;
        }
        return out;
    }

    public static double jaccard(Set<String> a, Set<String> b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) return 0;
        int intersection = 0;
        for (String s : a) if (b.contains(s)) intersection++;
        int union = a.size() + b.size() - intersection;
        return union == 0 ? 0 : (double) intersection / union;
    }

    public static double overlap(Set<String> a, Set<String> b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) return 0;
        int intersection = 0;
        for (String s : a) if (b.contains(s)) intersection++;
        int min = Math.min(a.size(), b.size());
        return min == 0 ? 0 : (double) intersection / min;
    }

    public static boolean matches(Set<String> a, Set<String> b) {
        if (a == null || b == null || a.size() < 2 || b.size() < 2) return false;
        return overlap(a, b) >= 0.6 && jaccard(a, b) >= 0.35;
    }

    public static String fingerprint(Set<String> bssids) {
        List<String> list = new ArrayList<>(bssids);
        Collections.sort(list);
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        return sb.toString();
    }

    public static Set<String> parse(String fingerprint) {
        Set<String> out = new LinkedHashSet<>();
        if (fingerprint == null || fingerprint.isEmpty()) return out;
        for (String s : fingerprint.split(",")) {
            if (!s.trim().isEmpty()) out.add(s.trim());
        }
        return out;
    }

    public static String shortFingerprint(String fingerprint) {
        if (fingerprint == null || fingerprint.isEmpty()) return "—";
        int h = fingerprint.hashCode();
        return String.format("%08X", h);
    }
}
