package com.ether.radar.core;

/**
 * Частоты, каналы и ширина канала.
 * Числа ширины совпадают с ScanResult.CHANNEL_WIDTH_* (0..4),
 * но класс не зависит от Android и тестируется обычным JUnit.
 */
public final class ChannelMath {

    public static final int WIDTH_UNKNOWN = -1;
    public static final int WIDTH_20 = 0;
    public static final int WIDTH_40 = 1;
    public static final int WIDTH_80 = 2;
    public static final int WIDTH_160 = 3;
    public static final int WIDTH_80_PLUS_80 = 4;

    private ChannelMath() {
    }

    public static int channelFromFrequency(int frequencyMhz) {
        if (frequencyMhz == 2484) return 14;
        if (frequencyMhz >= 2407 && frequencyMhz <= 2472) {
            return (frequencyMhz - 2412) / 5 + 1;
        }
        if (frequencyMhz >= 5000 && frequencyMhz < 5925) {
            return (frequencyMhz - 5000) / 5;
        }
        if (frequencyMhz >= 5955 && frequencyMhz <= 7115) {
            return (frequencyMhz - 5950) / 5;
        }
        return 0;
    }

    public static String bandFromFrequency(int frequencyMhz) {
        if (frequencyMhz >= 2400 && frequencyMhz < 2500) return "2.4 ГГц";
        if (frequencyMhz >= 4900 && frequencyMhz < 5925) return "5 ГГц";
        if (frequencyMhz >= 5925) return "6 ГГц";
        return "?";
    }

    public static boolean is24(int frequencyMhz) {
        return frequencyMhz >= 2400 && frequencyMhz < 2500;
    }

    public static boolean is5(int frequencyMhz) {
        return frequencyMhz >= 4900 && frequencyMhz < 5925;
    }

    public static boolean is6(int frequencyMhz) {
        return frequencyMhz >= 5925;
    }

    public static int widthMhz(int scanResultChannelWidth) {
        switch (scanResultChannelWidth) {
            case WIDTH_20:
                return 20;
            case WIDTH_40:
                return 40;
            case WIDTH_80:
                return 80;
            case WIDTH_160:
                return 160;
            case WIDTH_80_PLUS_80:
                return 160;
            default:
                return 0;
        }
    }

    public static int channelWidthConstant(int scanResultChannelWidth) {
        return scanResultChannelWidth;
    }
}
