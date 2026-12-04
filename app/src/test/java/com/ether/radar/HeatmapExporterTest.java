package com.ether.radar;

import com.ether.radar.core.GeoPoint;
import com.ether.radar.core.HeatmapExporter;
import com.ether.radar.core.RfPoint;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertTrue;

public class HeatmapExporterTest {

    private final List<RfPoint> points = Arrays.asList(
            new RfPoint(56.4977, 84.9743, -55, 0, "Home, 5G", 1L),
            new RfPoint(56.4978, 84.9744, -80, 1, "Tag", 2L),
            new RfPoint(56.4979, 84.9745, -95, 2, "LTE", 3L));
    private final List<GeoPoint> track = Arrays.asList(
            new GeoPoint(56.4977, 84.9743, 0, 5, 0, 1L),
            new GeoPoint(56.4978, 84.9744, 0, 5, 0, 2L));

    @Test
    public void geoJsonHasFeaturesAndTrack() {
        String json = HeatmapExporter.geoJson(points, track);
        assertTrue(json.startsWith("{\"type\":\"FeatureCollection\""));
        assertTrue(json.contains("\"LineString\""));
        assertTrue(json.contains("\"rssi\":-55"));
        assertTrue(json.contains("\"kind\":\"BLE\""));
        assertTrue(json.contains("\"Home, 5G\""));
    }

    @Test
    public void csvEscapesNames() {
        String csv = HeatmapExporter.csv(points);
        assertTrue(csv.startsWith("time,kind,name,rssi"));
        assertTrue(csv.contains("\"Home, 5G\""));
        assertTrue(csv.contains("84.9743000"));
    }
}
