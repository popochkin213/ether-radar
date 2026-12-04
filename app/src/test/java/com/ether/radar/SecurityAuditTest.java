package com.ether.radar;

import com.ether.radar.core.SecurityAudit;
import com.ether.radar.core.WifiNetwork;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SecurityAuditTest {

    private WifiNetwork net(String ssid, String caps, String security) {
        return new WifiNetwork("AA:BB:CC:DD:EE:FF", ssid, caps, security, "2.4 ГГц",
                "Test", -50, 2437, 6, 20, false, 1L);
    }

    @Test
    public void parsesSecurityModes() {
        assertEquals("OPEN", SecurityAudit.security("[ESS]"));
        assertEquals("WEP", SecurityAudit.security("[WEP][ESS]"));
        assertEquals("WPA", SecurityAudit.security("[WPA-PSK-TKIP][ESS]"));
        assertEquals("WPA2", SecurityAudit.security("[WPA2-PSK-CCMP][ESS]"));
        assertEquals("WPA3", SecurityAudit.security("[WPA3-SAE-CCMP][ESS]"));
        assertEquals("WPA2/3", SecurityAudit.security("[WPA2-PSK+SAE-CCMP][ESS]"));
        assertEquals("OWE", SecurityAudit.security("[OWE][ESS]"));
    }

    @Test
    public void wpsIsDetected() {
        assertTrue(SecurityAudit.hasWps("[WPA2-PSK-CCMP][WPS][ESS]"));
        assertFalse(SecurityAudit.hasWps("[WPA2-PSK-CCMP][ESS]"));
    }

    @Test
    public void openAndWpaWithSameSsidIsEvilTwin() {
        List<WifiNetwork> list = new ArrayList<>();
        list.add(net("Cafe", "[ESS]", "OPEN"));
        list.add(net("Cafe", "[WPA2-PSK-CCMP][ESS]", "WPA2"));
        SecurityAudit.markEvilTwins(list);
        assertTrue(list.get(0).evilTwin);
        assertTrue(list.get(1).evilTwin);
    }

    @Test
    public void wpa2Wpa3TransitionIsNotEvilTwin() {
        List<WifiNetwork> list = new ArrayList<>();
        list.add(net("Home", "[WPA2-PSK-CCMP][ESS]", "WPA2"));
        list.add(net("Home", "[WPA2-PSK+SAE-CCMP][ESS]", "WPA2/3"));
        SecurityAudit.markEvilTwins(list);
        assertFalse(list.get(0).evilTwin);
        assertFalse(list.get(1).evilTwin);
    }

    @Test
    public void riskLevelsMakeSense() {
        assertEquals(3, net("x", "[ESS]", "OPEN").risk());
        assertEquals(3, net("x", "[WEP][ESS]", "WEP").risk());
        assertEquals(1, net("x", "[WPA2-PSK-CCMP][ESS]", "WPA2").risk());
        assertEquals(0, net("x", "[WPA3-SAE-CCMP][ESS]", "WPA3").risk());

        WifiNetwork wps = new WifiNetwork("AA:BB:CC:DD:EE:FF", "x",
                "[WPA2-PSK-CCMP][WPS][ESS]", "WPA2", "2.4 ГГц", "Test",
                -50, 2437, 6, 20, true, 1L);
        assertEquals(2, wps.risk());
    }

    @Test
    public void hiddenSsidIsReadable() {
        assertEquals("<СКРЫТА>", net("", "[ESS]", "OPEN").displaySsid());
        assertEquals("<СКРЫТА>", net("<unknown ssid>", "[ESS]", "OPEN").displaySsid());
        assertEquals("ДОМ", net("ДОМ", "[ESS]", "WPA2").displaySsid());
    }
}
