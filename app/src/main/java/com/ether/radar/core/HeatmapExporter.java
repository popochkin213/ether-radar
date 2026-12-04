package com.ether.radar.core;

import java.util.List;
import java.util.Locale;

/** Экспорт тепловой карты без внешних сервисов. */
public final class HeatmapExporter {

    private HeatmapExporter() {
    }

    public static String geoJson(List<RfPoint> points, List<GeoPoint> track) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"type\":\"FeatureCollection\",\"features\":[");
        boolean first = true;
        if (track != null && track.size() > 1) {
            sb.append("{\"type\":\"Feature\",\"properties\":{\"kind\":\"track\"},\"geometry\":")
                    .append("{\"type\":\"LineString\",\"coordinates\":[");
            for (int i = 0; i < track.size(); i++) {
                GeoPoint g = track.get(i);
                if (i > 0) sb.append(',');
                sb.append('[').append(fmt(g.lon)).append(',').append(fmt(g.lat)).append(']');
            }
            sb.append("]}}");
            first = false;
        }
        for (RfPoint p : points) {
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"type\":\"Feature\",\"properties\":{")
                    .append("\"rssi\":").append(p.rssi).append(',')
                    .append("\"kind\":\"").append(p.kindLabel()).append("\",")
                    .append("\"name\":\"").append(esc(p.name)).append("\"},")
                    .append("\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
                    .append(fmt(p.lon)).append(',').append(fmt(p.lat)).append("]}}");
        }
        sb.append("]}");
        return sb.toString();
    }

    public static String csv(List<RfPoint> points) {
        StringBuilder sb = new StringBuilder("time,kind,name,rssi,lat,lon\n");
        for (RfPoint p : points) {
            sb.append(p.ts).append(',')
                    .append(p.kindLabel()).append(',')
                    .append(csv(p.name)).append(',')
                    .append(p.rssi).append(',')
                    .append(fmt(p.lat)).append(',')
                    .append(fmt(p.lon)).append('\n');
        }
        return sb.toString();
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.7f", v);
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", " ").replace("\r", " ");
    }

    private static String csv(String s) {
        if (s == null) return "";
        String v = s.replace("\n", " ").replace("\r", " ").trim();
        if (v.contains(",") || v.contains("\"")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
