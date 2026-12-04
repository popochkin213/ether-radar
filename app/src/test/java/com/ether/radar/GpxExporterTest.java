package com.ether.radar;

import com.ether.radar.core.GeoPoint;
import com.ether.radar.core.GpxExporter;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertTrue;

public class GpxExporterTest {

    @Test
    public void writesTrackPointsAndEscapesName() {
        String gpx = GpxExporter.buildGpx("Дом & улица <тест>", Arrays.asList(
                new GeoPoint(56.49771, 84.97437, 120.0, 8f, 0f, 1_700_000_000_000L),
                new GeoPoint(56.49780, 84.97450, 121.0, 7f, 0f, 1_700_000_004_000L)));

        assertTrue(gpx.startsWith("<?xml version=\"1.0\""));
        assertTrue(gpx.contains("<name>Дом &amp; улица &lt;тест&gt;</name>"));
        assertTrue(gpx.contains("<trkpt lat=\"56.4977100\" lon=\"84.9743700\">"));
        assertTrue(gpx.contains("<time>2023-11-14T"));
        assertTrue(gpx.endsWith("</gpx>\n"));
    }
}
