package com.ether.radar.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Оценка координат цели по RSSI и GPS-точкам наблюдения.
 * Это НЕ пеленг: одна антенна не даёт направление. Модель log-distance,
 * сеточный поиск и честный радиус неуверенности.
 */
public final class RssiLocalizer {

    public static final class Estimate {
        public final double lat;
        public final double lon;
        public final double rmsDb;
        public final double radiusMeters;
        public final int samples;

        Estimate(double lat, double lon, double rmsDb, double radiusMeters, int samples) {
            this.lat = lat;
            this.lon = lon;
            this.rmsDb = rmsDb;
            this.radiusMeters = radiusMeters;
            this.samples = samples;
        }

        public String line() {
            return String.format(Locale.US, "ЦЕЛЬ ~%.6f, %.6f · ±%.0f м · %d точек",
                    lat, lon, radiusMeters, samples);
        }
    }

    private RssiLocalizer() {
    }

    public static Estimate estimate(List<HuntSession.Sample> input, int txPower) {
        if (input == null) return null;
        List<HuntSession.Sample> samples = new ArrayList<>();
        for (HuntSession.Sample s : input) {
            if (s.hasGeo() && s.rssi > -127) samples.add(s);
        }
        if (samples.size() < 4) return null;
        int tx = txPower <= -100 ? -59 : txPower;
        double n = 2.0;

        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLon = Double.MAX_VALUE, maxLon = -Double.MAX_VALUE;
        for (HuntSession.Sample s : samples) {
            minLat = Math.min(minLat, s.lat);
            maxLat = Math.max(maxLat, s.lat);
            minLon = Math.min(minLon, s.lon);
            maxLon = Math.max(maxLon, s.lon);
        }
        // запас 25% + минимум ~20 м
        double dLat = Math.max(0.0002, maxLat - minLat);
        double dLon = Math.max(0.0002, maxLon - minLon);
        minLat -= dLat * 0.25;
        maxLat += dLat * 0.25;
        minLon -= dLon * 0.25;
        maxLon += dLon * 0.25;

        final int grid = 36;
        double bestLat = (minLat + maxLat) / 2;
        double bestLon = (minLon + maxLon) / 2;
        double bestError = Double.MAX_VALUE;
        for (int i = 0; i < grid; i++) {
            double lat = minLat + (maxLat - minLat) * i / (grid - 1);
            for (int j = 0; j < grid; j++) {
                double lon = minLon + (maxLon - minLon) * j / (grid - 1);
                double err = 0;
                for (HuntSession.Sample s : samples) {
                    double d = distanceMeters(lat, lon, s.lat, s.lon);
                    d = Math.max(0.3, d);
                    double predicted = tx - 10 * n * Math.log10(d);
                    double e = predicted - s.rssi;
                    err += e * e;
                }
                if (err < bestError) {
                    bestError = err;
                    bestLat = lat;
                    bestLon = lon;
                }
            }
        }
        double rms = Math.sqrt(bestError / samples.size());
        double radius = Math.max(2.0, Math.min(80.0, rms * 0.7 + 2.0));
        return new Estimate(bestLat, bestLon, rms, radius, samples.size());
    }

    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
