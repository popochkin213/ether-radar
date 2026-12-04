package com.ether.radar.ui;

import android.content.Context;
import android.util.TypedValue;

import androidx.core.content.ContextCompat;

import com.ether.radar.R;
import com.ether.radar.core.Event;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Мелкие форматтеры для UI. */
public final class Ui {

    private Ui() {
    }

    public static String time(long ts) {
        return new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date(ts));
    }

    public static String dateTime(long ts) {
        return new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(new Date(ts));
    }

    public static String duration(long ms) {
        long sec = Math.max(0, ms / 1000);
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long s = sec % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    public static int eventColor(Context context, int kind) {
        switch (kind) {
            case Event.ALERT:
                return ContextCompat.getColor(context, R.color.magenta);
            case Event.WARN:
                return ContextCompat.getColor(context, R.color.amber);
            case Event.NEW:
                return ContextCompat.getColor(context, R.color.neon);
            default:
                return ContextCompat.getColor(context, R.color.dim);
        }
    }

    public static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }
}
