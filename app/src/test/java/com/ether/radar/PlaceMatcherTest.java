package com.ether.radar;

import com.ether.radar.core.PlaceMatcher;
import com.ether.radar.core.WifiNetwork;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlaceMatcherTest {

    private WifiNetwork net(String bssid, int rssi) {
        return new WifiNetwork(bssid, "net", "[WPA2-PSK-CCMP][ESS]", "WPA2",
                "2.4 ГГц", "Test", rssi, 2437, 6, 20, false, 1L);
    }

    @Test
    public void topBssidsAreSortedBySignalAndLimited() {
        List<WifiNetwork> list = new ArrayList<>();
        list.add(net("00:00:00:00:00:01", -80));
        list.add(net("00:00:00:00:00:02", -40));
        list.add(net("00:00:00:00:00:03", -60));
        Set<String> top = PlaceMatcher.topBssids(list, 2);
        assertEquals(2, top.size());
        assertTrue(top.contains("00:00:00:00:00:02"));
        assertTrue(top.contains("00:00:00:00:00:03"));
    }

    @Test
    public void similarCloudsMatch() {
        Set<String> a = new HashSet<>(Arrays.asList("a", "b", "c", "d", "e", "f"));
        Set<String> b = new HashSet<>(Arrays.asList("a", "b", "c", "d", "g", "h"));
        assertTrue(PlaceMatcher.matches(a, b));
        assertEquals(4.0 / 8.0, PlaceMatcher.jaccard(a, b), 0.0001);
        assertEquals(4.0 / 6.0, PlaceMatcher.overlap(a, b), 0.0001);
    }

    @Test
    public void differentCloudsDoNotMatch() {
        Set<String> a = new HashSet<>(Arrays.asList("a", "b", "c", "d"));
        Set<String> b = new HashSet<>(Arrays.asList("w", "x", "y", "z"));
        assertFalse(PlaceMatcher.matches(a, b));
    }

    @Test
    public void tinyCloudsAreNotEnough() {
        Set<String> a = new HashSet<>(Arrays.asList("a"));
        Set<String> b = new HashSet<>(Arrays.asList("a", "b", "c"));
        assertFalse(PlaceMatcher.matches(a, b));
    }

    @Test
    public void fingerprintRoundTrip() {
        Set<String> a = new HashSet<>(Arrays.asList("AA:BB", "CC:DD", "EE:FF"));
        String fp = PlaceMatcher.fingerprint(a);
        Set<String> b = PlaceMatcher.parse(fp);
        assertEquals(a, b);
        assertTrue(PlaceMatcher.matches(a, b));
        assertEquals(8, PlaceMatcher.shortFingerprint(fp).length());
    }
}
