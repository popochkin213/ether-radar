package com.ether.radar.core;

/** Событие в логе эфира. */
public final class Event {
    public static final int INFO = 0;
    public static final int NEW = 1;
    public static final int WARN = 2;
    public static final int ALERT = 3;

    public final long ts;
    public final int kind;
    public final String text;

    public Event(long ts, int kind, String text) {
        this.ts = ts;
        this.kind = kind;
        this.text = text;
    }
}
