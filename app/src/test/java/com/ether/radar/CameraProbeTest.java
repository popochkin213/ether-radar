package com.ether.radar;

import com.ether.radar.core.CameraProbe;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CameraProbeTest {

    @Test
    public void rtspResponseParserAcceptsAnyStatus() {
        assertTrue(CameraProbe.isRtspResponse("RTSP/1.0 200 OK"));
        assertTrue(CameraProbe.isRtspResponse("rtsp/1.0 401 Unauthorized"));
        assertFalse(CameraProbe.isRtspResponse("HTTP/1.1 200 OK"));
        assertFalse(CameraProbe.isRtspResponse(null));
    }

    @Test
    public void cameraVendorsAreRecognized() {
        assertTrue(CameraProbe.cameraVendor("Hikvision"));
        assertTrue(CameraProbe.cameraVendor("Reolink"));
        assertFalse(CameraProbe.cameraVendor("TP-Link"));
    }
}
