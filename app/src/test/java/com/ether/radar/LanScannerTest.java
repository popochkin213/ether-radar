package com.ether.radar;

import com.ether.radar.core.LanScanner;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LanScannerTest {

    @Test
    public void privateRangesOnly() {
        assertTrue(LanScanner.isPrivate("192.168.1.10"));
        assertTrue(LanScanner.isPrivate("10.0.0.1"));
        assertTrue(LanScanner.isPrivate("172.16.0.1"));
        assertTrue(LanScanner.isPrivate("172.31.255.255"));
        assertTrue(LanScanner.isPrivate("169.254.1.1"));
        assertFalse(LanScanner.isPrivate("172.32.0.1"));
        assertFalse(LanScanner.isPrivate("8.8.8.8"));
        assertFalse(LanScanner.isPrivate("127.0.0.1"));
        assertFalse(LanScanner.isPrivate("0.0.0.0"));
    }

    @Test
    public void androidIntIpRoundTrip() {
        assertEquals("192.168.1.10", LanScanner.intToIp(0x0A01A8C0));
        assertEquals("10.0.0.1", LanScanner.intToIp(0x0100000A));
    }

    @Test
    public void hostRangeCovers24AndGateway() {
        List<String> hosts = LanScanner.hostRange("192.168.1.10", "192.168.1.1");
        assertTrue(hosts.contains("192.168.1.1"));
        assertTrue(hosts.contains("192.168.1.254"));
        assertFalse(hosts.contains("192.168.1.10"));
        assertTrue(hosts.size() <= 254);
    }

    @Test
    public void arpParserIgnoresIncompleteAndHeader() {
        String arp = "IP address       HW type     Flags       HW address            Mask     Device\n"
                + "192.168.1.1      0x1         0x2         aa:bb:cc:dd:ee:01     *        wlan0\n"
                + "192.168.1.2      0x1         0x0         00:00:00:00:00:00     *        wlan0\n";
        Map<String, String> map = LanScanner.parseArp(arp);
        assertEquals(1, map.size());
        assertEquals("AA:BB:CC:DD:EE:01", map.get("192.168.1.1"));
    }

    @Test
    public void deviceLabels() {
        assertEquals("РОУТЕР / ШЛЮЗ",
                new LanScanner.Device("192.168.1.1", Arrays.asList(80, 443), true).label());
        assertEquals("КАМЕРА / RTSP",
                new LanScanner.Device("192.168.1.50", Arrays.asList(554, 80), false).label());
        assertEquals("ПРИНТЕР",
                new LanScanner.Device("192.168.1.60", Arrays.asList(9100), false).label());
        assertEquals("DNS / РОУТЕР",
                new LanScanner.Device("192.168.1.2", Arrays.asList(53), false).label());
    }

    @Test
    public void ipSortIsNumeric() {
        assertTrue(LanScanner.ipToLong("192.168.1.2") < LanScanner.ipToLong("192.168.1.10"));
        assertTrue(LanScanner.ipToLong("192.168.1.10") < LanScanner.ipToLong("192.168.1.200"));
    }
}
