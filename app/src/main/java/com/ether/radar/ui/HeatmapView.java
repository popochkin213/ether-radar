package com.ether.radar.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.ether.radar.core.GeoPoint;
import com.ether.radar.core.RfPoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Офлайн-карта сигнала: точки GPS + цвет по RSSI, без интернета и тайлов. */
public class HeatmapView extends View {

    private static final int NEON = 0xFF3BFF9E;
    private static final int CYAN = 0xFF54D9FF;
    private static final int AMBER = 0xFFFFC857;
    private static final int MAGENTA = 0xFFFF3D7F;
    private static final int DIM = 0xFF6F8F93;
    private static final int STROKE = 0xFF16323A;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<RfPoint> points = new ArrayList<>();
    private final List<GeoPoint> track = new ArrayList<>();

    public HeatmapView(Context context) {
        super(context);
        init();
    }

    public HeatmapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        text.setColor(DIM);
        text.setTextSize(9f * getResources().getDisplayMetrics().density);
    }

    public void setData(List<RfPoint> data, List<GeoPoint> trail) {
        points.clear();
        track.clear();
        if (data != null) for (RfPoint p : data) if (p.hasGeo()) points.add(p);
        if (trail != null) for (GeoPoint g : trail) track.add(g);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        float pad = 16f * getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(STROKE);
        c.drawRect(pad, pad, w - pad, h - pad, paint);

        if (points.isEmpty() && track.size() < 2) {
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText("НЕТ GPS-ТОЧЕК\nВКЛЮЧИ ЗАПИСЬ И ПРОЙДИСЬ", w / 2f, h / 2f, text);
            return;
        }

        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLon = Double.MAX_VALUE, maxLon = -Double.MAX_VALUE;
        for (RfPoint p : points) {
            minLat = Math.min(minLat, p.lat);
            maxLat = Math.max(maxLat, p.lat);
            minLon = Math.min(minLon, p.lon);
            maxLon = Math.max(maxLon, p.lon);
        }
        for (GeoPoint g : track) {
            minLat = Math.min(minLat, g.lat);
            maxLat = Math.max(maxLat, g.lat);
            minLon = Math.min(minLon, g.lon);
            maxLon = Math.max(maxLon, g.lon);
        }
        double dLat = Math.max(0.00001, maxLat - minLat);
        double dLon = Math.max(0.00001, maxLon - minLon);
        float iw = w - 2 * pad;
        float ih = h - 2 * pad;

        if (track.size() > 1) {
            Path path = new Path();
            for (int i = 0; i < track.size(); i++) {
                GeoPoint g = track.get(i);
                float x = pad + (float) ((g.lon - minLon) / dLon) * iw;
                float y = h - pad - (float) ((g.lat - minLat) / dLat) * ih;
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.4f);
            paint.setColor(0x584BD9FF);
            c.drawPath(path, paint);
        }

        for (RfPoint p : points) {
            float x = pad + (float) ((p.lon - minLon) / dLon) * iw;
            float y = h - pad - (float) ((p.lat - minLat) / dLat) * ih;
            int color = p.kind == 0 ? NEON : p.kind == 1 ? CYAN : AMBER;
            int alpha = p.rssi >= -60 ? 230 : p.rssi >= -75 ? 160 : 100;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((alpha << 24) | (color & 0x00FFFFFF));
            c.drawCircle(x, y, p.rssi >= -60 ? 6f : 4f, paint);
            if (p.rssi <= -88) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1f);
                paint.setColor(MAGENTA);
                c.drawCircle(x, y, 7f, paint);
            }
        }

        text.setColor(DIM);
        text.setTextAlign(Paint.Align.LEFT);
        c.drawText(String.format(Locale.US, "ТОЧЕК %d · WI-FI ЗЕЛ · BLE ГОЛУБ · СОТЫ ЯНТ",
                points.size()), pad, pad - 4, text);
    }
}
