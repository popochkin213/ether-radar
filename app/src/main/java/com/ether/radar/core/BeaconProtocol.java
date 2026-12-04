package com.ether.radar.core;

import java.nio.charset.StandardCharsets;

/**
 * Маяк ЭФИРА. Короткие сообщения — одним пакетом (0xE1), длинные — кусками
 * по 16 байт (0xE2), потому что BLE-реклама физически ограничена 31 байтом.
 */
public final class BeaconProtocol {

    public static final int COMPANY_ID = 0xFFFF;
    public static final byte MAGIC = (byte) 0xE1;
    public static final byte MAGIC_CHUNK = (byte) 0xE2;
    public static final byte MAGIC_REPLY = (byte) 0xE4;
    public static final int MAX_BYTES = 160;
    public static final int LEGACY_MAX = 20;
    public static final int CHUNK = 16;
    public static final int REPLY_MAX = 18;

    private BeaconProtocol() {
    }

    /** Короткий пакет; для длинного текста вернёт null. */
    public static byte[] encode(String message) {
        String clean = sanitize(message);
        if (clean.isEmpty()) return null;
        byte[] text = clean.getBytes(StandardCharsets.UTF_8);
        if (text.length > LEGACY_MAX) return null;
        byte[] out = new byte[2 + text.length];
        out[0] = MAGIC;
        out[1] = (byte) text.length;
        System.arraycopy(text, 0, out, 2, text.length);
        return out;
    }

    public static String decode(byte[] data) {
        if (data == null || data.length < 2 || data[0] != MAGIC) return null;
        int len = data[1] & 0xFF;
        if (len <= 0 || len > LEGACY_MAX || len > data.length - 2) return null;
        try {
            String s = new String(data, 2, len, StandardCharsets.UTF_8).trim();
            return s.isEmpty() ? null : s;
        } catch (Exception e) {
            return null;
        }
    }

    /** Куски для длинного сообщения: [0xE2][id][seq][total][8..23]. */
    public static java.util.List<byte[]> encodeChunks(String message) {
        String clean = sanitize(message);
        if (clean.isEmpty()) return null;
        byte[] text = clean.getBytes(StandardCharsets.UTF_8);
        int total = (text.length + CHUNK - 1) / CHUNK;
        if (total > 32) return null;
        int id = (int) (System.currentTimeMillis() & 0xFF) ^ clean.hashCode();
        java.util.List<byte[]> out = new java.util.ArrayList<>();
        for (int seq = 0; seq < total; seq++) {
            int start = seq * CHUNK;
            int len = Math.min(CHUNK, text.length - start);
            byte[] p = new byte[4 + len];
            p[0] = MAGIC_CHUNK;
            p[1] = (byte) id;
            p[2] = (byte) seq;
            p[3] = (byte) total;
            System.arraycopy(text, start, p, 4, len);
            out.add(p);
        }
        return out;
    }

    public static byte[] encodeReply(String message) {
        String clean = sanitize(message);
        if (clean.isEmpty()) return null;
        byte[] text = clean.getBytes(StandardCharsets.UTF_8);
        if (text.length > REPLY_MAX) {
            byte[] cut = new byte[REPLY_MAX];
            System.arraycopy(text, 0, cut, 0, REPLY_MAX);
            // не рвём UTF-8-символ посередине
            int len = REPLY_MAX;
            while (len > 0 && (cut[len - 1] & 0xC0) == 0x80) len--;
            text = new byte[len];
            System.arraycopy(cut, 0, text, 0, len);
            clean = new String(text, StandardCharsets.UTF_8).trim();
            text = clean.getBytes(StandardCharsets.UTF_8);
        }
        if (text.length == 0) return null;
        byte[] out = new byte[2 + text.length];
        out[0] = MAGIC_REPLY;
        out[1] = (byte) text.length;
        System.arraycopy(text, 0, out, 2, text.length);
        return out;
    }

    public static String decodeReply(byte[] data) {
        if (data == null || data.length < 2 || data[0] != MAGIC_REPLY) return null;
        int len = data[1] & 0xFF;
        if (len <= 0 || len > REPLY_MAX || len > data.length - 2) return null;
        try {
            String s = new String(data, 2, len, StandardCharsets.UTF_8).trim();
            return s.isEmpty() ? null : s;
        } catch (Exception e) {
            return null;
        }
    }

    /** Обрезает по UTF-8-байтам и убирает управляющие символы. */
    public static String sanitize(String message) {
        if (message == null) return "";
        String trimmed = message.trim();
        if (trimmed.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        int bytes = 0;
        for (int i = 0; i < trimmed.length(); ) {
            int cp = trimmed.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isISOControl(cp)) continue;
            byte[] encoded = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8);
            if (bytes + encoded.length > MAX_BYTES) break;
            out.appendCodePoint(cp);
            bytes += encoded.length;
        }
        return out.toString();
    }
}
