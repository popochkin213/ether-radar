package com.ether.radar.core;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Небольшая офлайн-база производителей по первым трём байтам MAC и company ID BLE. */
public final class VendorDb {

    private static final Map<String, String> OUI = new HashMap<>();
    private static final Map<Integer, String> COMPANY = new HashMap<>();

    static {
        // Apple
        add("000393", "Apple"); add("000A27", "Apple"); add("000A95", "Apple");
        add("001B63", "Apple"); add("001EC2", "Apple"); add("002500", "Apple");
        add("3C15C2", "Apple"); add("68AB1E", "Apple"); add("A483E7", "Apple");
        add("F01898", "Apple"); add("8C8590", "Apple"); add("DCA904", "Apple");
        add("705681", "Apple"); add("F0DBE2", "Apple"); add("9C207B", "Apple");
        // Samsung
        add("0012FB", "Samsung"); add("001599", "Samsung"); add("001D25", "Samsung");
        add("3423BA", "Samsung"); add("5C0A5B", "Samsung"); add("781FDB", "Samsung");
        add("C819F7", "Samsung"); add("E8508B", "Samsung"); add("F409D8", "Samsung");
        // Xiaomi
        add("009EC8", "Xiaomi"); add("286C07", "Xiaomi"); add("34CE00", "Xiaomi");
        add("508F4C", "Xiaomi"); add("64B473", "Xiaomi"); add("7811DC", "Xiaomi");
        add("8CBEBE", "Xiaomi"); add("F8A45F", "Xiaomi");
        // Huawei
        add("00E0FC", "Huawei"); add("04BD70", "Huawei"); add("20F3A3", "Huawei");
        add("4846FB", "Huawei"); add("5C7D5E", "Huawei"); add("70723C", "Huawei");
        add("8853D4", "Huawei"); add("E0247F", "Huawei");
        // TP-Link
        add("002719", "TP-Link"); add("14CC20", "TP-Link"); add("30DE4B", "TP-Link");
        add("50C7BF", "TP-Link"); add("6032B1", "TP-Link"); add("A42BB0", "TP-Link");
        add("C006C3", "TP-Link"); add("EC086B", "TP-Link");
        // MikroTik
        add("000C42", "MikroTik"); add("2CC81B", "MikroTik"); add("488F5A", "MikroTik");
        add("64D154", "MikroTik"); add("744D28", "MikroTik"); add("CC2DE0", "MikroTik");
        add("D4CA6D", "MikroTik"); add("E48D8C", "MikroTik");
        // ASUS
        add("001BFC", "ASUS"); add("04D4C4", "ASUS"); add("08606E", "ASUS");
        add("1C872C", "ASUS"); add("2C56DC", "ASUS"); add("38D547", "ASUS");
        add("50465D", "ASUS"); add("AC9E17", "ASUS");
        // Intel
        add("001B21", "Intel"); add("00216A", "Intel"); add("3413E8", "Intel");
        add("3C970E", "Intel"); add("4851B7", "Intel"); add("5C514F", "Intel");
        add("7C7A91", "Intel"); add("94659C", "Intel");
        // Cisco
        add("00000C", "Cisco"); add("001AA1", "Cisco"); add("002497", "Cisco");
        add("2C3F38", "Cisco"); add("5897BD", "Cisco"); add("70695A", "Cisco");
        add("A46C2A", "Cisco"); add("F40F1B", "Cisco");
        // Google / Nest
        add("001A11", "Google"); add("3C5AB4", "Google"); add("546009", "Google");
        add("6CADF8", "Google"); add("94EB2C", "Google"); add("A47733", "Google");
        add("F4F5D8", "Google"); add("F88FCA", "Google");
        // Прочее
        add("0016EA", "Intel");
        add("001A7D", "D-Link"); add("1CBDB9", "D-Link"); add("340804", "D-Link");
        add("0024B2", "Netgear"); add("20E52A", "Netgear"); add("A040A0", "Netgear");
        add("0026F2", "Netgear"); add("44944A", "Netgear");
        add("0418D6", "Ubiquiti"); add("24A43C", "Ubiquiti"); add("44D9E7", "Ubiquiti");
        add("68D79A", "Ubiquiti"); add("74ACB9", "Ubiquiti"); add("F09FC2", "Ubiquiti");
        add("001392", "Ruckus"); add("2C5D93", "Ruckus"); add("C4015C", "Ruckus");
        add("001A1E", "Aruba"); add("24DEC6", "Aruba"); add("6CF37F", "Aruba");
        add("001349", "Zyxel"); add("5CF4AB", "Zyxel"); add("B0B2DC", "Zyxel");
        add("00089F", "Keenetic"); add("50FF20", "Keenetic"); add("9C5322", "Keenetic");
        add("C83A35", "Tenda"); add("D8329A", "Tenda"); add("F4B5AA", "Tenda");
        add("001C10", "Cisco-Linksys"); add("0023B2", "Realtek"); add("00E04C", "Realtek");
        add("240AC4", "Espressif"); add("3C6105", "Espressif"); add("84F3EB", "Espressif");
        add("B4E62D", "Espressif"); add("CC50E3", "Espressif"); add("D8A01D", "Espressif");
        add("B827EB", "Raspberry Pi"); add("DCA632", "Raspberry Pi"); add("E45F01", "Raspberry Pi");
        add("001A8A", "Sony"); add("30F9ED", "Sony"); add("78543C", "Sony");
        add("001E75", "LG"); add("10F96F", "LG"); add("A816B2", "LG");
        add("0012D1", "Texas Instruments"); add("0017E9", "Texas Instruments");
        add("000E8F", "Sercomm"); add("001DD3", "Sercomm");
        add("001B11", "D-Link"); add("001CF0", "D-Link");
        add("0022B0", "D-Link"); add("1CBDB9", "D-Link");
        add("F02765", "Murata"); add("FCECDA", "Murata");
        add("0018E7", "Cameo"); add("0024E4", "Withings");
        add("000D93", "Apple");
        add("001CB3", "Apple");
        add("0026BB", "Apple");
        add("003EE1", "Apple");
        add("04F13E", "Apple");
        add("086D41", "Apple");
        add("0C3021", "Apple");
        add("109ADD", "Apple");
        add("18AF61", "Apple");
        add("1CABA7", "Apple");
        add("20C9D0", "Apple");
        add("28CFE9", "Apple");
        add("30F7C5", "Apple");
        add("34363B", "Apple");
        add("40A6D9", "Apple");
        add("44D884", "Apple");
        add("48437C", "Apple");
        add("50EAD6", "Apple");
        add("5855CA", "Apple");
        add("60FACD", "Apple");
        add("64B9E8", "Apple");
        add("6C709F", "Apple");
        add("70DEE2", "Apple");
        add("78CA39", "Apple");
        add("7CD1C3", "Apple");
        add("84FCFE", "Apple");
        add("88C663", "Apple");
        add("90B21F", "Apple");
        add("98E0D9", "Apple");
        add("9C04EB", "Apple");
        add("A45E60", "Apple");
        add("A8667F", "Apple");
        add("AC293A", "Apple");
        add("B065BD", "Apple");
        add("B8C75D", "Apple");
        add("BC52B7", "Apple");
        add("C42C03", "Apple");
        add("C82A14", "Apple");
        add("D02598", "Apple");
        add("D83062", "Apple");
        add("E0B9BA", "Apple");
        add("E4CE8F", "Apple");
        add("E8802E", "Apple");
        add("F0B479", "Apple");
        add("F45C89", "Apple");
        add("F82793", "Apple");

        COMPANY.put(0x004C, "Apple");
        COMPANY.put(0x0075, "Samsung");
        COMPANY.put(0x0117, "Tile");
        COMPANY.put(0x00E0, "Google");
        COMPANY.put(0x0006, "Microsoft");
        COMPANY.put(0x0059, "Nordic");
        COMPANY.put(0x00E7, "Huawei");
    }

    private VendorDb() {
    }

    private static void add(String prefix, String vendor) {
        OUI.put(prefix.toUpperCase(Locale.ROOT), vendor);
    }

    public static String fromMac(String mac) {
        if (mac == null) return "—";
        String clean = mac.replace(":", "").replace("-", "").toUpperCase(Locale.ROOT);
        if (clean.length() < 6) return "—";
        if (isRandomMac(clean)) return "СЛУЧАЙНЫЙ MAC";
        String vendor = OUI.get(clean.substring(0, 6));
        return vendor == null ? "—" : vendor;
    }

    public static boolean isRandomMac(String mac) {
        if (mac == null) return false;
        String clean = mac.replace(":", "").replace("-", "");
        if (clean.length() < 2) return false;
        try {
            int first = Integer.parseInt(clean.substring(0, 2), 16);
            return (first & 0x02) != 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static String companyName(int companyId) {
        String name = COMPANY.get(companyId & 0xFFFF);
        if (name != null) return name;
        return String.format(Locale.US, "0x%04X", companyId & 0xFFFF);
    }
}
