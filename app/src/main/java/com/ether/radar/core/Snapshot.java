package com.ether.radar.core;

import java.util.Collections;
import java.util.List;

/** Согласованный снимок состояния эфира для UI. */
public final class Snapshot {
    public final List<WifiNetwork> wifi;
    public final List<BleDevice> ble;
    public final List<CellTower> cells;
    public final List<Place> places;
    public final List<Event> events;
    public final Place place;
    public final GeoPoint location;
    public final boolean scanning;
    public final boolean recording;
    public final int trackPoints;
    public final double distanceMeters;
    public final long sessionStart;
    public final int wifiSeen;
    public final int bleSeen;
    public final int trackerAlerts;
    public final boolean beaconActive;
    public final String beaconMessage;
    public final int beaconMinutes;
    public final int pulseRate;
    public final int gnssVisible;
    public final int gnssUsed;
    public final boolean gnssFix;

    public Snapshot(List<WifiNetwork> wifi, List<BleDevice> ble, List<CellTower> cells,
                    List<Place> places, List<Event> events, Place place, GeoPoint location,
                    boolean scanning, boolean recording, int trackPoints, double distanceMeters,
                    long sessionStart, int wifiSeen, int bleSeen, int trackerAlerts,
                    boolean beaconActive, String beaconMessage, int beaconMinutes,
                    int pulseRate, int gnssVisible, int gnssUsed, boolean gnssFix) {
        this.wifi = Collections.unmodifiableList(wifi);
        this.ble = Collections.unmodifiableList(ble);
        this.cells = Collections.unmodifiableList(cells);
        this.places = Collections.unmodifiableList(places);
        this.events = Collections.unmodifiableList(events);
        this.place = place;
        this.location = location;
        this.scanning = scanning;
        this.recording = recording;
        this.trackPoints = trackPoints;
        this.distanceMeters = distanceMeters;
        this.sessionStart = sessionStart;
        this.wifiSeen = wifiSeen;
        this.bleSeen = bleSeen;
        this.trackerAlerts = trackerAlerts;
        this.beaconActive = beaconActive;
        this.beaconMessage = beaconMessage;
        this.beaconMinutes = beaconMinutes;
        this.pulseRate = pulseRate;
        this.gnssVisible = gnssVisible;
        this.gnssUsed = gnssUsed;
        this.gnssFix = gnssFix;
    }

    public int openWifi() {
        int n = 0;
        for (WifiNetwork w : wifi) if (w.isOpen()) n++;
        return n;
    }

    public int twinWifi() {
        int n = 0;
        for (WifiNetwork w : wifi) if (w.evilTwin) n++;
        return n;
    }

    public int trackers() {
        int n = 0;
        for (BleDevice d : ble) if (d.looksLikeTracker()) n++;
        return n;
    }

    public int followed() {
        int n = 0;
        for (BleDevice d : ble) if (d.followed) n++;
        return n;
    }
}
