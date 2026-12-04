package com.ether.radar;

import com.ether.radar.core.NearbyItem;
import com.ether.radar.core.SignalInfo;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class SignalInfoTest {

    @Test
    public void everyTypeHasExplanation() {
        String[] types = {
                NearbyItem.PHONE, NearbyItem.APPLE, NearbyItem.TABLET, NearbyItem.AUDIO,
                NearbyItem.WEARABLE, NearbyItem.COMPUTER, NearbyItem.TV,
                NearbyItem.CAMERA, NearbyItem.TRACKER, NearbyItem.BEACON,
                NearbyItem.ROUTER, NearbyItem.SERVER, NearbyItem.PRINTER,
                NearbyItem.PERIPHERAL, NearbyItem.CAR, NearbyItem.IOT,
                NearbyItem.UNKNOWN
        };
        for (String type : types) {
            SignalInfo.Info info = SignalInfo.of(type);
            assertNotNull(info.title);
            assertFalse(info.title.isEmpty());
            assertTrue(info.what.length() > 20);
            assertTrue(info.how.length() > 20);
        }
    }

    @Test
    public void nullIsUnknown() {
        SignalInfo.Info info = SignalInfo.of(null);
        assertTrue(info.title.contains("НЕИЗВЕСТ"));
    }
}
