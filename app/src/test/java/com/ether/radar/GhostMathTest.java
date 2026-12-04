package com.ether.radar;

import com.ether.radar.core.GhostMath;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GhostMathTest {

    @Test
    public void rssiDistanceAndUncertainty() {
        assertEquals(1f, GhostMath.distanceMeters(-59, -59), 0.01f);
        assertEquals(10f, GhostMath.distanceMeters(-79, -59), 0.1f);
        assertEquals(1f, GhostMath.distanceMeters(-59, -127), 0.01f);
        assertTrue(GhostMath.uncertaintyMeters(10f) > 1f);
        assertTrue(GhostMath.confidence(-50, 10) > GhostMath.confidence(-95, 1));
    }

    @Test
    public void bearingWrapsAroundNorth() {
        assertEquals(10f, GhostMath.relativeBearing(20f, 10f), 0.01f);
        assertEquals(-10f, GhostMath.relativeBearing(350f, 0f), 0.01f);
        assertEquals(0f, GhostMath.relativeBearing(180f, 180f), 0.01f);
    }

    @Test
    public void projectionUsesFieldOfView() {
        assertEquals(540f, GhostMath.screenX(0f, 60f, 1080f), 0.1f);
        assertEquals(1080f, GhostMath.screenX(30f, 60f, 1080f), 0.1f);
        assertTrue(GhostMath.inView(20f, 60f));
        assertFalse(GhostMath.inView(80f, 60f));
        assertEquals(960f, GhostMath.horizonY(0f, 60f, 1920f), 0.1f);
        assertTrue(GhostMath.horizonY(20f, 60f, 1920f) > 960f);
    }

    @Test
    public void ringEdgesDropBelowCenter() {
        float center = GhostMath.ringY(5f, 0f, 1.45f, 0f, 65f, 1920f);
        float edge = GhostMath.ringY(5f, 35f, 1.45f, 0f, 65f, 1920f);
        assertTrue(edge > center);
    }
}
