package com.ether.radar.core;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Файлы наружу: WiGLE CSV, GPX и снимок радара. */
public final class ExportManager {

    private ExportManager() {
    }

    public static File saveWigle(Context context, List<WifiNetwork> networks,
                                 List<GeoPoint> track) throws IOException {
        String csv = WigleExporter.buildCsv(networks, track, "1.0",
                Build.MODEL, Build.VERSION.RELEASE, Build.BRAND, Build.DEVICE,
                Build.BOARD, Build.DISPLAY);
        return write(context, "ether-wigle-" + stamp() + ".csv", csv);
    }

    public static File saveGpx(Context context, List<GeoPoint> track) throws IOException {
        String gpx = GpxExporter.buildGpx("ETHER " + stamp(), track);
        return write(context, "ether-track-" + stamp() + ".gpx", gpx);
    }

    public static File saveHuntCsv(Context context, String content) throws IOException {
        return write(context, "ether-hunt-" + stamp() + ".csv", content);
    }

    public static File saveHuntGpx(Context context, String content) throws IOException {
        return write(context, "ether-hunt-" + stamp() + ".gpx", content);
    }

    public static File saveHeatGeoJson(Context context, String content) throws IOException {
        return write(context, "ether-heat-" + stamp() + ".geojson", content);
    }

    public static File saveHeatCsv(Context context, String content) throws IOException {
        return write(context, "ether-heat-" + stamp() + ".csv", content);
    }

    public static File saveSnapshot(Context context, Bitmap bitmap) throws IOException {
        File dir = new File(context.getCacheDir(), "exports");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Нет каталога exports");
        File file = new File(dir, "ether-radar-" + stamp() + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        return file;
    }

    private static File write(Context context, String name, String content) throws IOException {
        File dir = new File(context.getCacheDir(), "exports");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Нет каталога exports");
        File file = new File(dir, name);
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            w.write(content);
        }
        return file;
    }

    private static String stamp() {
        return new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
    }
}
