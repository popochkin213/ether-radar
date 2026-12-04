package com.ether.radar.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Превращает сырые Wi-Fi/BLE-наблюдения в «кто рядом».
 * Имена — только то, что устройство само рекламирует. Никаких IMEI/номеров.
 */
public final class NearbyBuilder {

    private NearbyBuilder() {
    }

    public static List<NearbyItem> build(Snapshot s) {
        Map<String, NearbyItem> map = new LinkedHashMap<>();
        if (s != null) {
            for (BleDevice d : s.ble) {
                NearbyItem item = fromBle(d);
                if (item != null) map.put(item.id, item);
            }
            for (WifiNetwork n : s.wifi) {
                NearbyItem item = fromWifi(n);
                if (item != null) map.put(item.id, item);
            }
        }
        List<NearbyItem> out = new ArrayList<>(map.values());
        Collections.sort(out, new Comparator<NearbyItem>() {
            @Override
            public int compare(NearbyItem a, NearbyItem b) {
                int pa = priority(a.type);
                int pb = priority(b.type);
                if (pa != pb) return Integer.compare(pa, pb);
                return Integer.compare(b.rssi, a.rssi);
            }
        });
        return out;
    }

    private static int priority(String type) {
        switch (type) {
            case NearbyItem.PHONE: return 0;
            case NearbyItem.APPLE: return 1;
            case NearbyItem.TABLET: return 2;
            case NearbyItem.AUDIO: return 2;
            case NearbyItem.WEARABLE: return 3;
            case NearbyItem.COMPUTER: return 4;
            case NearbyItem.TV: return 5;
            case NearbyItem.CAMERA: return 6;
            case NearbyItem.CAR: return 7;
            case NearbyItem.IOT: return 8;
            case NearbyItem.PRINTER: return 9;
            case NearbyItem.PERIPHERAL: return 10;
            case NearbyItem.ROUTER: return 11;
            case NearbyItem.SERVER: return 12;
            case NearbyItem.TRACKER: return 13;
            case NearbyItem.BEACON: return 14;
            default: return 15;
        }
    }

    public static NearbyItem fromBle(BleDevice d) {
        if (d == null) return null;
        if (d.beaconMessage != null) {
            return new NearbyItem("ble:" + d.address, "МАЯК ЭФИРА", NearbyItem.BEACON,
                    d.vendor, "BLE", d.address, "«" + d.beaconMessage + "»",
                    d.signal(), d.txPower, true);
        }
        if (d.trackerKind != null) {
            return new NearbyItem("ble:" + d.address, d.trackerKind, NearbyItem.TRACKER,
                    d.vendor, "BLE", d.address,
                    d.followed && d.followReason != null ? d.followReason : "похоже на метку",
                    d.signal(), d.txPower, true);
        }
        String name = d.displayName();
        if (d.appleHint != null && d.trackerKind == null && d.beaconMessage == null) {
            if ("AIRPODS".equals(d.appleHint)) {
                return new NearbyItem("ble:" + d.address, "AIRPODS", NearbyItem.AUDIO,
                        "Apple", "BLE", d.address, "Apple audio", d.signal(), d.txPower, true);
            }
            if ("AIRDROP".equals(d.appleHint)) {
                return new NearbyItem("ble:" + d.address, "APPLE AIRDROP", NearbyItem.COMPUTER,
                        "Apple", "BLE", d.address, "AirDrop", d.signal(), d.txPower, false);
            }
            if ("APPLE NEARBY".equals(d.appleHint)) {
                return new NearbyItem("ble:" + d.address, "APPLE-УСТРОЙСТВО",
                        NearbyItem.APPLE, "Apple", "BLE", d.address,
                        "Nearby Info · iPhone/iPad/Watch/Mac", d.signal(), d.txPower, false);
            }
        }
        String type = typeFromName(name);
        if (type == null) {
            if (isPhoneVendor(d.vendor) && d.rssi > -100) {
                return new NearbyItem("ble:" + d.address, d.vendor + "-УСТРОЙСТВО",
                        NearbyItem.PHONE, d.vendor, "BLE", d.address,
                        "имя не рекламируется", d.signal(), d.txPower, false);
            }
            String mf = d.manufacturerList == null ? "" : d.manufacturerList.toLowerCase(Locale.ROOT);
            if (mf.contains("apple")) {
                return new NearbyItem("ble:" + d.address, "APPLE-УСТРОЙСТВО",
                        NearbyItem.APPLE, "Apple", "BLE", d.address,
                        "Apple BLE", d.signal(), d.txPower, false);
            }
            if (contains(mf, "microsoft", "logitech", "razer", "keychron", "dell", "hp")) {
                return new NearbyItem("ble:" + d.address, "ПЕРИФЕРИЯ · " + d.manufacturerList,
                        NearbyItem.PERIPHERAL, d.vendor, "BLE", d.address,
                        "мышь/клавиатура/гарнитура", d.signal(), d.txPower, false);
            }
            if ("—".equals(d.vendor)) return null;
            type = NearbyItem.UNKNOWN;
            name = d.vendor + "-УСТРОЙСТВО";
        }
        return new NearbyItem("ble:" + d.address, name, type, d.vendor, "BLE",
                d.address, "BLE-имя", d.signal(), d.txPower, true);
    }

