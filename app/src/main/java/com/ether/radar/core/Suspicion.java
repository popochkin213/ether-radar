package com.ether.radar.core;

import java.util.Locale;

/** Оценка «насколько объект похож на хвост/метку». Это эвристика, не приговор. */
public final class Suspicion {

    public final int score;
    public final String level;
    public final String reason;

    private Suspicion(int score, String level, String reason) {
        this.score = score;
        this.level = level;
        this.reason = reason;
    }

    public static Suspicion of(BleDevice d) {
        if (d == null) return new Suspicion(0, "ФОН", "нет данных");
        int score = 0;
        StringBuilder reason = new StringBuilder();
        if (d.isBeacon()) {
            return new Suspicion(5, "МАЯК", "маяк ЭФИРА, не слежка");
        }
        if (d.trackerKind != null) {
            score += 60;
            reason.append("сигнатура ").append(d.trackerKind);
        }
        if (d.followed) {
            score += 35;
            if (reason.length() > 0) reason.append(" · ");
            reason.append(d.followReason == null ? "ходит за тобой" : d.followReason);
        }
        String name = d.displayName().toLowerCase(Locale.ROOT);
        if (name.contains("airtag") || name.contains("tile") || name.contains("smarttag")
                || name.contains("tracker") || name.contains("метка")) {
            score += 15;
            if (reason.length() == 0) reason.append("имя похоже на метку");
        }
        if (d.sightings >= 20 && System.currentTimeMillis() - d.lastSeen < 600_000) {
            score += 10;
            if (reason.length() == 0) reason.append("долго в эфире рядом");
        }
        if ("—".equals(d.vendor) && d.randomAddress) {
            score += 5;
        }
        score = Math.max(0, Math.min(100, score));
        if (reason.length() == 0) reason.append("явных признаков нет");
        return new Suspicion(score, level(score), reason.toString());
    }

    public static Suspicion rough(String type, boolean tracker, boolean followed, String why) {
        int score = 0;
        if (tracker) score += 60;
        if (followed) score += 35;
        if (NearbyItem.TRACKER.equals(type)) score = Math.max(score, 70);
        if (NearbyItem.PHONE.equals(type) && !followed && !tracker) score = Math.max(score, 10);
        score = Math.max(0, Math.min(100, score));
        return new Suspicion(score, level(score),
                why == null || why.isEmpty() ? "оценка по типу сигнала" : why);
    }

    public static String level(int score) {
        if (score >= 80) return "КРИТИЧНО";
        if (score >= 50) return "ПОДОЗРИТЕЛЬНО";
        if (score >= 20) return "ВНИМАНИЕ";
        return "ФОН";
    }

    public String line() {
        return "ПОДОЗРИТЕЛЬНОСТЬ " + score + "/100 · " + level;
    }
}
