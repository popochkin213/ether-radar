package com.ether.radar;

import com.ether.radar.core.EtherDb;
import com.ether.radar.core.Place;
import com.ether.radar.core.TrackerRules;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class EtherDbTest {

    private EtherDb db;

    @Before
    public void setUp() {
        RuntimeEnvironment.getApplication().deleteDatabase("ether.db");
        db = new EtherDb(RuntimeEnvironment.getApplication());
    }

    @After
    public void tearDown() {
        db.close();
        RuntimeEnvironment.getApplication().deleteDatabase("ether.db");
    }

    @Test
    public void createsAndMatchesPlaceByFingerprint() {
        Set<String> fp = new HashSet<>(Arrays.asList(
                "AA:00:00:00:00:01", "AA:00:00:00:00:02", "AA:00:00:00:00:03",
                "AA:00:00:00:00:04", "AA:00:00:00:00:05", "AA:00:00:00:00:06"));
        Place place = db.createPlace(fp);
        assertNotNull(place);
        assertTrue(place.name.startsWith("ТОЧКА"));

        Set<String> same = new HashSet<>(Arrays.asList(
                "AA:00:00:00:00:01", "AA:00:00:00:00:02", "AA:00:00:00:00:03",
                "AA:00:00:00:00:04", "AA:00:00:00:00:07", "AA:00:00:00:00:08"));
        Place found = db.matchPlace(same);
        assertNotNull(found);
        assertEquals(place.id, found.id);

        Set<String> other = new HashSet<>(Arrays.asList(
                "BB:00:00:00:00:01", "BB:00:00:00:00:02", "BB:00:00:00:00:03"));
        assertEquals(null, db.matchPlace(other));
    }

    @Test
    public void trackerStatsAggregatePlaces() {
        Set<String> fp1 = new HashSet<>(Arrays.asList("AA:1", "AA:2", "AA:3"));
        Set<String> fp2 = new HashSet<>(Arrays.asList("BB:1", "BB:2", "BB:3"));
        Place p1 = db.createPlace(fp1);
        Place p2 = db.createPlace(fp2);
        long now = System.currentTimeMillis();
        db.addSighting("AA:BB:CC:DD:EE:01", "Tag", "TILE", p1.id, -60, now - 20 * 60_000L);
        db.addSighting("AA:BB:CC:DD:EE:01", "Tag", "TILE", p2.id, -65, now - 5 * 60_000L);
        db.addSighting("AA:BB:CC:DD:EE:02", "Other", null, p1.id, -70, now - 6 * 60_000L);

        List<TrackerRules.Stat> stats = db.trackerStats(now - 24 * 60 * 60_000L);
        assertEquals(2, stats.size());
        TrackerRules.Stat tag = null;
        for (TrackerRules.Stat s : stats) {
            if ("AA:BB:CC:DD:EE:01".equals(s.address)) tag = s;
        }
        assertNotNull(tag);
        assertEquals(2, tag.places);
        assertEquals(2, tag.count);
        assertEquals("TILE", tag.kind);
        assertEquals(-60, tag.maxRssi);

        java.util.Map<String, String> reasons = TrackerRules.evaluate(stats, now);
        assertTrue(reasons.containsKey("AA:BB:CC:DD:EE:01"));
    }

    @Test
    public void renameAndPrune() {
        Place p = db.createPlace(new HashSet<>(Arrays.asList("AA:1", "AA:2", "AA:3")));
        db.renamePlace(p.id, "ДОМ");
        List<Place> places = db.places();
        assertEquals("ДОМ", places.get(0).name);

        long now = System.currentTimeMillis();
        db.addSighting("AA:BB:CC:DD:EE:01", "Tag", "TILE", p.id, -60, now - 10 * 24 * 60 * 60_000L);
        db.prune(now - 3 * 24 * 60 * 60_000L);
        assertEquals(0, db.trackerStats(now - 30 * 24 * 60 * 60_000L).size());
    }
}
