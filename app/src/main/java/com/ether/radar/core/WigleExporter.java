package com.ether.radar.core;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** WiGLE CSV 1.4 для wardriving-логов. */
public final class WigleExporter {

    private WigleExporter() {
    }

    public static String buildCsv(List<WifiNetwork> networks, List<GeoPoint> track,
                                  String appRelease, String model, String release, String brand,
                                  String device, String board, String display) {
        StringBuilder sb = new StringBuilder(8192);
        sb.append("WigleWifi-1.4")
                .append(",appRelease=").append(clean(appRelease))
                .append(",model=").append(clean(model))
                .append(",release=").append(clean(release))
                .append(",device=").append(clean(device))
                .append(",display=").append(clean(display))
                .append(",board=").append(clean(board))
                .append(",brand=").append(clean(brand))
                .append('\n');
        sb.append("MAC,SSID,AuthMode,FirstSeen,Channel,RSSI,CurrentLatitude,CurrentLongitude,AltitudeMeters,AccuracyMeters,Type\n");

        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        for (WifiNetwork n : networks) {
            GeoPoint p = nearest(track, n.lastSeen);
            sb.append(csv(n.bssid))
                    .append(',').append(csv(n.displaySsid()))
                    .append(',').append(csv(SecurityAudit.authMode(n)))
                    .append(',').append(fmt.format(new Date(n.lastSeen)))
                    .append(',').append(n.channel)
                    .append(',').append(n.rssi)
                    .append(',').append(p == null ? "" : String.format(Locale.US, "%.6f", p.lat))
                    .append(',').append(p == null ? "" : String.format(Locale.US, "%.6f", p.lon))
                    .append(',').append(p == null ? "" : String.format(Locale.US, "%.1f", p.alt))
                    .append(',').append(p == null ? "" : String.format(Locale.US, "%.1f", p.accuracy))
                    .append(",WIFI\n");
        }
        return sb.toString();
    }

    private static GeoPoint nearest(List<GeoPoint> track, long ts) {
        if (track == null || track.isEmpty()) return null;
        GeoPoint best = track.get(0);
        long bestDelta = Math.abs(best.ts - ts);
        for (GeoPoint p : track) {
            long delta = Math.abs(p.ts - ts);
            if (delta < bestDelta) {
                best = p;
                bestDelta = delta;
            }
        }
        return best;
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replace(",", " ").replace("\n", " ").trim();
    }

    private static String csv(String s) {
        if (s == null) return "";
        String v = s.replace("\n", " ").replace("\r", " ").trim();
        if (v.contains(",") || v.contains("\"")) {
            v = v.replace("\"", "\"\"");
            return "\"" + v + "\"";
        }
        return v;
    }
}
