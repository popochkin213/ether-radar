package com.ether.radar;

import com.ether.radar.core.TrackerRules;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TrackerRulesTest {

    private final long now = 1_700_000_000_000L;

    private TrackerRules.Stat stat(String address, String kind, int places, int count,
                                   int rssi, long agoMs) {
        long last = now - 60_000L;
        return new TrackerRules.Stat(address, "tag", kind, places, count, rssi,
                last - agoMs, last);
    }

    @Test
    public void deviceAcrossTwoPlacesIsFlagged() {
        List<TrackerRules.Stat> stats = new ArrayList<>();
        stats.add(stat("AA", null, 2, 8, -70, 10 * TrackerRules.MIN));
        Map<String, String> out = TrackerRules.evaluate(stats, now);
        assertTrue(out.containsKey("AA"));
        assertTrue(out.get("AA").contains("2 местах"));
    }

    @Test
    public void knownTrackerLingeringIsFlagged() {
        List<TrackerRules.Stat> stats = new ArrayList<>();
        stats.add(stat("BB", "TILE", 1, 8, -60, 25 * TrackerRules.MIN));
        Map<String, String> out = TrackerRules.evaluate(stats, now);
        assertTrue(out.containsKey("BB"));
        assertTrue(out.get("BB").contains("метка"));
    }

    @Test
    public void staleDeviceIsNotFlagged() {
        List<TrackerRules.Stat> stats = new ArrayList<>();
        TrackerRules.Stat s = new TrackerRules.Stat("CC", "tag", "TILE", 3, 20, -50,
                now - 60 * TrackerRules.MIN, now - 20 * TrackerRules.MIN);
        stats.add(s);
        assertFalse(TrackerRules.evaluate(stats, now).containsKey("CC"));
    }

    @Test
    public void weakOneOffIsNotFlagged() {
        List<TrackerRules.Stat> stats = new ArrayList<>();
        stats.add(stat("DD", null, 1, 2, -95, 5 * TrackerRules.MIN));
        assertTrue(TrackerRules.evaluate(stats, now).isEmpty());
    }

    @Test
    public void minutesFormat() {
        assertEquals("<1 мин", TrackerRules.minutes(30_000));
        assertEquals("10 мин", TrackerRules.minutes(10 * TrackerRules.MIN));
        assertEquals("1 ч", TrackerRules.minutes(60 * TrackerRules.MIN));
        assertEquals("1 ч 5 мин", TrackerRules.minutes(65 * TrackerRules.MIN));
    }
}
