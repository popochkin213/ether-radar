package com.ether.radar;

import com.ether.radar.core.VendorDb;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VendorDbTest {

    @Test
    public void findsAppleByOui() {
        assertEquals("Apple", VendorDb.fromMac("A4:83:E7:12:34:56"));
        assertEquals("MikroTik", VendorDb.fromMac("64:D1:54:AA:BB:CC"));
    }

    @Test
    public void unknownVendorIsDash() {
        assertEquals("—", VendorDb.fromMac("20:11:22:33:44:55"));
    }

    @Test
    public void randomMacIsDetected() {
        assertTrue(VendorDb.isRandomMac("DA:11:22:33:44:55"));
        assertFalse(VendorDb.isRandomMac("A4:83:E7:12:34:56"));
        assertEquals("СЛУЧАЙНЫЙ MAC", VendorDb.fromMac("DA:11:22:33:44:55"));
    }

    @Test
    public void bleCompanyNames() {
        assertEquals("Apple", VendorDb.companyName(0x004C));
        assertEquals("Samsung", VendorDb.companyName(0x0075));
        assertEquals("Tile", VendorDb.companyName(0x0117));
        assertEquals("0x9999", VendorDb.companyName(0x9999));
    }
}
