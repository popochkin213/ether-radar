package com.ether.radar.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Эвристика «хвоста»: устройство, которое остаётся рядом и двигается вместе с тобой.
 * Это не доказательство слежки, а повод проверить.
 */
public final class TrackerRules {

    public static final long MIN = 60_000L;

    public static final class Stat {
        public final String address;
        public final String name;
        public final String kind;
        public final int places;
        public final int count;
        public final int maxRssi;
        public final long first;
        public final long last;

        public Stat(String address, String name, String kind, int places, int count,
                    int maxRssi, long first, long last) {
            this.address = address;
            this.name = name;
            this.kind = kind;
            this.places = places;
            this.count = count;
            this.maxRssi = maxRssi;
            this.first = first;
            this.last = last;
        }

        public long span() {
            return Math.max(0, last - first);
        }
    }

    private TrackerRules() {
    }

    public static Map<String, String> evaluate(List<Stat> stats, long now) {
        Map<String, String> out = new LinkedHashMap<>();
        if (stats == null) return out;
        for (Stat s : stats) {
            if (s.address == null) continue;
            if (now - s.last > 10 * MIN) continue; // давно не видно
            long span = s.span();
            String reason = null;
            if (s.places >= 2 && span >= 8 * MIN && (s.kind != null || s.count >= 8)) {
                reason = "замечен в " + s.places + " местах за " + minutes(span);
            } else if (s.kind != null && span >= 20 * MIN && s.count >= 6 && s.maxRssi >= -88) {
                reason = "метка рядом уже " + minutes(span);
            } else if (span >= 45 * MIN && s.count >= 15 && s.maxRssi >= -75) {
                reason = "постоянно в эфире " + minutes(span);
            }
            if (reason != null) out.put(s.address, reason);
        }
        return out;
    }

    public static String minutes(long spanMs) {
        long m = spanMs / MIN;
        if (m < 1) return "<1 мин";
        if (m < 60) return m + " мин";
        long h = m / 60;
        long rest = m % 60;
        return rest == 0 ? h + " ч" : h + " ч " + rest + " мин";
    }

    public static List<Stat> sample() {
        return new ArrayList<>();
    }
}