    public static boolean isPhoneLikely(BleDevice d) {
        if (d == null || d.trackerKind != null || d.beaconMessage != null) return false;
        if (NearbyItem.PHONE.equals(typeFromName(d.displayName()))) return true;
        return isPhoneVendor(d.vendor) && d.rssi > -100;
    }

    private static boolean isPhoneVendor(String vendor) {
        if (vendor == null) return false;
        String v = vendor.toLowerCase(Locale.ROOT);
        return v.contains("apple") || v.contains("samsung") || v.contains("xiaomi")
                || v.contains("huawei") || v.contains("google") || v.contains("oneplus")
                || v.contains("oppo") || v.contains("vivo") || v.contains("realme")
                || v.contains("motorola") || v.contains("sony") || v.contains("honor")
                || v.contains("nokia");
    }

    public static NearbyItem fromWifi(WifiNetwork n) {
        if (n == null) return null;
        String ssid = n.displaySsid();
        if (ssid == null || ssid.startsWith("<")) return null;
        String type = typeFromSsid(ssid);
        if (type == null) {
            if (!isHotspotLike(n)) return null;
            return new NearbyItem("wifi:" + n.bssid, ssid, NearbyItem.PHONE,
                    n.vendor, "WI-FI", n.bssid,
                    "возможно хотспот / мобильный интернет", n.signal(), -127, false);
        }
        return new NearbyItem("wifi:" + n.bssid, ssid, type, n.vendor, "WI-FI",
                n.bssid, "SSID ХОТСПОТА", n.signal(), -127, true);
    }

    /**
     * Возможная точка доступа телефона: случайный BSSID, телефонный вендор,
     * ключевые слова хотспота. Обычные роутеры отбрасываем.
     * Мобильный интернет без точки доступа из эфира не виден.
     */
    public static boolean isHotspotLike(WifiNetwork n) {
        if (n == null) return false;
        String ssid = n.displaySsid();
        if (ssid == null || ssid.startsWith("<")) return false;
        String type = typeFromSsid(ssid);
        if (type != null) {
            return NearbyItem.PHONE.equals(type) || NearbyItem.TABLET.equals(type);
        }
        String s = ssid.toLowerCase(Locale.ROOT);
        if (s.startsWith("direct-")) return false;
        if (isRouterSsid(s)) return false;
        if (VendorDb.isRandomMac(n.bssid)) return true;
        if (isPhoneVendor(n.vendor)) return true;
        return contains(s, "hotspot", "tether", "mifi", "pocket wifi", "androidap",
                "4g", "lte", "5g", "personal hotspot", "mobile ap");
    }

    private static boolean isRouterSsid(String s) {
        return contains(s, "tp-link", "tp link", "tplink", "mikrotik", "keenetic",
                "netgear", "d-link", "dlink", "tenda", "zyxel", "ubiquiti", "unifi",
                "mercusys", "totolink", "router", "rt-", "rt_", "starlink",
                "dom.ru", "beeline", "megafon", "mts_", "tele2", "rostelecom",
                "asus", "linksys", "xiaomi_router", "redmi_router");
    }

