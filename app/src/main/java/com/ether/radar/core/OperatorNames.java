package com.ether.radar.core;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Имена операторов по MCC/MNC: прошивка может вернуть мусор вместо названия. */
public final class OperatorNames {

    private static final Map<String, String> MAP = new HashMap<>();

    static {
        // Россия
        add("25001", "МТС");
        add("25002", "МегаФон");
        add("25003", "NSS");
        add("25004", "Сибирьтелеком");
        add("25005", "ЕТК");
        add("25007", "SMARTS");
        add("25011", "Yota");
        add("25012", "Байкалвестком");
        add("25013", "Кубань GSM");
        add("25016", "МТС");
        add("25017", "МегаФон");
        add("25020", "Tele2");
        add("25035", "MOTIV");
        add("25039", "Tele2");
        add("25050", "МТС");
        add("25060", "Тинькофф Мобайл");
        add("25062", "СберМобайл");
        add("25099", "Билайн");
        // Казахстан
        add("40101", "Beeline KZ");
        add("40102", "Kcell");
        add("40107", "Altel");
        add("40177", "Tele2 KZ");
    }

    private OperatorNames() {
    }

    private static void add(String code, String name) {
        MAP.put(code, name);
    }

    public static String resolve(String mccMnc, String networkName, String simName) {
        String code = mccMnc == null ? "" : mccMnc.trim().replace("-", "").replace(" ", "");
        String mapped = MAP.get(code);
        if (mapped != null) return mapped;
        if (isMeaningful(networkName)) return networkName.trim();
        if (isMeaningful(simName)) return simName.trim();
        return "—";
    }

    public static String code(String mccMnc) {
        return mccMnc == null ? "" : mccMnc.trim().toUpperCase(Locale.ROOT);
    }

    private static boolean isMeaningful(String s) {
        return s != null && !s.trim().isEmpty()
                && !"null".equalsIgnoreCase(s.trim())
                && !"puki".equalsIgnoreCase(s.trim());
    }
}
