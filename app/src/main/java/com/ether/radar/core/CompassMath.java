package com.ether.radar.core;

import java.util.Locale;

/** Ориентация телефона: экран, камера, сглаживание и кардиналы. */
public final class CompassMath {

    private CompassMath() {
    }

    /**
     * Азимут верхнего края экрана (+Y устройства) в мировых координатах.
     * R — матрица 9 элементов из SensorManager.getRotationMatrixFromVector.
     * 0° = север, 90° = восток.
     */
    public static float screenAzimuth(float[] r) {
        if (r == null || r.length < 9) return -1;
        float east = r[1];
        float north = r[4];
        return azimuth(east, north);
    }

    /**
     * Направление задней камеры (-Z устройства), спроецированное на горизонт.
     * Если телефон лежит плашмя (камера смотрит вниз), вернёт -1.
     */
    public static float cameraAzimuth(float[] r) {
        if (r == null || r.length < 9) return -1;
        float east = -r[2];
        float north = -r[5];
        if (Math.abs(east) + Math.abs(north) < 0.12f) return -1;
        return azimuth(east, north);
    }

    public static float azimuth(float east, float north) {
        if (Math.abs(east) + Math.abs(north) < 0.0000001f) return 0;
        float deg = (float) Math.toDegrees(Math.atan2(east, north));
        if (deg < 0) deg += 360;
        return deg;
    }

    /** Круглое сглаживание без скачка 359°→1°. */
    /** Направление от точки A к точке B: 0° север, 90° восток. */
    public static float bearingTo(double lat1, double lon1, double lat2, double lon2) {
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double dLon = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dLon) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2)
                - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLon);
        return azimuth((float) y, (float) x);
    }

    /** Угол цели относительно направления телефона: -180..180. */
    public static float relativeBearing(float targetBearing, float heading) {
        return ((targetBearing - heading + 540f) % 360f) - 180f;
    }

    public static float smoothAngle(float previous, float next, float alpha) {
        if (previous < 0) return next;
        if (next < 0) return previous;
        float delta = ((next - previous + 540f) % 360f) - 180f;
        float out = (previous + alpha * delta + 360f) % 360f;
        return out;
    }

    public static String cardinal(float deg) {
        if (deg < 0) return "—";
        String[] dirs = {"С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ"};
        int i = Math.round(deg / 45f) % 8;
        return dirs[i];
    }

    public static String format(float deg) {
        if (deg < 0) return "—";
        return String.format(Locale.US, "%03d° %s", Math.round(deg), cardinal(deg));
    }

    public static String accuracy(int sensorAccuracy) {
        switch (sensorAccuracy) {
            case android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_HIGH:
                return "ВЫСОКАЯ";
            case android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM:
                return "СРЕДНЯЯ · КАЛИБРУЙ 8";
            case android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_LOW:
                return "НИЗКАЯ · КАЛИБРУЙ 8";
            default:
                return "НЕТ ДАННЫХ";
        }
    }
}
