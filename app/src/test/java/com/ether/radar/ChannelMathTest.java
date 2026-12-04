package com.ether.radar;

import com.ether.radar.core.ChannelMath;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ChannelMathTest {

    @Test
    public void maps24GhzChannels() {
        assertEquals(1, ChannelMath.channelFromFrequency(2412));
        assertEquals(6, ChannelMath.channelFromFrequency(2437));
        assertEquals(11, ChannelMath.channelFromFrequency(2462));
        assertEquals(13, ChannelMath.channelFromFrequency(2472));
        assertEquals(14, ChannelMath.channelFromFrequency(2484));
    }

    @Test
    public void maps5GhzChannels() {
        assertEquals(36, ChannelMath.channelFromFrequency(5180));
        assertEquals(100, ChannelMath.channelFromFrequency(5500));
        assertEquals(149, ChannelMath.channelFromFrequency(5745));
    }

    @Test
    public void maps6GhzChannels() {
        assertEquals(1, ChannelMath.channelFromFrequency(5955));
        assertEquals(37, ChannelMath.channelFromFrequency(6135));
    }

    @Test
    public void bandsAndWidth() {
        assertEquals("2.4 ГГц", ChannelMath.bandFromFrequency(2437));
        assertEquals("5 ГГц", ChannelMath.bandFromFrequency(5180));
        assertEquals("6 ГГц", ChannelMath.bandFromFrequency(5955));
        assertTrue(ChannelMath.is24(2437));
        assertTrue(ChannelMath.is5(5180));
        assertTrue(ChannelMath.is6(5955));
        assertFalse(ChannelMath.is24(5180));

        assertEquals(20, ChannelMath.widthMhz(ChannelMath.WIDTH_20));
        assertEquals(40, ChannelMath.widthMhz(ChannelMath.WIDTH_40));
        assertEquals(80, ChannelMath.widthMhz(ChannelMath.WIDTH_80));
        assertEquals(160, ChannelMath.widthMhz(ChannelMath.WIDTH_160));
        assertEquals(0, ChannelMath.widthMhz(ChannelMath.WIDTH_UNKNOWN));
    }
}
