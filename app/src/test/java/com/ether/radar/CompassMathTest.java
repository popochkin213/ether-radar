package com.ether.radar;

import com.ether.radar.core.CompassMath;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CompassMathTest {

    @Test
    public void flatPhoneHasScreenNorthAndNoCameraHeading() {
        float[] identity = {1, 0, 0, 0, 1, 0, 0, 0, 1};
        assertEquals(0f, CompassMath.screenAzimuth(identity), 0.01f);
        assertEquals(-1f, CompassMath.cameraAzimuth(identity), 0.01f);
    }

    @Test
    public void uprightPhoneCameraFacingNorth() {
        float[] upright = {1, 0, 0, 0, 0, -1, 0, 1, 0};
        assertEquals(0f, CompassMath.cameraAzimuth(upright), 0.01f);
    }

    @Test
    public void circularSmoothingDoesNotJump() {
        float a = CompassMath.smoothAngle(350f, 10f, 0.5f);
        assertTrue(a < 5f || a > 355f);
        assertEquals(10f, CompassMath.smoothAngle(-1f, 10f, 0.5f), 0.01f);
    }

    @Test
    public void bearingAndRelative() {
        float north = CompassMath.bearingTo(0.0, 0.0, 0.001, 0.0);
        assertTrue(north < 1 || north > 359);
        float east = CompassMath.bearingTo(0.0, 0.0, 0.0, 0.001);
        assertTrue(east > 80 && east < 100);
        assertEquals(20f, CompassMath.relativeBearing(30f, 10f), 0.01f);
        assertEquals(-20f, CompassMath.relativeBearing(350f, 10f), 0.01f);
    }

    @Test
    public void cardinalAndFormat() {
        assertEquals("С", CompassMath.cardinal(0));
        assertEquals("В", CompassMath.cardinal(90));
        assertEquals("Ю", CompassMath.cardinal(180));
        assertEquals("З", CompassMath.cardinal(270));
        assertTrue(CompassMath.format(123).startsWith("123°"));
    }
}
