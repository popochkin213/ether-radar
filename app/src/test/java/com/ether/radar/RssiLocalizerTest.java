package com.ether.radar;

import com.ether.radar.core.HuntSession;
import com.ether.radar.core.RssiLocalizer;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class RssiLocalizerTest {

    @Test
    public void estimatesNearSyntheticTarget() {
        double targetLat = 56.4977;
        double targetLon = 84.9743;
        List<HuntSession.Sample> samples = new ArrayList<>();
        double[][] points = {
                {56.49760, 84.97430}, {56.49780, 84.97430},
                {56.49770, 84.97410}, {56.49770, 84.97450},
                {56.49755, 84.97415}, {56.49790, 84.97445},
                {56.49785, 84.97415}, {56.49760, 84.97450}
        };
        int tx = -59;
        long ts = 1000;
        for (double[] p : points) {
            double d = RssiLocalizer.distanceMeters(targetLat, targetLon, p[0], p[1]);
            int rssi = (int) Math.round(tx - 20 * Math.log10(Math.max(0.3, d)));
            samples.add(new HuntSession.Sample(ts++, rssi, p[0], p[1], 3f, false));
        }
        RssiLocalizer.Estimate e = RssiLocalizer.estimate(samples, tx);
        assertNotNull(e);
        assertTrue(e.samples == 8);
        assertTrue(RssiLocalizer.distanceMeters(targetLat, targetLon, e.lat, e.lon) < 8);
        assertTrue(e.radiusMeters > 0);
    }

    @Test
    public void notEnoughPointsMeansNoEstimate() {
        List<HuntSession.Sample> samples = new ArrayList<>();
        samples.add(new HuntSession.Sample(1, -60, 56.0, 84.0, 5f, false));
        assertTrue(RssiLocalizer.estimate(samples, -59) == null);
    }
}