    /** @return тип или null, если это не телефон/гаджет, а обычный роутер. */
    public static String typeFromName(String rawName) {
        if (rawName == null) return null;
        String n = rawName.toLowerCase(Locale.ROOT);
        if (n.isEmpty() || "без имени".equals(n)) return null;

        if (contains(n, "airpods", "buds", "headphone", "headset", "earbud", "speaker",
                "soundbar", "homepod", "sonos", "jbl", "bose", "beats", "marshall",
                "boombox", "echo dot", "echo show", "freebuds", "wh-1000", "wf-100",
                "quietcomfort", "soundcore", "anker")) {
            return NearbyItem.AUDIO;
        }
        if (contains(n, "watch", "band", "fitbit", "garmin", "amazfit", "mi band",
                "whoop", "oura")) {
            return NearbyItem.WEARABLE;
        }
        if (contains(n, "macbook", "laptop", "thinkpad", "surface", "windows", "imac")) {
            return NearbyItem.COMPUTER;
        }
        if (contains(n, "bravia", "webos", "chromecast", "fire tv", "roku", "apple tv",
                "nvidia shield", "mi box", "android tv", "smart tv", "samsung tv", "lg tv")) {
            return NearbyItem.TV;
        }
        if (contains(n, "camera", "cam ", "gopro", "dji", "insta360", "reolink",
                "hikvision", "dahua", "arlo", "wyze", "eufy", "tapo", "ring",
                "ipcam", "ip-cam", "ip_cam", "cctv", "nvr", "dvr", "doorbell",
                "v380", "yoosee", "icsee", "imou", "ezviz", "uniview", "annke",
                "swann", "lorex", "amcrest", "foscam", "wisenet", "ptz", "onvif")) {
            return NearbyItem.CAMERA;
        }
        if (contains(n, "bmw", "audi", "tesla", "mercedes", "toyota", "volvo", "kia",
                "hyundai", "ford", "obd", "elm327", "carplay", "android auto")) {
            return NearbyItem.CAR;
        }
        if (contains(n, "server", "nas", "homeassistant", "home assistant", "ubuntu",
                "linux", "docker", "proxmox", "unraid", "synology", "qnap", "truenas",
                "nextcloud", "portainer")) {
            return NearbyItem.SERVER;
        }
        if (contains(n, "router", "gateway", "openwrt", "dd-wrt", "tp-link", "mikrotik",
                "keenetic", "netgear", "tenda", "zyxel", "ubiquiti", "unifi", "rt-")) {
            return NearbyItem.ROUTER;
        }
        if (contains(n, "printer", "laserjet", "canon", "epson", "brother", "hp ")) {
            return NearbyItem.PRINTER;
        }
        if (contains(n, "mouse", "keyboard", "peripheral", "mx master", "logitech")) {
            return NearbyItem.PERIPHERAL;
        }
        if (contains(n, "pc", "desktop", "laptop", "thinkpad", "macbook", "windows",
                "surface", "imac", "computer")) {
            return NearbyItem.COMPUTER;
        }
        if (contains(n, "light", "lamp", "bulb", "plug", "socket", "sensor", "thermostat",
                "aqara", "tuya", "shelly", "switchbot", "roomba")) {
            return NearbyItem.IOT;
        }
        if (contains(n, "ipad", "tablet", "tab s", "tab a")) {
            return NearbyItem.TABLET;
        }
        if (contains(n, "iphone", "androidap", "galaxy", "pixel", "redmi", "poco",
                "xiaomi", "huawei", "honor", "oneplus", "realme", "oppo", "vivo",
                "moto", "xperia", "nothing phone", "smartphone", "phone", "meizu",
                "samsung", "google")) {
            return NearbyItem.PHONE;
        }
        return null;
    }

    /** SSID-паттерны. Обычные роутеры (TP-Link, MikroTik, Keenetic...) не трогаем. */
    public static String typeFromSsid(String raw) {
        if (raw == null) return null;
        String n = raw.toLowerCase(Locale.ROOT);
        if (n.isEmpty() || n.startsWith("<")) return null;

        if (contains(n, "iphone", "androidap", "galaxy", "pixel", "redmi", "poco",
                "xiaomi", "huawei", "honor", "oneplus", "realme", "oppo", "vivo",
                "moto", "xperia", "nothing", "meizu", "personal hotspot", "android hotspot")) {
            return NearbyItem.PHONE;
        }
        if (n.contains("ipad")) return NearbyItem.TABLET;
        if (contains(n, "airpods", "buds", "speaker", "soundbar", "homepod", "sonos",
                "jbl", "bose", "beats")) {
            return NearbyItem.AUDIO;
        }
        if (contains(n, "watch", "band", "fitbit", "garmin", "amazfit")) {
            return NearbyItem.WEARABLE;
        }
        if (contains(n, "chromecast", "fire tv", "roku", "apple tv", "android tv",
                "smart tv", "bravia", "webos", "mi box")) {
            return NearbyItem.TV;
        }
        if (contains(n, "camera", "gopro", "dji", "reolink", "hikvision", "dahua",
                "arlo", "wyze", "tapo", "eufy", "ring", "ipcam", "ip-cam", "ip_cam",
                "cctv", "nvr", "dvr", "doorbell", "v380", "yoosee", "icsee", "imou",
                "ezviz", "uniview", "annke", "swann", "lorex", "amcrest", "foscam",
                "wisenet", "ptz", "onvif")) {
            return NearbyItem.CAMERA;
        }
        if (contains(n, "printer", "canon", "epson", "brother", "hp-")) {
            return NearbyItem.PRINTER;
        }
        if (contains(n, "server", "nas", "synology", "qnap", "truenas", "unraid",
                "homeassistant", "home assistant", "proxmox", "nextcloud")) {
            return NearbyItem.SERVER;
        }
        if (contains(n, "router", "gateway", "tp-link", "tplink", "mikrotik", "keenetic",
                "netgear", "d-link", "dlink", "tenda", "zyxel", "ubiquiti", "unifi",
                "asus", "openwrt", "dd-wrt", "mercusys", "totolink")) {
            return NearbyItem.ROUTER;
        }
        if (contains(n, "pc", "desktop", "laptop", "thinkpad", "macbook", "windows",
                "surface", "imac", "computer")) {
            return NearbyItem.COMPUTER;
        }
        if (contains(n, "tesla", "bmw", "audi", "mercedes", "volvo", "carplay")) {
            return NearbyItem.CAR;
        }
        if (n.startsWith("direct-")) {
            if (contains(n, "iphone", "galaxy", "pixel", "redmi", "xiaomi", "huawei",
                    "honor", "oneplus", "oppo", "vivo", "moto")) {
                return NearbyItem.PHONE;
            }
            if (contains(n, "tv", "roku", "chromecast")) return NearbyItem.TV;
            if (contains(n, "printer", "canon", "epson", "brother")) return NearbyItem.IOT;
        }
        return null;
    }

