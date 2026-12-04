package com.ether.radar;

import com.ether.radar.core.GeoPoint;
import com.ether.radar.core.WifiNetwork;
import com.ether.radar.core.WigleExporter;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertTrue;

public class WigleExporterTest {

    @Test
    public void buildsWigleCsvWithCoordinates() {
        List<WifiNetwork> nets = new ArrayList<>();
        nets.add(new WifiNetwork("AA:BB:CC:DD:EE:FF", "Cafe, Free",
                "[WPA2-PSK-CCMP][ESS]", "WPA2", "2.4 ГГц", "Test",
                -61, 2437, 6, 20, false, 1_700_000_000_000L));
        List<GeoPoint> track = Collections.singletonList(
                new GeoPoint(56.49771, 84.97437, 120.0, 8.5f, 0f, 1_700_000_000_000L));

        String csv = WigleExporter.buildCsv(nets, track, "1.0", "Pixel",
                "14", "Google", "device", "board", "display");

        assertTrue(csv.startsWith("WigleWifi-1.4,appRelease=1.0,model=Pixel"));
        assertTrue(csv.contains("MAC,SSID,AuthMode,FirstSeen,Channel,RSSI"));
        assertTrue(csv.contains("AA:BB:CC:DD:EE:FF"));
        assertTrue(csv.contains("\"Cafe, Free\""));
        assertTrue(csv.contains("56.497710"));
        assertTrue(csv.contains("84.974370"));
        assertTrue(csv.endsWith(",WIFI\n"));
    }

    @Test
    public void worksWithoutTrack() {
        List<WifiNetwork> nets = Collections.singletonList(
                new WifiNetwork("AA:BB:CC:DD:EE:FF", "Home",
                        "[WPA2-PSK-CCMP][ESS]", "WPA2", "5 ГГц", "Test",
                        -50, 5180, 36, 80, false, 1L));
        String csv = WigleExporter.buildCsv(nets, Collections.emptyList(),
                "1.0", "Pixel", "14", "Google", "device", "board", "display");
        assertTrue(csv.contains(",36,-50,"));
        assertTrue(csv.contains(",WIFI"));
    }
}
