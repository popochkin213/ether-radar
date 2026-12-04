package com.ether.radar.core;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** GPX-трек прогулки. */
public final class GpxExporter {

    private GpxExporter() {
    }

    public static String buildGpx(String name, List<GeoPoint> track) {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<gpx version=\"1.1\" creator=\"ETHER Radar\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n");
        sb.append("  <trk>\n");
        sb.append("    <name>").append(xml(name)).append("</name>\n");
        sb.append("    <trkseg>\n");
        for (GeoPoint p : track) {
            sb.append("      <trkpt lat=\"").append(String.format(Locale.US, "%.7f", p.lat))
                    .append("\" lon=\"").append(String.format(Locale.US, "%.7f", p.lon)).append("\">\n");
            if (!Double.isNaN(p.alt)) {
                sb.append("        <ele>").append(String.format(Locale.US, "%.1f", p.alt)).append("</ele>\n");
            }
            sb.append("        <time>")
                    .append(DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(p.ts)))
                    .append("</time>\n");
            sb.append("      </trkpt>\n");
        }
        sb.append("    </trkseg>\n");
        sb.append("  </trk>\n");
        sb.append("</gpx>\n");
        return sb.toString();
    }

    private static String xml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
