package com.ether.radar.core;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;

import androidx.core.content.ContextCompat;

/** GPS-трек для записи прогулки. */
public final class GpsTracker {

    public interface Callback {
        void onLocation(GeoPoint point);
    }

    private final Context context;
    private final LocationManager manager;
    private final Callback callback;
    private boolean started;

    private final LocationListener listener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            if (location == null) return;
            callback.onLocation(new GeoPoint(
                    location.getLatitude(),
                    location.getLongitude(),
                    location.hasAltitude() ? location.getAltitude() : Double.NaN,
                    location.hasAccuracy() ? location.getAccuracy() : 0f,
                    location.hasSpeed() ? location.getSpeed() : 0f,
                    System.currentTimeMillis()));
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }
    };

    public GpsTracker(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.manager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
        this.callback = callback;
    }

    public void start() {
        if (started || manager == null) return;
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        started = true;
        try {
            Location last = manager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last == null) last = manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (last != null) {
                callback.onLocation(new GeoPoint(last.getLatitude(), last.getLongitude(),
                        last.hasAltitude() ? last.getAltitude() : Double.NaN,
                        last.hasAccuracy() ? last.getAccuracy() : 0f,
                        last.hasSpeed() ? last.getSpeed() : 0f,
                        System.currentTimeMillis()));
            }
        } catch (Exception ignored) {
        }
        request(LocationManager.GPS_PROVIDER);
        request(LocationManager.NETWORK_PROVIDER);
    }

    private void request(String provider) {
        try {
            if (manager.isProviderEnabled(provider)) {
                manager.requestLocationUpdates(provider, 4000, 4f, listener, Looper.getMainLooper());
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
        }
    }

    public void stop() {
        if (!started) return;
        started = false;
        try {
            manager.removeUpdates(listener);
        } catch (Exception ignored) {
        }
    }

    public static boolean locationEnabled(Context context) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return false;
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                return lm.isLocationEnabled();
            }
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception e) {
            return false;
        }
    }
}
