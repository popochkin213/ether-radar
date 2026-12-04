package com.ether.radar.core;

/**
 * Математика AR-режима «Призрак».
 *
 * Одна антенна не даёт направление на цель, поэтому в AR рисуется не точка,
 * а КОЛЬЦО вероятности: цель где-то на окружности рассчитанного радиуса.
 * Проекция кольца на экран камеры — честная геометрия, без ARCore.
 */
public final class GhostMath {

    /** Типичная мощность BLE-передатчика на 1 м, если устройство её не указало. */
    public static final int DEFAULT_BLE_TX = -59;
    /** Типичная мощность Wi-Fi-точки на 1 м. */
    public static final int DEFAULT_WIFI_TX = -45;

    private GhostMath() {
    }

    /** Оценка дистанции по RSSI (log-distance, n = 2). */
    public static float distanceMeters(int rssi, int txPower) {
        int tx = txPower <= -100 ? DEFAULT_BLE_TX : txPower;
        double meters = Math.pow(10, (tx - rssi) / 20.0);
        return (float) Math.max(0.4, Math.min(60.0, meters));
    }

    /** Радиус неуверенности: RSSI сильно врёт, честно показываем разброс. */
    public static float uncertaintyMeters(float distance) {
        return Math.max(1.0f, Math.min(25.0f, distance * 0.4f + 0.8f));
    }

    /** 0..95 — насколько данным можно верить (сила сигнала + число засечек). */
    public static int confidence(int rssi, int sightings) {
        int base = 20 + Math.max(0, Math.min(55, (rssi + 100) * 3 / 2));
        base += Math.max(0, Math.min(20, sightings * 3));
        return Math.max(5, Math.min(95, base));
    }

    /** Угол цели относительно направления камеры: -180..180. */
    public static float relativeBearing(float targetAzimuth, float cameraAzimuth) {
        return ((targetAzimuth - cameraAzimuth + 540f) % 360f) - 180f;
    }

    /**
     * X-координата точки с относительным азимутом.
     * FOV — горизонтальный угол обзора камеры в портретной ориентации.
     */
    public static float screenX(float relativeBearingDeg, float fovHDeg, float widthPx) {
        double half = Math.tan(Math.toRadians(Math.max(10f, fovHDeg) / 2.0));
        double t = Math.tan(Math.toRadians(relativeBearingDeg));
        return (float) (widthPx / 2.0 + t / half * widthPx / 2.0);
    }

    /** Линия горизонта при наклоне камеры: pitch > 0 — камера смотрит вверх. */
    public static float horizonY(float pitchDeg, float fovVDeg, float heightPx) {
        double half = Math.tan(Math.toRadians(Math.max(10f, fovVDeg) / 2.0));
        double t = Math.tan(Math.toRadians(pitchDeg));
        return (float) (heightPx / 2.0 + t / half * heightPx / 2.0);
    }

    /**
     * Y-координата точки на полу.
     *
     * @param depressionDeg насколько точка ниже горизонта (положительно вниз)
     * @param pitchDeg      наклон камеры (положительно вверх)
     */
    public static float screenY(float depressionDeg, float pitchDeg,
                                float fovVDeg, float heightPx) {
        double half = Math.tan(Math.toRadians(Math.max(10f, fovVDeg) / 2.0));
        double angle = Math.toRadians(depressionDeg + pitchDeg);
        return (float) (heightPx / 2.0 + Math.tan(angle) / half * heightPx / 2.0);
    }

    /** Угол ниже горизонта для точки на полу на расстоянии meters. */
    public static float depressionDeg(float meters, float eyeHeightMeters) {
        return (float) Math.toDegrees(Math.atan2(eyeHeightMeters, Math.max(0.3f, meters)));
    }

    /**
     * Y-точки кольца радиуса radiusMeters в направлении relBearingDeg.
     * Края кольца уходят вниз: их глубина вдоль камеры меньше.
     */
    public static float ringY(float radiusMeters, float relBearingDeg, float eyeHeightMeters,
                              float pitchDeg, float fovVDeg, float heightPx) {
        double depth = Math.max(0.25, radiusMeters * Math.cos(Math.toRadians(relBearingDeg)));
        float depression = (float) Math.toDegrees(Math.atan2(eyeHeightMeters, depth));
        return screenY(depression, pitchDeg, fovVDeg, heightPx);
    }

    /** Помещается ли азимут в кадр (с запасом). */
    public static boolean inView(float relativeBearingDeg, float fovHDeg) {
        return Math.abs(relativeBearingDeg) <= Math.max(10f, fovHDeg) / 2f + 8f;
    }

    /** Короткая подпись дистанции. */
    public static String distanceLabel(float meters) {
        if (meters < 10) return String.format(java.util.Locale.US, "~%.1f м", meters);
        return String.format(java.util.Locale.US, "~%.0f м", meters);
    }
}
