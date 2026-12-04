package com.ether.radar.core;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Локальная база: места по отпечатку эфира и наблюдения за BLE-устройствами. */
public final class EtherDb extends SQLiteOpenHelper {

    private static final String NAME = "ether.db";
    private static final int VERSION = 1;

    public EtherDb(Context context) {
        super(context.getApplicationContext(), NAME, null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE places ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "name TEXT NOT NULL,"
                + "fp TEXT NOT NULL,"
                + "created INTEGER NOT NULL,"
                + "last_seen INTEGER NOT NULL,"
                + "visits INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE TABLE sightings ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "address TEXT NOT NULL,"
                + "name TEXT,"
                + "kind TEXT,"
                + "place_id INTEGER NOT NULL DEFAULT 0,"
                + "rssi INTEGER NOT NULL,"
                + "ts INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_sight_address ON sightings(address)");
        db.execSQL("CREATE INDEX idx_sight_ts ON sightings(ts)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Первая версия. Будущие миграции — здесь.
    }

    public Place matchPlace(Set<String> fp) {
        if (fp == null || fp.size() < 2) return null;
        Place best = null;
        double bestScore = 0;
        for (Place p : places()) {
            Set<String> other = PlaceMatcher.parse(p.fingerprint);
            if (!PlaceMatcher.matches(fp, other)) continue;
            double score = PlaceMatcher.overlap(fp, other);
            if (score > bestScore) {
                bestScore = score;
                best = p;
            }
        }
        return best;
    }

    public Place createPlace(Set<String> fp) {
        long now = System.currentTimeMillis();
        int n = placeCount() + 1;
        String name = "ТОЧКА " + n;
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("fp", PlaceMatcher.fingerprint(fp));
        v.put("created", now);
        v.put("last_seen", now);
        v.put("visits", 1);
        long id = getWritableDatabase().insert("places", null, v);
        return new Place(id, name, PlaceMatcher.fingerprint(fp), now, now, 1);
    }

    public int placeCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM places", null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public void touchPlace(long id) {
        long now = System.currentTimeMillis();
        getWritableDatabase().execSQL(
                "UPDATE places SET visits = visits + CASE WHEN ? - last_seen > 300000 THEN 1 ELSE 0 END,"
                        + " last_seen = ? WHERE id = ?",
                new Object[]{now, now, id});
    }

    public void renamePlace(long id, String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        getWritableDatabase().update("places", v, "id = ?", new String[]{String.valueOf(id)});
    }

    public List<Place> places() {
        List<Place> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("places", null, null, null,
                null, null, "last_seen DESC")) {
            while (c.moveToNext()) {
                out.add(new Place(
                        c.getLong(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("name")),
                        c.getString(c.getColumnIndexOrThrow("fp")),
                        c.getLong(c.getColumnIndexOrThrow("created")),
                        c.getLong(c.getColumnIndexOrThrow("last_seen")),
                        c.getInt(c.getColumnIndexOrThrow("visits"))));
            }
        }
        return out;
    }

    public void addSighting(String address, String name, String kind, long placeId,
                            int rssi, long ts) {
        ContentValues v = new ContentValues();
        v.put("address", address);
        v.put("name", name);
        v.put("kind", kind);
        v.put("place_id", placeId);
        v.put("rssi", rssi);
        v.put("ts", ts);
        getWritableDatabase().insert("sightings", null, v);
    }

    public List<TrackerRules.Stat> trackerStats(long since) {
        List<TrackerRules.Stat> out = new ArrayList<>();
        String sql = "SELECT address, COALESCE(MAX(name),''), COALESCE(MAX(kind),''),"
                + " COUNT(DISTINCT CASE WHEN place_id > 0 THEN place_id END),"
                + " COUNT(*), MAX(rssi), MIN(ts), MAX(ts)"
                + " FROM sightings WHERE ts >= ? GROUP BY address";
        try (Cursor c = getReadableDatabase().rawQuery(sql,
                new String[]{String.valueOf(since)})) {
            while (c.moveToNext()) {
                String kind = c.getString(2);
                out.add(new TrackerRules.Stat(
                        c.getString(0),
                        c.getString(1),
                        kind == null || kind.isEmpty() ? null : kind,
                        c.getInt(3),
                        c.getInt(4),
                        c.getInt(5),
                        c.getLong(6),
                        c.getLong(7)));
            }
        }
        return out;
    }

    public void prune(long before) {
        getWritableDatabase().delete("sightings", "ts < ?",
                new String[]{String.valueOf(before)});
    }

    public String describeCount() {
        return String.format(Locale.US, "%d мест", placeCount());
    }
}
