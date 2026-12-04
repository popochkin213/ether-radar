package com.ether.radar.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Собирает длинный маяк из кусков 0xE2. */
public final class BeaconChunkAssembler {

    private static final class Buffer {
        final byte[][] chunks;
        int got;
        long started;

        Buffer(int total) {
            chunks = new byte[total][];
        }
    }

    private final Map<Integer, Buffer> buffers = new HashMap<>();

    public synchronized String accept(byte[] data) {
        if (data == null || data.length < 4 || data[0] != BeaconProtocol.MAGIC_CHUNK) {
            return null;
        }
        int id = data[1] & 0xFF;
        int seq = data[2] & 0xFF;
        int total = data[3] & 0xFF;
        if (total <= 0 || total > 32 || seq >= total) return null;
        int len = Math.min(BeaconProtocol.CHUNK, data.length - 4);
        if (len <= 0) return null;

        long now = System.currentTimeMillis();
        Buffer buf = buffers.get(id);
        if (buf == null || buf.chunks.length != total || now - buf.started > 60_000) {
            buf = new Buffer(total);
            buf.started = now;
            buffers.put(id, buf);
        }
        byte[] part = new byte[len];
        System.arraycopy(data, 4, part, 0, len);
        if (buf.chunks[seq] == null) {
            buf.chunks[seq] = part;
            buf.got++;
        }
        if (buf.got < total) return null;

        buffers.remove(id);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : buf.chunks) {
            if (p == null) return null;
            out.write(p, 0, p.length);
        }
        String s = new String(out.toByteArray(), StandardCharsets.UTF_8).trim();
        return s.isEmpty() ? null : s;
    }
}
