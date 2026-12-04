package com.ether.radar.core;

/** Точка GPS-трека. */
public final class GeoPoint {
    public final double lat;
    public final double lon;
    public final double alt;
    public final float accuracy;
    public final float speed;
    public final long ts;

    public GeoPoint(double lat, double lon, double alt, float accuracy, float speed, long ts) {
        this.lat = lat;
        this.lon = lon;
        this.alt = alt;
        this.accuracy = accuracy;
        this.speed = speed;
        this.ts = ts;
    }
}
