package com.ether.radar.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.wifi.ScanResult;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Центральный движок ЭФИРА. Все изменения состояния — на главном потоке,
 * база и тяжёлые разборы — в одном фоновом потоке.
 */
public final class EtherEngine {

    public interface Listener {
        void onEtherUpdate();
    }

    public static final int PROFILE_TURBO = 0;
    public static final int PROFILE_BALANCED = 1;
    public static final int PROFILE_SAVER = 2;
    public static final int PROFILE_AUTO = 3;

    private static volatile EtherEngine instance;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ether-io");
        t.setDaemon(true);
        return t;
    });
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final EtherDb db;
    private final SharedPreferences prefs;
    private final BeaconBroadcaster beacon;
    private final ReplyBroadcaster replyBroadcaster;
    private String lastReplyText;
    private long lastReplyAt;
    private long lastBleAt;
    private int profile;

    private final WifiScanner wifiScanner;
    private final BleScanner bleScanner;
    private final CellScanner cellScanner;
    private final GpsTracker gpsTracker;

    private final Map<String, WifiNetwork> wifiMap = new LinkedHashMap<>();
    private final Map<String, BleDevice> bleMap = new LinkedHashMap<>();
    private final List<CellTower> cells = new ArrayList<>();
    private final Set<String> seenWifi = new HashSet<>();
    private final Set<String> seenBle = new HashSet<>();
    private final Set<String> ignored = new HashSet<>();
    private final Set<String> flagged = new HashSet<>();
    private final ArrayDequeEvents events = new ArrayDequeEvents();
    private final List<GeoPoint> track = new ArrayList<>();
    private final List<Place> placesCache = new ArrayList<>();
    private final Map<String, Long> lastSighting = new HashMap<>();
    private final List<RfPoint> rfPoints = new ArrayList<>();
    private final Map<String, Long> lastRfPointAt = new HashMap<>();
    private long lastWifiRfAt;
    private long lastCellRfAt;
    private int gnssVisible;
    private int gnssUsed;
    private boolean gnssFix;
    private boolean moving;
    private long lastMoveAt;
    private final AtomicBoolean trackerCheckRunning = new AtomicBoolean(false);
    private final java.util.ArrayDeque<Long> pulses = new java.util.ArrayDeque<>();
    private volatile int pulseRate;

    private Place currentPlace;
    private GeoPoint lastGeo;
    private Set<String> pendingFp;
    private long sessionStart;
    private long lastStartAt;
    private long lastStopAt;
    private double distanceMeters;
    private boolean started;
    private boolean recording;
    private boolean placeBusy;
    private boolean notifyScheduled;
    private boolean hasSession;
    private String lastWifiError;
    private String lastBleError;
    private volatile int liveSignalCount;
    private volatile int liveStrongest = -127;

    private final Runnable wifiTick = new Runnable() {
        @Override
        public void run() {
            if (!started) return;
            if (!bleScanner.isStarted()) {
                bleScanner.start();
            }
            wifiScanner.requestScan();
            updateLiveLevels();
            scheduleNotify();
            main.postDelayed(this, wifiScanInterval());
        }
    };

    private final Runnable bleWatchdogTick = new Runnable() {
        @Override
        public void run() {
            if (!started) return;
            long now = System.currentTimeMillis();
            if (lastBleAt > 0 && now - lastBleAt > watchdogThreshold()) {
                lastBleAt = now;
                bleScanner.restart();
            }
            main.postDelayed(this, watchdogInterval());
        }
    };

    private final Runnable wifiCacheTick = new Runnable() {
        @Override
        public void run() {
            if (!started) return;
            wifiScanner.refreshCached();
            main.postDelayed(this, wifiCacheInterval());
        }
    };

    private final Runnable cellTick = new Runnable() {
        @Override
        public void run() {
            if (!started) return;
            cellScanner.scan();
            main.postDelayed(this, cellInterval());
        }
    };

    private final Runnable trackerTick = new Runnable() {
        @Override
        public void run() {
            if (!started) return;
            checkTrackers();
            main.postDelayed(this, trackerInterval());
        }
    };

    private final Runnable notifyRunnable = new Runnable() {
        @Override
        public void run() {
            notifyScheduled = false;
            dispatch();
        }
    };

    private EtherEngine(Context context) {
        this.app = context.getApplicationContext();
        this.prefs = app.getSharedPreferences("ether", Context.MODE_PRIVATE);
        this.profile = prefs.getInt("scanProfile", PROFILE_AUTO);
        if (profile < PROFILE_TURBO || profile > PROFILE_AUTO) profile = PROFILE_AUTO;
        this.ignored.addAll(prefs.getStringSet("ignored", Collections.<String>emptySet()));
        this.db = new EtherDb(app);
        this.replyBroadcaster = new ReplyBroadcaster(app, new ReplyBroadcaster.Callback() {
            @Override
            public void onStarted() {
                addEvent(Event.NEW, "ОТВЕТ УШЁЛ В ЭФИР · 1 МИН");
                scheduleNotify();
            }

            @Override
            public void onStopped() {
                addEvent(Event.INFO, "ОТВЕТ В МАЯКЕ ЗАВЕРШЁН");
                scheduleNotify();
            }

            @Override
            public void onError(String message) {
                addEvent(Event.WARN, "ОТВЕТ · " + message);
                scheduleNotify();
            }
        });

        this.beacon = new BeaconBroadcaster(app, new BeaconBroadcaster.Callback() {
            @Override
            public void onStarted(String message) {
                addEvent(Event.NEW, "МАЯК В ЭФИРЕ · " + message);
                scheduleNotify();
            }

            @Override
            public void onStopped() {
                addEvent(Event.INFO, "МАЯК ВЫКЛЮЧЕН");
                scheduleNotify();
            }

            @Override
            public void onError(String message) {
                addEvent(Event.WARN, "МАЯК · " + message);
                scheduleNotify();
            }
        });

        this.wifiScanner = new WifiScanner(app, new WifiScanner.Callback() {
            @Override
            public void onWifi(List<ScanResult> results, boolean cached) {
                handleWifi(results);
            }

            @Override
            public void onWifiError(String message) {
                scannerError("WI-FI", message, true);
            }
        });

        this.bleScanner = new BleScanner(app, new BleScanner.Callback() {
            @Override
            public void onBle(BleScanner.Hit hit) {
                handleBle(hit);
            }

            @Override
            public void onBleError(String message) {
                scannerError("BLE", message, false);
            }
        });

        this.cellScanner = new CellScanner(app, new CellScanner.Callback() {
            @Override
            public void onCells(List<CellTower> list) {
                cells.clear();
                cells.addAll(list);
                if (lastGeo != null && !list.isEmpty()) {
                    long nowPoint = System.currentTimeMillis();
                    if (nowPoint - lastCellRfAt > 30_000) {
                        lastCellRfAt = nowPoint;
                        CellTower c = list.get(0);
                        addRfPoint(c.dbm, 2, c.type + " · " + c.operator, nowPoint);
                    }
                }
                updateLiveLevels();
                scheduleNotify();
            }
        });

        this.gpsTracker = new GpsTracker(app, new GpsTracker.Callback() {
            @Override
            public void onLocation(GeoPoint point) {
                handleLocation(point);
            }

            @Override
            public void onGnss(int visible, int used, boolean fix) {
                gnssVisible = visible;
                gnssUsed = used;
                gnssFix = fix;
                scheduleNotify();
            }
        });
    }

    public static EtherEngine get(Context context) {
        EtherEngine local = instance;
        if (local == null) {
            synchronized (EtherEngine.class) {
                local = instance;
                if (local == null) {
                    local = new EtherEngine(context);
                    instance = local;
                }
            }
        }
        return local;
    }

    public void addListener(Listener listener) {
        if (listener == null) return;
        listeners.addIfAbsent(listener);
        main.post(listener::onEtherUpdate);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public void start() {
        if (started) return;
        long now = System.currentTimeMillis();
        if (hasSession && lastStopAt > 0 && now - lastStopAt > 60_000) {
            addEvent(Event.INFO, "СКАНИРОВАНИЕ ВОЗОБНОВЛЕНО");
        }
        started = true;
        lastStartAt = now;
        if (!hasSession) {
            hasSession = true;
            sessionStart = now;
            track.clear();
            distanceMeters = 0;
            seenWifi.clear();
            seenBle.clear();
            flagged.clear();
            events.clear();
            addEvent(Event.INFO, "РАДАР ВКЛЮЧЁН · ПАССИВНЫЙ РЕЖИМ");
            io.execute(() -> {
                db.prune(System.currentTimeMillis() - 3L * 24 * 60 * 60 * 1000);
                List<Place> places = db.places();
                main.post(() -> {
                    placesCache.clear();
                    placesCache.addAll(places);
                    scheduleNotify();
                });
            });
        }
        wifiScanner.start();
        bleScanner.setScanMode(profileScanMode());
        bleScanner.start();
        cellScanner.scan();
        gpsTracker.start();
        main.removeCallbacks(wifiTick);
        main.removeCallbacks(wifiCacheTick);
        main.removeCallbacks(bleWatchdogTick);
        main.removeCallbacks(cellTick);
        main.removeCallbacks(trackerTick);
        lastBleAt = System.currentTimeMillis();
        main.postDelayed(wifiTick, wifiScanInterval());
        main.postDelayed(wifiCacheTick, wifiCacheInterval());
        main.postDelayed(bleWatchdogTick, watchdogInterval());
        main.postDelayed(cellTick, cellInterval());
        main.postDelayed(trackerTick, trackerInterval());
        updateLiveLevels();
        notifyNow();
    }

    public void stop() {
        if (!started) return;
        started = false;
        wifiScanner.stop();
        bleScanner.stop();
        gpsTracker.stop();
        beacon.stop();
        replyBroadcaster.stop();
        main.removeCallbacks(wifiTick);
        main.removeCallbacks(wifiCacheTick);
        main.removeCallbacks(bleWatchdogTick);
        main.removeCallbacks(cellTick);
        main.removeCallbacks(trackerTick);
        main.removeCallbacks(notifyRunnable);
        notifyScheduled = false;
        lastStopAt = System.currentTimeMillis();
        if (lastStopAt - lastStartAt > 30_000) {
            addEvent(Event.INFO, "РАДАР НА ПАУЗЕ");
        }
        dispatch();
    }

    public boolean isStarted() {
        return started;
    }

    public boolean isRecording() {
        return recording;
    }

    public boolean rescanWifi() {
        return wifiScanner.requestScan();
    }

    public void retryRadios() {
        if (!started) return;
        if (!bleScanner.isStarted()) bleScanner.start();
        wifiScanner.requestScan();
    }

    public int profile() {
        return profile;
    }

    public static String profileLabel(int profile) {
        if (profile == PROFILE_TURBO) return "ТУРБО";
        if (profile == PROFILE_SAVER) return "ЭКОНОМ";
        if (profile == PROFILE_AUTO) return "АВТО · GPS";
        return "БАЛАНС";
    }

    public void setProfile(int newProfile) {
        if (newProfile < PROFILE_TURBO || newProfile > PROFILE_AUTO
                || newProfile == profile) return;
        profile = newProfile;
        prefs.edit().putInt("scanProfile", profile).apply();
        bleScanner.setScanMode(profileScanMode());
        rescheduleTicks();
        if (started) {
            addEvent(Event.INFO, "РЕЖИМ СКАНА · " + profileLabel(profile));
            scheduleNotify();
        }
    }

    private void rescheduleTicks() {
        main.removeCallbacks(wifiTick);
        main.removeCallbacks(wifiCacheTick);
        main.removeCallbacks(cellTick);
        main.removeCallbacks(trackerTick);
        main.removeCallbacks(bleWatchdogTick);
        if (!started) return;
        main.postDelayed(wifiTick, wifiScanInterval());
        main.postDelayed(wifiCacheTick, wifiCacheInterval());
        main.postDelayed(cellTick, cellInterval());
        main.postDelayed(trackerTick, trackerInterval());
        main.postDelayed(bleWatchdogTick, watchdogInterval());
    }

    private int effectiveProfile() {
        if (profile != PROFILE_AUTO) return profile;
        return moving ? PROFILE_TURBO : PROFILE_BALANCED;
    }

    private int profileScanMode() {
        return effectiveProfile() == PROFILE_SAVER
                ? android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_POWER
                : android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY;
    }

    private int wifiScanInterval() {
        return effectiveProfile() == PROFILE_TURBO ? 25_000
                : effectiveProfile() == PROFILE_SAVER ? 60_000 : 30_000;
    }

    private int wifiCacheInterval() {
        return effectiveProfile() == PROFILE_TURBO ? 2_000
                : effectiveProfile() == PROFILE_SAVER ? 15_000 : 5_000;
    }

    private int cellInterval() {
        return effectiveProfile() == PROFILE_TURBO ? 8_000
                : effectiveProfile() == PROFILE_SAVER ? 60_000 : 30_000;
    }

    private int trackerInterval() {
        return effectiveProfile() == PROFILE_TURBO ? 8_000
                : effectiveProfile() == PROFILE_SAVER ? 30_000 : 15_000;
    }

    private int watchdogInterval() {
        return effectiveProfile() == PROFILE_TURBO ? 6_000
                : effectiveProfile() == PROFILE_SAVER ? 30_000 : 15_000;
    }

    private long watchdogThreshold() {
        return effectiveProfile() == PROFILE_TURBO ? 10_000
                : effectiveProfile() == PROFILE_SAVER ? 45_000 : 25_000;
    }

    private long notifyDelay() {
        return effectiveProfile() == PROFILE_TURBO ? 200
                : effectiveProfile() == PROFILE_SAVER ? 1_000 : 450;
    }

    public ExecutorService io() {
        return io;
    }

    public int signalCount() {
        return liveSignalCount;
    }

    public int strongestRssi() {
        return liveStrongest;
    }

    public void startRecording() {
        if (recording) return;
        recording = true;
        track.clear();
        distanceMeters = 0;
        if (lastGeo != null) track.add(lastGeo);
        addEvent(Event.INFO, "ЗАПИСЬ МАРШРУТА НАЧАТА");
        notifyNow();
    }

    public void stopRecording() {
        if (!recording) return;
        recording = false;
        addEvent(Event.INFO, "ЗАПИСЬ ОСТАНОВЛЕНА · " + distanceLabel(distanceMeters));
        notifyNow();
    }

    public void toggleRecording() {
        if (recording) stopRecording();
        else startRecording();
    }

    public boolean renameCurrentPlace(String name) {
        Place p = currentPlace;
        if (p == null) return false;
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) return false;
        if (trimmed.length() > 32) trimmed = trimmed.substring(0, 32);
        final String finalName = trimmed;
        p.name = finalName;
        final long id = p.id;
        io.execute(() -> {
            db.renamePlace(id, finalName);
            refreshPlaces();
        });
        addEvent(Event.NEW, "МЕСТО ПЕРЕИМЕНОВАНО · " + finalName);
        scheduleNotify();
        return true;
    }

    public boolean startBeacon(String message) {
        return startBeacon(message, 5);
    }

    public boolean startBeacon(String message, int minutes) {
        boolean ok = beacon.start(message, minutes);
        if (ok) {
            addEvent(Event.INFO, "МАЯК ВКЛЮЧАЕТСЯ · " + minutes + " МИН");
            scheduleNotify();
        }
        return ok;
    }

    public void stopBeacon() {
        beacon.stop();
        scheduleNotify();
    }

    public boolean sendBeaconReply(String message) {
        boolean ok = replyBroadcaster.start(message);
        if (ok) {
            addEvent(Event.INFO, "ОТПРАВЛЯЮ ОТВЕТ В МАЯК");
            scheduleNotify();
        }
        return ok;
    }

    public boolean isBeaconActive() {
        return beacon.isRunning();
    }

    public String beaconMessage() {
        return beacon.message();
    }

    public void ignoreDevice(String address) {
        if (address == null) return;
        ignored.add(address);
        flagged.remove(address);
        prefs.edit().putStringSet("ignored", new HashSet<>(ignored)).apply();
        BleDevice d = bleMap.get(address);
        if (d != null) {
            d.followed = false;
            d.followReason = null;
        }
        addEvent(Event.INFO, "УСТРОЙСТВО ПОМЕЧЕНО КАК СВОЁ · " + address);
        scheduleNotify();
    }

    public List<GeoPoint> trackCopy() {
        return new ArrayList<>(track);
    }

    public List<Place> placesCopy() {
        return new ArrayList<>(placesCache);
    }

    public List<RfPoint> rfPointsCopy() {
        return new ArrayList<>(rfPoints);
    }

    public void clearRfPoints() {
        rfPoints.clear();
        lastRfPointAt.clear();
        addEvent(Event.INFO, "КАРТА СИГНАЛА ОЧИЩЕНА");
        scheduleNotify();
    }

    public Snapshot snapshot() {
        refreshPulseRate();
        List<WifiNetwork> wifi = new ArrayList<>(wifiMap.values());
        Collections.sort(wifi, new Comparator<WifiNetwork>() {
            @Override
            public int compare(WifiNetwork a, WifiNetwork b) {
                return Integer.compare(b.rssi, a.rssi);
            }
        });
        List<BleDevice> ble = new ArrayList<>(bleMap.values());
        Collections.sort(ble, new Comparator<BleDevice>() {
            @Override
            public int compare(BleDevice a, BleDevice b) {
                if (a.followed != b.followed) return a.followed ? -1 : 1;
                return Integer.compare(b.rssi, a.rssi);
            }
        });
        List<CellTower> cellList = new ArrayList<>(cells);
        Collections.sort(cellList, new Comparator<CellTower>() {
            @Override
            public int compare(CellTower a, CellTower b) {
                return Integer.compare(b.dbm, a.dbm);
            }
        });
        List<Place> places = new ArrayList<>(placesCache);
        List<Event> log = events.newestFirst();
        return new Snapshot(wifi, ble, cellList, places, log, currentPlace, lastGeo,
                started, recording, track.size(), distanceMeters, sessionStart,
                seenWifi.size(), seenBle.size(), flagged.size(),
                beacon.isRunning(), beacon.message(), beacon.minutes(), pulseRate,
                gnssVisible, gnssUsed, gnssFix);
    }

    private void handleWifi(List<ScanResult> results) {
        if (!started) return;
        long now = System.currentTimeMillis();
        Map<String, WifiNetwork> temp = new LinkedHashMap<>();
        for (ScanResult r : results) {
            if (r == null || r.BSSID == null) continue;
            pulse();
            if ("02:00:00:00:00:00".equals(r.BSSID)) continue;
            String security = SecurityAudit.security(r.capabilities);
            int width = ChannelMath.widthMhz(r.channelWidth);
            WifiNetwork n = new WifiNetwork(
                    r.BSSID.toUpperCase(java.util.Locale.ROOT),
                    r.SSID,
                    r.capabilities,
                    security,
                    ChannelMath.bandFromFrequency(r.frequency),
                    VendorDb.fromMac(r.BSSID),
                    r.level,
                    r.frequency,
                    ChannelMath.channelFromFrequency(r.frequency),
                    width,
                    SecurityAudit.hasWps(r.capabilities),
                    now);
            WifiNetwork oldInSession = wifiMap.get(n.bssid);
            if (oldInSession != null) {
                n.rssiSmooth = Math.round(oldInSession.rssiSmooth * 0.65f + n.rssi * 0.35f);
                n.rssiDeviation = Math.round(oldInSession.rssiDeviation * 0.8f
                        + Math.abs(n.rssi - oldInSession.rssiSmooth) * 0.2f);
                n.maxRssi = Math.max(oldInSession.maxRssi, n.rssi);
                n.sightings = oldInSession.sightings + 1;
                n.firstSeen = oldInSession.firstSeen;
            }
            WifiNetwork old = temp.get(n.bssid);
            if (old == null || n.rssi > old.rssi) temp.put(n.bssid, n);
        }

        List<WifiNetwork> list = new ArrayList<>(temp.values());
        SecurityAudit.markEvilTwins(list);
        wifiMap.clear();
        wifiMap.putAll(temp);
        lastWifiError = null;

        if (lastGeo != null && !list.isEmpty()) {
            WifiNetwork strongest = list.get(0);
            long nowPoint = System.currentTimeMillis();
            if (nowPoint - lastWifiRfAt > 5000) {
                lastWifiRfAt = nowPoint;
                addRfPoint(strongest.rssi, 0, strongest.displaySsid(), nowPoint);
            }
        }

        if (seenWifi.isEmpty() && !list.isEmpty()) {
            addEvent(Event.NEW, "WI-FI · " + list.size() + " СЕТЕЙ В ЭФИРЕ");
        }
        int added = 0;
        for (WifiNetwork n : list) {
            if (!seenWifi.contains(n.bssid)) {
                seenWifi.add(n.bssid);
                if (added < 2) {
                    addEvent(Event.NEW, "NEW AP · " + n.displaySsid() + " · " + n.security);
                    added++;
                }
            }
        }

        updatePlace(list);
        updateLiveLevels();
        scheduleNotify();
    }

    private void updatePlace(List<WifiNetwork> list) {
        final Set<String> fp = PlaceMatcher.topBssids(list, 8);
        if (fp.size() < 2 || placeBusy) return;
        placeBusy = true;
        io.execute(() -> {
            Place match;
            try {
                match = db.matchPlace(fp);
            } catch (Exception e) {
                match = null;
            }
            final Place found = match;
            main.post(() -> {
                placeBusy = false;
                if (!started) return;
                if (found != null) {
                    if (currentPlace == null || currentPlace.id != found.id) {
                        currentPlace = found;
                        addEvent(Event.NEW, "МЕСТО УЗНАНО · " + found.name);
                        io.execute(() -> db.touchPlace(found.id));
                    }
                    pendingFp = null;
                } else if (pendingFp != null && PlaceMatcher.matches(pendingFp, fp)) {
                    pendingFp = null;
                    io.execute(() -> {
                        Place created;
                        try {
                            created = db.createPlace(fp);
                        } catch (Exception e) {
                            created = null;
                        }
                        final Place p = created;
                        main.post(() -> {
                            if (p != null && started) {
                                currentPlace = p;
                                addEvent(Event.NEW, "НОВОЕ МЕСТО · " + p.name);
                                refreshPlaces();
                            }
                            scheduleNotify();
                        });
                    });
                } else {
                    pendingFp = fp;
                }
                scheduleNotify();
            });
        });
    }

    private void handleBle(BleScanner.Hit hit) {
        if (!started) return;
        lastBleAt = System.currentTimeMillis();
        pulse();
        if (hit.replyText != null) {
            long now = System.currentTimeMillis();
            if (!hit.replyText.equals(lastReplyText) || now - lastReplyAt > 30_000) {
                lastReplyText = hit.replyText;
                lastReplyAt = now;
                addEvent(Event.ALERT, "СООБЩЕНИЕ В МАЯКЕ · " + hit.replyText);
                BeaconNotifier.notify(app, hit.replyText);
            }
            return;
        }
        BleDevice old = bleMap.get(hit.address);
        BleDevice d = new BleDevice(hit.address, hit.name, hit.vendor, hit.trackerKind,
                hit.beaconMessage, hit.rssi, hit.txPower, hit.connectable, hit.randomAddress,
                hit.serviceCount, hit.ts);
        d.serviceList = hit.serviceList;
        d.manufacturerList = hit.manufacturerList;
        d.appleHint = hit.appleHint;
        if (old != null) {
            d.followed = old.followed;
            d.followReason = old.followReason;
            d.rssiSmooth = Math.round(old.rssiSmooth * 0.65f + hit.rssi * 0.35f);
            d.rssiDeviation = Math.round(old.rssiDeviation * 0.8f
                    + Math.abs(hit.rssi - old.rssiSmooth) * 0.2f);
            d.maxRssi = Math.max(old.maxRssi, hit.rssi);
            d.firstSeen = old.firstSeen;
            d.lastCountedAt = old.lastCountedAt;
            if (hit.ts - old.lastCountedAt > 5000) {
                d.sightings = old.sightings + 1;
                d.lastCountedAt = hit.ts;
            } else {
                d.sightings = old.sightings;
            }
            if (d.beaconMessage == null) d.beaconMessage = old.beaconMessage;
        }
        bleMap.put(hit.address, d);
        boolean isNew = old == null;
        if (isNew) {
            seenBle.add(hit.address);
            if (hit.trackerKind != null) {
                addEvent(Event.WARN, "МЕТКА В ЭФИРЕ · " + labelOf(hit.name, hit.address)
                        + " · " + hit.trackerKind);
            } else if (hit.beaconMessage != null) {
                addEvent(Event.NEW, "МАЯК УСЛЫШАН · " + hit.beaconMessage);
            } else if (NearbyBuilder.isPhoneLikely(d)
                    && !"БЕЗ ИМЕНИ".equals(d.displayName())) {
                addEvent(Event.NEW, "ТЕЛЕФОН РЯДОМ · " + d.displayName()
                        + " · " + hit.rssi + " dBm");
            }
        }
        long now = System.currentTimeMillis();
        if (lastGeo != null && hit.rssi > -95) {
            Long lastPoint = lastRfPointAt.get(hit.address);
            if (lastPoint == null || now - lastPoint > 10_000) {
                lastRfPointAt.put(hit.address, now);
                addRfPoint(hit.rssi, 1, d.displayName(), now);
            }
        }
        Long last = lastSighting.get(hit.address);
        if (last == null || now - last > 10_000) {
            lastSighting.put(hit.address, now);
            final long placeId = currentPlace == null ? 0 : currentPlace.id;
            final String kind = hit.trackerKind;
            io.execute(() -> db.addSighting(hit.address, hit.name, kind, placeId, hit.rssi, hit.ts));
        }
        updateLiveLevels();
        scheduleNotify();
    }

    private void handleLocation(GeoPoint point) {
        if (point == null) return;
        long now = System.currentTimeMillis();
        float speed = point.speed;
        if (speed <= 0.1f && lastGeo != null
                && point.ts > lastGeo.ts && point.ts - lastGeo.ts < 20_000) {
            float dt = (point.ts - lastGeo.ts) / 1000f;
            speed = (float) (distance(lastGeo.lat, lastGeo.lon, point.lat, point.lon) / dt);
        }
        boolean wasMoving = moving;
        if (speed > 1.1f) {
            moving = true;
            lastMoveAt = now;
        } else if (now - lastMoveAt > 120_000) {
            moving = false;
        }
        if (profile == PROFILE_AUTO && moving != wasMoving) {
            bleScanner.setScanMode(profileScanMode());
            rescheduleTicks();
            addEvent(Event.INFO, moving ? "АВТО · ТУРБО (идёшь)" : "АВТО · БАЛАНС (стоишь)");
            scheduleNotify();
        }
        if (recording) {
            if (track.isEmpty() || point.ts - track.get(track.size() - 1).ts >= 3000) {
                if (!track.isEmpty()) {
                    GeoPoint prev = track.get(track.size() - 1);
                    distanceMeters += distance(prev.lat, prev.lon, point.lat, point.lon);
                }
                track.add(point);
                if (track.size() > 20_000) track.remove(0);
            }
        }
        lastGeo = point;
        scheduleNotify();
    }

    private void checkTrackers() {
        if (!trackerCheckRunning.compareAndSet(false, true)) return;
        final long now = System.currentTimeMillis();
        io.execute(() -> {
            List<TrackerRules.Stat> stats;
            try {
                stats = db.trackerStats(now - 24L * 60 * 60 * 1000);
            } catch (Exception e) {
                stats = Collections.emptyList();
            }
            final Map<String, String> reasons = TrackerRules.evaluate(stats, now);
            main.post(() -> {
                trackerCheckRunning.set(false);
                if (!started) return;
                applyTrackerReasons(reasons);
            });
        });
    }

    private void applyTrackerReasons(Map<String, String> reasons) {
        Set<String> fresh = new HashSet<>(reasons.keySet());
        fresh.removeAll(ignored);
        for (String address : fresh) {
            if (!flagged.contains(address)) {
                BleDevice d = bleMap.get(address);
                addEvent(Event.ALERT, "ХВОСТ? " + (d == null ? address : d.displayName())
                        + " · " + reasons.get(address));
                vibrate();
            }
        }
        flagged.clear();
        flagged.addAll(fresh);
        for (BleDevice d : bleMap.values()) {
            String reason = reasons.get(d.address);
            if (ignored.contains(d.address)) reason = null;
            d.followed = reason != null;
            d.followReason = reason;
        }
        // Устройства, которые давно не появлялись, не держим на радаре.
        long cutoff = System.currentTimeMillis() - 10 * 60_000L;
        bleMap.entrySet().removeIf(e -> e.getValue().lastSeen < cutoff);
        updateLiveLevels();
        scheduleNotify();
    }

    private void refreshPlaces() {
        io.execute(() -> {
            List<Place> places;
            try {
                places = db.places();
            } catch (Exception e) {
                places = Collections.emptyList();
            }
            final List<Place> loaded = places;
            main.post(() -> {
                placesCache.clear();
                placesCache.addAll(loaded);
                scheduleNotify();
            });
        });
    }

    private void scannerError(String prefix, String message, boolean wifi) {
        if (wifi) {
            if (message.equals(lastWifiError)) return;
            lastWifiError = message;
        } else {
            if (message.equals(lastBleError)) return;
            lastBleError = message;
        }
        addEvent(Event.WARN, prefix + " · " + message);
    }

    private void updateLiveLevels() {
        int count = wifiMap.size() + bleMap.size() + cells.size();
        int strongest = -127;
        for (WifiNetwork n : wifiMap.values()) strongest = Math.max(strongest, n.rssi);
        for (BleDevice d : bleMap.values()) strongest = Math.max(strongest, d.rssi);
        for (CellTower c : cells) strongest = Math.max(strongest, c.dbm);
        liveSignalCount = count;
        liveStrongest = strongest;
    }

    private void addRfPoint(int rssi, int kind, String name, long ts) {
        if (lastGeo == null) return;
        // слабый/неточный GPS не портит тепловую карту и локализацию
        if (lastGeo.accuracy > 0 && lastGeo.accuracy > 50f) return;
        rfPoints.add(new RfPoint(lastGeo.lat, lastGeo.lon, rssi, kind, name, ts));
        while (rfPoints.size() > 5000) rfPoints.remove(0);
    }

    private void pulse() {
        long now = System.currentTimeMillis();
        synchronized (pulses) {
            pulses.addLast(now);
            while (!pulses.isEmpty()
                    && (now - pulses.peekFirst() > 5000 || pulses.size() > 800)) {
                pulses.removeFirst();
            }
            pulseRate = Math.round(pulses.size() / 5f);
        }
    }

    private void refreshPulseRate() {
        long now = System.currentTimeMillis();
        synchronized (pulses) {
            while (!pulses.isEmpty() && now - pulses.peekFirst() > 5000) {
                pulses.removeFirst();
            }
            pulseRate = Math.round(pulses.size() / 5f);
        }
    }

    private void addEvent(int kind, String text) {
        long now = System.currentTimeMillis();
        Event last = events.peekLast();
        if (last != null && last.text.equals(text) && now - last.ts < 4000) return;
        events.add(new Event(now, kind, text));
        scheduleNotify();
    }

    private void scheduleNotify() {
        if (notifyScheduled) return;
        notifyScheduled = true;
        main.postDelayed(notifyRunnable, notifyDelay());
    }

    private void notifyNow() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dispatch();
        } else {
            main.post(this::dispatch);
        }
    }

    private void dispatch() {
        for (Listener l : listeners) {
            try {
                l.onEtherUpdate();
            } catch (Exception ignored) {
            }
        }
    }

    private void vibrate() {
        try {
            Vibrator vibrator;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vibrator = vm == null ? null : vm.getDefaultVibrator();
            } else {
                vibrator = (Vibrator) app.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (vibrator == null) return;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(
                        new long[]{0, 60, 70, 120}, -1));
            } else {
                vibrator.vibrate(new long[]{0, 60, 70, 120}, -1);
            }
        } catch (Exception ignored) {
        }
    }

    private static String labelOf(String name, String address) {
        if (name != null && !name.trim().isEmpty()) return name;
        return address;
    }

    public static double distance(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static String distanceLabel(double meters) {
        if (meters < 1000) return Math.round(meters) + " м";
        return String.format(java.util.Locale.US, "%.2f км", meters / 1000.0);
    }

    /** Очередь событий с ограничением, чтобы лог не рос бесконечно. */
    private static final class ArrayDequeEvents {
        private final java.util.ArrayDeque<Event> queue = new java.util.ArrayDeque<>();
        private static final int LIMIT = 250;

        void add(Event e) {
            queue.addLast(e);
            while (queue.size() > LIMIT) queue.removeFirst();
        }

        Event peekLast() {
            return queue.peekLast();
        }

        void clear() {
            queue.clear();
        }

        List<Event> newestFirst() {
            List<Event> out = new ArrayList<>(queue.size());
            java.util.Iterator<Event> it = queue.descendingIterator();
            while (it.hasNext()) out.add(it.next());
            return out;
        }
    }
}
