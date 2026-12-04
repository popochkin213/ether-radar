package com.ether.radar.core;

/** Точка сигнала, привязанная к GPS. */
public final class RfPoint {
    public final double lat;
    public final double lon;
    public final int rssi;
    public final int kind; // 0 Wi-Fi, 1 BLE, 2 сота
    public final String name;
    public final long ts;

    public RfPoint(double lat, double lon, int rssi, int kind, String name, long ts) {
        this.lat = lat;
        this.lon = lon;
        this.rssi = rssi;
        this.kind = kind;
        this.name = name;
        this.ts = ts;
    }

    public boolean hasGeo() {
        return lat != 0 || lon != 0;
    }

    public String kindLabel() {
        return kind == 0 ? "WI-FI" : kind == 1 ? "BLE" : "СОТА";
    }
}
