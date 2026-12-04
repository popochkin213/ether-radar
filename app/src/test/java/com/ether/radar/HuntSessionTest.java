package com.ether.radar;

import com.ether.radar.core.HuntSession;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class HuntSessionTest {

    @Test
    public void collectsStatsAndReport() {
        HuntSession s = new HuntSession();
        s.start(1000);
        s.add(2000, -80, 56.4977, 84.9743, 5f, false);
        s.add(3000, -55, 56.4978, 84.9744, 5f, true);
        s.add(4000, -70, 56.4979, 84.9745, 5f, false);
        s.stop(5000);

        assertEquals(3, s.count());
        assertEquals(-80, s.minRssi());
        assertEquals(-55, s.maxRssi());
        assertEquals(-68, s.avgRssi());
        assertNotNull(s.best());
        assertEquals(-55, s.best().rssi);
        assertTrue(s.distanceMeters() > 0);
        assertEquals(4000, s.durationMs());

        assertTrue(s.csv().startsWith("time,iso,rssi"));
        assertTrue(s.csv().contains("56.497700"));
        assertTrue(s.gpx().contains("<trkpt"));
        assertTrue(s.summary().contains("RSSI"));
    }

    @Test
    public void durationFormat() {
        assertEquals("00:30", HuntSession.formatDuration(30_000));
        assertEquals("01:05", HuntSession.formatDuration(65_000));
        assertEquals("1:01:05", HuntSession.formatDuration(3_665_000));
    }
}
