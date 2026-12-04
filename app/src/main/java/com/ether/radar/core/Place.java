package com.ether.radar.core;

/** Место, узнанное по отпечатку Wi-Fi-сетей. */
public final class Place {
    public final long id;
    public String name;
    public final String fingerprint;
    public final long created;
    public long lastSeen;
    public int visits;

    public Place(long id, String name, String fingerprint, long created, long lastSeen, int visits) {
        this.id = id;
        this.name = name;
        this.fingerprint = fingerprint;
        this.created = created;
        this.lastSeen = lastSeen;
        this.visits = visits;
    }
}
