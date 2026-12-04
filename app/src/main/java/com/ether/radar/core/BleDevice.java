package com.ether.radar.core;

/** Bluetooth LE устройство, пойманное сканером. */
public final class BleDevice {
    public final String address;
    public final String name;
    public final String vendor;
    public final String trackerKind;
    public String beaconMessage;
    public final int rssi;
    public final int txPower;
    public final boolean connectable;
    public final boolean randomAddress;
    public final int serviceCount;
    public final long lastSeen;

    public boolean followed;
    public String followReason;
    public int rssiSmooth;
    public int rssiDeviation;
    public int maxRssi;
    public int sightings;
    public long firstSeen;
    public long lastCountedAt;
    public String serviceList = "—";
    public String manufacturerList = "—";
    public String appleHint;

    public BleDevice(String address, String name, String vendor, String trackerKind,
                     String beaconMessage, int rssi, int txPower, boolean connectable,
                     boolean randomAddress, int serviceCount, long lastSeen) {
        this.address = address;
        this.name = name;
        this.vendor = vendor;
        this.trackerKind = trackerKind;
        this.beaconMessage = beaconMessage;
        this.rssi = rssi;
        this.txPower = txPower;
        this.connectable = connectable;
        this.randomAddress = randomAddress;
        this.serviceCount = serviceCount;
        this.lastSeen = lastSeen;
        this.rssiSmooth = rssi;
        this.maxRssi = rssi;
        this.sightings = 1;
        this.firstSeen = lastSeen;
        this.lastCountedAt = lastSeen;
    }

    public int signal() {
        return rssiSmooth == 0 ? rssi : rssiSmooth;
    }

    public int quality() {
        int q = 100 - rssiDeviation * 8 - (sightings < 2 ? 25 : 0);
        return Math.max(0, Math.min(100, q));
    }

    public String displayName() {
        if (name == null || name.trim().isEmpty()) return "БЕЗ ИМЕНИ";
        return name;
    }

    public boolean looksLikeTracker() {
        return trackerKind != null;
    }

    public boolean isBeacon() {
        return beaconMessage != null;
    }
}
