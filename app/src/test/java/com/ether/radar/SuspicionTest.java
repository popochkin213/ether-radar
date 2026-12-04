package com.ether.radar;

import com.ether.radar.core.BleDevice;
import com.ether.radar.core.Suspicion;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SuspicionTest {

    @Test
    public void trackerWithFollowIsCritical() {
        BleDevice d = new BleDevice("AA", "AirTag", "Apple", "APPLE FIND MY",
                null, -55, -55, false, true, 1, 1L);
        d.followed = true;
        d.followReason = "замечен в 3 местах";
        Suspicion s = Suspicion.of(d);
        assertTrue(s.score >= 80);
        assertEquals("КРИТИЧНО", s.level);
        assertTrue(s.reason.contains("FIND MY"));
    }

    @Test
    public void ordinaryPhoneIsLow() {
        BleDevice d = new BleDevice("BB", "iPhone", "Apple", null,
                null, -70, -70, false, true, 1, 1L);
        Suspicion s = Suspicion.of(d);
        assertEquals("ФОН", s.level);
        assertTrue(s.score < 50);
    }

    @Test
    public void beaconIsNotThreat() {
        BleDevice d = new BleDevice("CC", "", "—", null,
                "привет", -50, -50, false, true, 0, 1L);
        Suspicion s = Suspicion.of(d);
        assertEquals("МАЯК", s.level);
        assertTrue(s.score < 20);
    }
}
