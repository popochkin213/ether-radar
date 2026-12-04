package com.ether.radar.core;

import android.bluetooth.le.ScanRecord;
import android.util.SparseArray;

import java.util.Locale;

/** Распознавание известных меток по manufacturer data. Без подключения. */
public final class TrackerSignatures {

    private TrackerSignatures() {
    }

    public static String detect(ScanRecord record, String name) {
        if (record != null) {
            SparseArray<byte[]> data = record.getManufacturerSpecificData();
            if (data != null) {
                byte[] apple = data.get(0x004C);
                if (apple != null && apple.length > 0) {
                    // 0x12 — Find My (AirTag и «чужие» метки).
                    // 0x10 — Nearby Info у iPhone/iPad/Watch/Mac, это НЕ метка.
                    if (apple[0] == 0x12) return "APPLE FIND MY";
                }
                if (data.get(0x0075) != null && hasService(record, "fd5a")) {
                    return "SAMSUNG SMARTTAG";
                }
                if (data.get(0x0117) != null) return "TILE";
            }
        }
        if (name != null) {
            String n = name.toLowerCase(Locale.ROOT);
            if (n.contains("airtag") || n.contains("smarttag") || n.contains("tile")
                    || n.contains("chipolo") || n.contains("tracker") || n.contains("метка")) {
                return "МЕТКА";
            }
        }
        return null;
    }

    public static String describeCompany(int id) {
        return VendorDb.companyName(id);
    }

    private static boolean hasService(ScanRecord record, String shortUuid) {
        if (record == null || record.getServiceUuids() == null) return false;
        for (android.os.ParcelUuid p : record.getServiceUuids()) {
            if (p == null || p.getUuid() == null) continue;
            String u = p.getUuid().toString().toLowerCase(java.util.Locale.ROOT);
            if (u.startsWith("0000" + shortUuid)) return true;
        }
        return false;
    }
}
