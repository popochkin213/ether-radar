package com.ether.radar.core;

import java.util.Locale;

/** Устройство, которое можно показать на экране «КТО РЯДОМ». */
public final class NearbyItem {

    public static final String PHONE = "PHONE";
    public static final String APPLE = "APPLE";
    public static final String TABLET = "TABLET";
    public static final String AUDIO = "AUDIO";
    public static final String WEARABLE = "WEARABLE";
    public static final String TRACKER = "TRACKER";
    public static final String COMPUTER = "COMPUTER";
    public static final String TV = "TV";
    public static final String CAMERA = "CAMERA";
    public static final String CAR = "CAR";
    public static final String IOT = "IOT";
    public static final String ROUTER = "ROUTER";
    public static final String SERVER = "SERVER";
    public static final String PRINTER = "PRINTER";
    public static final String PERIPHERAL = "PERIPHERAL";
    public static final String BEACON = "BEACON";
    public static final String UNKNOWN = "UNKNOWN";

    public final String id;
    public final String name;
    public final String type;
    public final String vendor;
    public final String source;
    public final String address;
    public final String detail;
    public final int rssi;
    public final int txPower;
    public final boolean likely;

    public NearbyItem(String id, String name, String type, String vendor, String source,
                      String address, String detail, int rssi, int txPower, boolean likely) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.vendor = vendor;
        this.source = source;
        this.address = address;
        this.detail = detail;
        this.rssi = rssi;
        this.txPower = txPower;
        this.likely = likely;
    }

    public boolean isBle() {
        return "BLE".equals(source);
    }

    public String typeLabel() {
        switch (type) {
            case PHONE: return likely ? "ТЕЛЕФОН" : "ВОЗМОЖНО ТЕЛЕФОН";
            case APPLE: return "APPLE-УСТРОЙСТВО";
            case TABLET: return "ПЛАНШЕТ";
            case AUDIO: return "НАУШНИКИ / АУДИО";
            case WEARABLE: return "ЧАСЫ / БРАСЛЕТ";
            case TRACKER: return "МЕТКА";
            case COMPUTER: return "КОМПЬЮТЕР";
            case TV: return "ТВ / ПРИСТАВКА";
            case CAMERA: return "КАМЕРА";
            case CAR: return "АВТО";
            case IOT: return "УМНЫЙ ДОМ";
            case ROUTER: return "РОУТЕР";
            case SERVER: return "СЕРВЕР / NAS";
            case PRINTER: return "ПРИНТЕР";
            case PERIPHERAL: return "ПЕРИФЕРИЯ";
            case BEACON: return "МАЯК ЭФИРА";
            default: return "УСТРОЙСТВО";
        }
    }

    public String distanceLabel() {
        if (txPower <= -100) return "—";
        double m = Math.pow(10, (txPower - rssi) / 20.0);
        m = Math.max(0.2, Math.min(80, m));
        if (m < 10) return String.format(Locale.US, "~%.1f м", m);
        return String.format(Locale.US, "~%.0f м", m);
    }

    public String meta() {
        StringBuilder sb = new StringBuilder();
        if (!"—".equals(vendor)) sb.append(vendor);
        if (source != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(source);
        }
        String d = distanceLabel();
        if (!"—".equals(d)) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(d);
        }
        if (sb.length() > 0) sb.append(" · ");
        sb.append(rssi).append(" dBm");
        return sb.toString();
    }
}
