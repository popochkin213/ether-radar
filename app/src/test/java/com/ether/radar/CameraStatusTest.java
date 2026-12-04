package com.ether.radar;

import com.ether.radar.core.CameraStatus;
import com.ether.radar.core.WifiNetwork;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CameraStatusTest {

    private WifiNetwork camera(long lastSeen) {
        return new WifiNetwork("AA:BB:CC:DD:EE:01", "IPCam-Door-1", "", "WPA2",
                "2.4 ГГц", "TP-Link", -63, 2437, 6, 20, false, lastSeen);
    }

    @Test
    public void cameraIsRecognizedBySsidAndVendor() {
        assertTrue(CameraStatus.isCamera(camera(System.currentTimeMillis())));
        WifiNetwork vendor = new WifiNetwork("AA:BB:CC:DD:EE:02", "HOME", "", "WPA2",
                "5 ГГц", "Hikvision", -70, 5180, 36, 40, false,
                System.currentTimeMillis());
        assertTrue(CameraStatus.isCamera(vendor));
        WifiNetwork router = new WifiNetwork("AA:BB:CC:DD:EE:03", "TP-LINK_5G", "",
                "WPA2", "5 ГГц", "TP-Link", -50, 5180, 36, 40, false,
                System.currentTimeMillis());
        assertFalse(CameraStatus.isCamera(router));
    }

    @Test
    public void airStateSeparatesLiveRecentOff() {
        long now = 1_000_000L;
        assertEquals(CameraStatus.STATE_LIVE, CameraStatus.airState(camera(now - 2_000), now));
        assertTrue(CameraStatus.airState(camera(now - 30_000), now)
                .startsWith(CameraStatus.STATE_RECENT));
        assertEquals(CameraStatus.STATE_OFF, CameraStatus.airState(camera(now - 120_000), now));
        assertTrue(CameraStatus.airLine(camera(now - 1_000), now).startsWith("ДА"));
    }

    @Test
    public void recordingIsHonestlyUnknown() {
        assertTrue(CameraStatus.recordingState().contains("НЕ ОПРЕДЕЛЯЕТСЯ"));
        assertTrue(CameraStatus.meaning().contains("не определить"));
        assertTrue(CameraStatus.kind(camera(System.currentTimeMillis())).contains("КАМЕРА"));
    }

    @Test
    public void connectedNoteComparesSsids() {
        assertTrue(CameraStatus.connectedNote("\"IPCam-Door-1\"", "IPCam-Door-1")
                .contains("подключён"));
        assertTrue(CameraStatus.connectedNote("HOME", "IPCam-Door-1")
                .contains("другой сети"));
    }
}
