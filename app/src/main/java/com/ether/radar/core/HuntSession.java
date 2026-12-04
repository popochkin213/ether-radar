package com.ether.radar.core;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Сессия охоты: RSSI, GPS-трейл, засечки и статистика. */
public final class HuntSession {

    public static final class Sample {
        public final long ts;
        public final int rssi;
        public final double lat;
        public final double lon;
        public final float accuracy;
        public final boolean mark;

        public Sample(long ts, int rssi, double lat, double lon, float accuracy, boolean mark) {
            this.ts = ts;
            this.rssi = rssi;
            this.lat = lat;
            this.lon = lon;
            this.accuracy = accuracy;
            this.mark = mark;
        }

        public boolean hasGeo() {
            return lat != 0 || lon != 0;
        }
    }

    private final List<Sample> samples = new ArrayList<>();
    private long startedAt;
    private long endedAt;
    private int minRssi = Integer.MAX_VALUE;
    private int maxRssi = -127;
    private long rssiSum;
    private int count;
    private double distanceMeters;
    private Sample best;
    private Sample lastGeo;

    public void start(long now) {
        startedAt = now;
        endedAt = 0;
        samples.clear();
        minRssi = Integer.MAX_VALUE;
        maxRssi = -127;
        rssiSum = 0;
        count = 0;
        distanceMeters = 0;
        best = null;
        lastGeo = null;
    }

    public void stop(long now) {
        if (endedAt == 0) endedAt = now;
    }

    public void add(long ts, int rssi, double lat, double lon, float accuracy, boolean mark) {
        if (rssi < -127 || rssi > 0) return;
        Sample s = new Sample(ts, rssi, lat, lon, accuracy, mark);
        samples.add(s);
        count++;
        rssiSum += rssi;
        minRssi = Math.min(minRssi, rssi);
        if (rssi > maxRssi) {
            maxRssi = rssi;
            best = s;
        } else if (best == null) {
            best = s;
        }
        if (s.hasGeo()) {
            if (lastGeo != null && lastGeo.hasGeo()) {
                distanceMeters += EtherEngine.distance(lastGeo.lat, lastGeo.lon, lat, lon);
            }
            lastGeo = s;
        }
    }

    public List<Sample> samples() {
        return new ArrayList<>(samples);
    }

    public int count() { return count; }
    public int minRssi() { return minRssi == Integer.MAX_VALUE ? 0 : minRssi; }
    public int maxRssi() { return maxRssi; }
    public int avgRssi() { return count == 0 ? 0 : (int) Math.round(rssiSum / (double) count); }
    public double distanceMeters() { return distanceMeters; }
    public Sample best() { return best; }
    public long startedAt() { return startedAt; }

    public long durationMs() {
        if (startedAt == 0) return 0;
        return Math.max(0, (endedAt == 0 ? System.currentTimeMillis() : endedAt) - startedAt);
    }

    public String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append("ЭФИР · охота\n");
        sb.append("время: ").append(formatDuration(durationMs())).append('\n');
        sb.append("точек: ").append(count).append('\n');
        sb.append("RSSI: мин ").append(minRssi()).append(" / сред ").append(avgRssi())
                .append(" / макс ").append(maxRssi()).append(" dBm\n");
        sb.append("дистанция: ").append(EtherEngine.distanceLabel(distanceMeters)).append('\n');
        if (best != null && best.hasGeo()) {
            sb.append(String.format(Locale.US, "лучшая точка: %.6f, %.6f (%d dBm)\n",
                    best.lat, best.lon, best.rssi));
        }
        return sb.toString();
    }

    public String csv() {
        StringBuilder sb = new StringBuilder();
        sb.append("time,iso,rssi,lat,lon,accuracy,mark\n");
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        for (Sample s : samples) {
            sb.append(fmt.format(new Date(s.ts))).append(',')
                    .append(iso.format(new Date(s.ts))).append(',')
                    .append(s.rssi).append(',')
                    .append(s.hasGeo() ? String.format(Locale.US, "%.6f", s.lat) : "").append(',')
                    .append(s.hasGeo() ? String.format(Locale.US, "%.6f", s.lon) : "").append(',')
                    .append(s.hasGeo() ? String.format(Locale.US, "%.1f", s.accuracy) : "").append(',')
                    .append(s.mark ? 1 : 0).append('\n');
        }
        return sb.toString();
    }

    public String gpx() {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<gpx version=\"1.1\" creator=\"ETHER Hunt\" ")
                .append("xmlns=\"http://www.topografix.com/GPX/1/1\">\n");
        sb.append("  <trk><name>ETHER hunt</name><trkseg>\n");
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        for (Sample s : samples) {
            if (!s.hasGeo()) continue;
            sb.append("    <trkpt lat=\"").append(String.format(Locale.US, "%.7f", s.lat))
                    .append("\" lon=\"").append(String.format(Locale.US, "%.7f", s.lon))
                    .append("\"><time>").append(iso.format(new Date(s.ts)))
                    .append("</time><desc>RSSI ").append(s.rssi)
                    .append(" dBm").append(s.mark ? " · засечка" : "")
                    .append("</desc></trkpt>\n");
        }
        sb.append("  </trkseg></trk>\n</gpx>\n");
        return sb.toString();
    }

    public static String formatDuration(long ms) {
        long sec = Math.max(0, ms / 1000);
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long s = sec % 60;
        return h > 0 ? String.format(Locale.US, "%d:%02d:%02d", h, m, s)
                : String.format(Locale.US, "%02d:%02d", m, s);
    }
}
