package com.ether.radar;

import com.ether.radar.core.BleDevice;
import com.ether.radar.core.NearbyBuilder;
import com.ether.radar.core.NearbyItem;
import com.ether.radar.core.WifiNetwork;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NearbyBuilderTest {

    @Test
    public void classifiesPhonesByBleName() {
        assertEquals(NearbyItem.PHONE, NearbyBuilder.typeFromName("iPhone 15 Pro"));
        assertEquals(NearbyItem.PHONE, NearbyBuilder.typeFromName("Galaxy S24"));
        assertEquals(NearbyItem.PHONE, NearbyBuilder.typeFromName("Pixel 9"));
        assertEquals(NearbyItem.PHONE, NearbyBuilder.typeFromName("Redmi Note 13"));
        assertEquals(NearbyItem.TABLET, NearbyBuilder.typeFromName("iPad Air"));
    }

    @Test
    public void classifiesGadgetsBeforePhone() {
        assertEquals(NearbyItem.AUDIO, NearbyBuilder.typeFromName("Galaxy Buds3"));
        assertEquals(NearbyItem.AUDIO, NearbyBuilder.typeFromName("AirPods Pro"));
        assertEquals(NearbyItem.WEARABLE, NearbyBuilder.typeFromName("Galaxy Watch7"));
        assertEquals(NearbyItem.WEARABLE, NearbyBuilder.typeFromName("Mi Band 8"));
        assertEquals(NearbyItem.COMPUTER, NearbyBuilder.typeFromName("MacBook Pro"));
        assertEquals(NearbyItem.CAMERA, NearbyBuilder.typeFromName("Tapo C210"));
        assertEquals(NearbyItem.TV, NearbyBuilder.typeFromName("Chromecast"));
        assertEquals(NearbyItem.CAR, NearbyBuilder.typeFromName("BMW"));
        assertEquals(NearbyItem.PRINTER, NearbyBuilder.typeFromName("HP LaserJet"));
    }

    @Test
    public void classifiesHotspotSsidsButSkipsRouters() {
        assertEquals(NearbyItem.PHONE, NearbyBuilder.typeFromSsid("iPhone Артёма"));
        assertEquals(NearbyItem.PHONE, NearbyBuilder.typeFromSsid("AndroidAP_1234"));
        assertEquals(NearbyItem.PHONE, NearbyBuilder.typeFromSsid("Galaxy S23"));
        assertEquals(NearbyItem.TV, NearbyBuilder.typeFromSsid("Chromecast-123"));
        assertEquals(NearbyItem.CAMERA, NearbyBuilder.typeFromSsid("Tapo_Camera"));
        assertEquals(NearbyItem.ROUTER, NearbyBuilder.typeFromSsid("TP-LINK_5G"));
        assertEquals(NearbyItem.ROUTER, NearbyBuilder.typeFromSsid("MikroTik-ABCD"));
        assertEquals(NearbyItem.ROUTER, NearbyBuilder.typeFromSsid("Keenetic-1234"));
    }

    @Test
    public void trackerAndBeaconHavePriority() {
        BleDevice tag = new BleDevice("AA", "Tag", "Apple", "APPLE FIND MY",
                null, -60, -60, false, true, 1, 1L);
        NearbyItem tagItem = NearbyBuilder.fromBle(tag);
        assertEquals(NearbyItem.TRACKER, tagItem.type);

        BleDevice beacon = new BleDevice("BB", "", "—", null,
                "ВАУ", -50, -50, false, true, 0, 1L);
        NearbyItem beaconItem = NearbyBuilder.fromBle(beacon);
        assertEquals(NearbyItem.BEACON, beaconItem.type);
        assertTrue(beaconItem.detail.contains("ВАУ"));
    }

    @Test
    public void detectsLikelyMobileHotspot() {
        WifiNetwork randomCustom = wifi("DA:11:22:33:44:55", "MyNet", "—");
        assertTrue(NearbyBuilder.isHotspotLike(randomCustom));
        assertEquals(NearbyItem.PHONE, NearbyBuilder.fromWifi(randomCustom).type);

        WifiNetwork phoneVendor = wifi("A4:83:E7:12:34:56", "Personal", "Apple");
        assertTrue(NearbyBuilder.isHotspotLike(phoneVendor));

        WifiNetwork router = wifi("DA:11:22:33:44:55", "TP-LINK_5G", "—");
        assertFalse(NearbyBuilder.isHotspotLike(router));

        WifiNetwork direct = wifi("DA:11:22:33:44:55", "DIRECT-AB-PC", "—");
        assertFalse(NearbyBuilder.isHotspotLike(direct));

        WifiNetwork normal = wifi("20:11:22:33:44:55", "Cafe", "—");
        assertFalse(NearbyBuilder.isHotspotLike(normal));
    }

    private WifiNetwork wifi(String bssid, String ssid, String vendor) {
        return new WifiNetwork(bssid, ssid, "[WPA2-PSK-CCMP][ESS]", "WPA2",
                "2.4 ГГц", vendor, -60, 2437, 6, 20, false, 1L);
    }

    @Test
    public void appleManufacturerIsDetected() {
        BleDevice d = new BleDevice("DD:11:22:33:44:55", "", "—", null,
                null, -60, -127, false, true, 0, 1L);
        d.appleHint = "APPLE NEARBY";
        NearbyItem item = NearbyBuilder.fromBle(d);
        assertEquals(NearbyItem.APPLE, item.type);
        assertTrue(item.name.contains("APPLE"));
    }

    @Test
    public void unnamedPhoneVendorIsLikelyPhone() {
        BleDevice d = new BleDevice("CC:11:22:33:44:55", "", "Apple", null,
                null, -70, -127, false, true, 0, 1L);
        NearbyItem item = NearbyBuilder.fromBle(d);
        assertEquals(NearbyItem.PHONE, item.type);
        assertFalse(item.likely);
        assertTrue(NearbyBuilder.isPhoneLikely(d));
    }

    @Test
    public void summaryUsesRussianPlurals() {
        List<NearbyItem> items = new ArrayList<>();
        items.add(item("1", NearbyItem.PHONE));
        items.add(item("2", NearbyItem.PHONE));
        items.add(item("3", NearbyItem.AUDIO));
        items.add(item("4", NearbyItem.CAMERA));
        String summary = NearbyBuilder.summary(items);
        assertTrue(summary.startsWith("2 ТЕЛЕФОНА"));
        assertTrue(summary.contains("1 НАУШНИК"));
        assertEquals("ТЕЛЕФОНОВ РЯДОМ", NearbyBuilder.phoneWord(5));
        assertEquals("ТЕЛЕФОН РЯДОМ", NearbyBuilder.phoneWord(1));
        assertEquals("ТЕЛЕФОНА РЯДОМ", NearbyBuilder.phoneWord(2));
    }

    private NearbyItem item(String id, String type) {
        return new NearbyItem(id, "x", type, "—", "BLE", id, "", -50, -60, true);
    }
}
