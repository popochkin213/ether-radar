package com.ether.radar.core;

import java.util.Locale;

/**
 * Что можно честно сказать о камере по Wi-Fi-наблюдению.
 *
 * Видимость SSID доказывает, что радио камеры включено и она вещает.
 * Пишет ли она видео и отдаёт ли поток — по одному кадру не определить;
 * это проверяется только в своей сети через RTSP/HTTP.
 */
public final class CameraStatus {

    public static final String STATE_LIVE = "ВКЛЮЧЕНА · В ЭФИРЕ";
    public static final String STATE_RECENT = "БЫЛА В ЭФИРЕ";
    public static final String STATE_OFF = "НЕ ВИДНА СЕЙЧАС";
    public static final String RECORDING_UNKNOWN = "НЕ ОПРЕДЕЛЯЕТСЯ УДАЛЁННО";

    private CameraStatus() {
    }

    public static boolean isCamera(WifiNetwork n) {
        if (n == null) return false;
        if (NearbyItem.CAMERA.equals(NearbyBuilder.typeFromSsid(n.displaySsid()))) return true;
        String ssid = n.displaySsid().toLowerCase(Locale.ROOT);
        if (contains(ssid, "ipcam", "ip-cam", "ip_cam", "ip cam", "cctv", "nvr", "dvr",
                "doorbell", "видеоняня", "видеокамера", "видеодомофон", "ptz", "onvif",
                "v380", "yoosee", "icsee", "imou", "ezviz", "uniview", "annke", "swann",
                "lorex", "amcrest", "foscam", "wisenet", "mijia camera", "xiaomi camera",
                "cam-", "cam_", "cam.", " camera", "camera ")) {
            return true;
        }
        if (contains(ssid, "tapo", "reolink", "hikvision", "dahua", "arlo", "wyze",
                "eufy", "ring")) {
            return true;
        }
        return isCameraVendor(n.vendor);
    }

    public static boolean isCameraVendor(String vendor) {
        if (vendor == null) return false;
        String v = vendor.toLowerCase(Locale.ROOT);
        return contains(v, "hikvision", "dahua", "reolink", "axis", "vivotek", "hanwha",
                "uniview", "foscam", "amcrest", "ezviz", "imou", "arlo", "wyze", "eufy",
                "ring", "tapo", "swann", "lorex", "annke", "wisenet", "vacron");
    }

    /**Статус камеры в эфире по времени последнего кадра сканера. */
    public static String airState(WifiNetwork n, long now) {
        if (n == null) return STATE_OFF;
        long age = Math.max(0, now - n.lastSeen);
        if (age <= 15_000) return STATE_LIVE;
        if (age <= 60_000) return STATE_RECENT + " · " + (age / 1000) + " С НАЗАД";
        return STATE_OFF;
    }

    /** Подробная строка для карточки: что именно доказано. */
    public static String airLine(WifiNetwork n, long now) {
        if (n == null) return "НЕТ ДАННЫХ";
        long age = Math.max(0, now - n.lastSeen);
        if (age <= 15_000) {
            return "ДА · ВЕЩАЕТ WI-FI ПРЯМО СЕЙЧАС";
        }
        if (age <= 60_000) {
            return "БЫЛА В ЭФИРЕ " + (age / 1000) + " С НАЗАД";
        }
        return "СЕЙЧАС НЕ ВИДНА (ПОСЛЕДНИЙ РАЗ " + (age / 60_000) + " МИН НАЗАД)";
    }

    public static String kind(WifiNetwork n) {
        if (n == null) return "КАМЕРА";
        String s = n.displaySsid().toLowerCase(Locale.ROOT);
        if (contains(s, "doorbell", "звонок", "домофон")) return "ВИДЕОДОМОФОН";
        if (contains(s, "baby", "няня", "nanny")) return "ВИДЕОНЯНЯ";
        if (contains(s, "nvr", "dvr", "регистратор", "recorder")) return "NVR / РЕГИСТРАТОР";
        if (contains(s, "ptz", "поворот")) return "PTZ-КАМЕРА";
        if (contains(s, "cctv", "видеонаблюдение")) return "КАМЕРА НАБЛЮДЕНИЯ";
        return "IP-КАМЕРА";
    }

    public static String recordingState() {
        return RECORDING_UNKNOWN;
    }

    public static String meaning() {
        return "Видимость SSID доказывает: радио камеры включено. "
                + "Пишет ли она видео и отдаёт ли поток — по эфиру не определить. "
                + "Отклик RTSP/HTTP проверяется только в СВОЕЙ сети.";
    }

    public static String connectedNote(String currentSsid, String cameraSsid) {
        if (currentSsid == null || cameraSsid == null) {
            return "Отклик проверяется только из сети камеры.";
        }
        String a = currentSsid.replace("\"", "").trim();
        String b = cameraSsid.replace("\"", "").trim();
        if (!a.isEmpty() && a.equalsIgnoreCase(b)) {
            return "Ты подключён к этой камере. Можно проверить RTSP/HTTP-отклик.";
        }
        return "Ты в другой сети. Отклик этой камеры отсюда не проверить.";
    }

    private static boolean contains(String haystack, String... needles) {
        if (haystack == null) return false;
        for (String needle : needles) {
            if (haystack.contains(needle)) return true;
        }
        return false;
    }
}
