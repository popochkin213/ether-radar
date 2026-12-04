package com.ether.radar;

import com.ether.radar.core.BeaconChunkAssembler;
import com.ether.radar.core.BeaconProtocol;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class BeaconProtocolTest {

    @Test
    public void roundTripRussianMessage() {
        byte[] data = BeaconProtocol.encode("Привет, эфи");
        assertNotNull(data);
        assertEquals(BeaconProtocol.MAGIC, data[0]);
        assertEquals("Привет, эфи", BeaconProtocol.decode(data));
    }

    @Test
    public void longMessageIsCutAtMaxBytes() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 300; i++) sb.append('a');
        assertNull(BeaconProtocol.encode(sb.toString()));
        String clean = BeaconProtocol.sanitize(sb.toString());
        assertEquals(BeaconProtocol.MAX_BYTES,
                clean.getBytes(StandardCharsets.UTF_8).length);
    }

    @Test
    public void longMessageTravelsInChunks() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 100; i++) sb.append('Я');
        List<byte[]> chunks = BeaconProtocol.encodeChunks(sb.toString());
        assertNotNull(chunks);
        assertTrue(chunks.size() > 1);

        BeaconChunkAssembler assembler = new BeaconChunkAssembler();
        String decoded = null;
        for (byte[] chunk : chunks) {
            decoded = assembler.accept(chunk);
        }
        assertNotNull(decoded);
        assertEquals(BeaconProtocol.sanitize(sb.toString()), decoded);
    }

    @Test
    public void controlsAreRemoved() {
        assertEquals("ab", BeaconProtocol.sanitize(" a\u0000b\n "));
    }

    @Test
    public void emptyAndInvalidRejected() {
        assertNull(BeaconProtocol.encode(""));
        assertNull(BeaconProtocol.encode("   "));
        assertNull(BeaconProtocol.decode(null));
        assertNull(BeaconProtocol.decode(new byte[]{0x00, 0x03, 'a', 'b', 'c'}));
        assertNull(BeaconProtocol.decode(new byte[]{BeaconProtocol.MAGIC, 0x10, 'a'}));
    }

    @Test
    public void repliesRoundTrip() {
        byte[] data = BeaconProtocol.encodeReply("Привет");
        assertNotNull(data);
        assertEquals("Привет", BeaconProtocol.decodeReply(data));
        assertNull(BeaconProtocol.decodeReply(new byte[]{0x00, 1, 'a'}));
    }

    @Test
    public void emojiFitsWithinLimit() {
        String emoji = "😀😀😀😀";
        byte[] data = BeaconProtocol.encode(emoji);
        assertNotNull(data);
        String decoded = BeaconProtocol.decode(data);
        assertNotNull(decoded);
        assertTrue(decoded.getBytes(StandardCharsets.UTF_8).length <= 20);
    }
}