    public static int count(List<NearbyItem> items, String type) {
        int n = 0;
        for (NearbyItem i : items) if (type.equals(i.type)) n++;
        return n;
    }

    public static String summary(List<NearbyItem> items) {
        int phones = count(items, NearbyItem.PHONE);
        int audio = count(items, NearbyItem.AUDIO);
        int wear = count(items, NearbyItem.WEARABLE);
        int cams = count(items, NearbyItem.CAMERA);
        int trackers = count(items, NearbyItem.TRACKER);
        int beacons = count(items, NearbyItem.BEACON);
        if (phones + audio + wear + cams + trackers + beacons == 0) {
            return "ПОКА НИКОГО НЕ РАСПОЗНАЛ · СКАНИРУЮ";
        }
        List<String> parts = new ArrayList<>();
        if (phones > 0) parts.add(plural(phones, "ТЕЛЕФОН", "ТЕЛЕФОНА", "ТЕЛЕФОНОВ"));
        if (audio > 0) parts.add(plural(audio, "НАУШНИК", "НАУШНИКА", "НАУШНИКОВ"));
        if (wear > 0) parts.add(plural(wear, "ЧАСЫ", "ЧАСОВ", "ЧАСОВ"));
        if (cams > 0) parts.add(plural(cams, "КАМЕРА", "КАМЕРЫ", "КАМЕР"));
        if (trackers > 0) parts.add(plural(trackers, "МЕТКА", "МЕТКИ", "МЕТОК"));
        if (beacons > 0) parts.add(plural(beacons, "МАЯК", "МАЯКА", "МАЯКОВ"));
        StringBuilder sb = new StringBuilder();
        int max = Math.min(3, parts.size());
        for (int i = 0; i < max; i++) {
            if (i > 0) sb.append(" · ");
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    public static String phoneLabel(int phones) {
        return plural(phones, "ТЕЛЕФОН РЯДОМ", "ТЕЛЕФОНА РЯДОМ", "ТЕЛЕФОНОВ РЯДОМ");
    }

    public static String shortType(String type) {
        if (type == null) return "?";
        switch (type) {
            case NearbyItem.PHONE: return "ТЕЛ";
            case NearbyItem.APPLE: return "APPLE";
            case NearbyItem.TABLET: return "ПЛАНШЕТ";
            case NearbyItem.AUDIO: return "АУДИО";
            case NearbyItem.WEARABLE: return "ЧАСЫ";
            case NearbyItem.COMPUTER: return "ПК";
            case NearbyItem.TV: return "ТВ";
            case NearbyItem.CAMERA: return "КАМЕРА";
            case NearbyItem.CAR: return "АВТО";
            case NearbyItem.IOT: return "IoT";
            case NearbyItem.ROUTER: return "РОУТЕР";
            case NearbyItem.SERVER: return "СЕРВЕР";
            case NearbyItem.PRINTER: return "ПРИНТЕР";
            case NearbyItem.PERIPHERAL: return "ПЕРИФЕРИЯ";
            case NearbyItem.TRACKER: return "МЕТКА";
            case NearbyItem.BEACON: return "МАЯК";
            default: return "?";
        }
    }

    public static String phoneWord(int phones) {
        String full = phoneLabel(phones);
        int space = full.indexOf(' ');
        return space < 0 ? full : full.substring(space + 1);
    }

    public static String plural(int n, String one, String few, String many) {
        int mod10 = n % 10;
        int mod100 = n % 100;
        if (mod10 == 1 && mod100 != 11) return n + " " + one;
        if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return n + " " + few;
        return n + " " + many;
    }

    private static boolean contains(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }
}
