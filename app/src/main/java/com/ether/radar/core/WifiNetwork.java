package com.ether.radar.core;

/** Одна точка доступа Wi-Fi, какой её увидел телефон. */
public final class WifiNetwork {
    public final String bssid;
    public final String ssid;
    public final String capabilities;
    public final String security;
    public final String band;
    public final String vendor;
    public final int rssi;
    public final int frequency;
    public final int channel;
    public final int channelWidthMhz;
    public final boolean wps;
    public final long lastSeen;
    public boolean evilTwin;
    public int rssiSmooth;
    public int rssiDeviation;
    public int maxRssi;
    public int sightings;
    public long firstSeen;

    public WifiNetwork(String bssid, String ssid, String capabilities, String security,
                       String band, String vendor, int rssi, int frequency, int channel,
                       int channelWidthMhz, boolean wps, long lastSeen) {
        this.bssid = bssid;
        this.ssid = ssid;
        this.capabilities = capabilities;
        this.security = security;
        this.band = band;
        this.vendor = vendor;
        this.rssi = rssi;
        this.frequency = frequency;
        this.channel = channel;
        this.channelWidthMhz = channelWidthMhz;
        this.wps = wps;
        this.lastSeen = lastSeen;
        this.rssiSmooth = rssi;
        this.maxRssi = rssi;
        this.sightings = 1;
        this.firstSeen = lastSeen;
    }

    public int signal() {
        return rssiSmooth == 0 ? rssi : rssiSmooth;
    }

    public int quality() {
        int q = 100 - rssiDeviation * 8 - (sightings < 2 ? 25 : 0);
        return Math.max(0, Math.min(100, q));
    }

    public boolean isOpen() {
        return "OPEN".equals(security);
    }

    public String displaySsid() {
        if (ssid == null || ssid.trim().isEmpty() || "<unknown ssid>".equalsIgnoreCase(ssid)) {
            return "<СКРЫТА>";
        }
        return ssid;
    }

    public int risk() {
        int risk;
        switch (security) {
            case "OPEN":
            case "WEP":
                risk = 3;
                break;
            case "WPA":
                risk = 2;
                break;
            case "WPA2":
                risk = 1;
                break;
            default:
                risk = 0;
        }
        if (wps) risk = Math.min(3, risk + 1);
        if (evilTwin) risk = 3;
        return risk;
    }

    public String riskLabel() {
        switch (risk()) {
            case 3:
                return "ОПАСНО";
            case 2:
                return "РИСК";
            case 1:
                return "СРЕДНЕ";
            default:
                return "ЧИСТО";
        }
    }
}
