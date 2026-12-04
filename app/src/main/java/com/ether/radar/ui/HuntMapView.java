package com.ether.radar.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.ether.radar.core.HuntSession;
import com.ether.radar.core.RssiLocalizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** GPS-трейл охоты: где ты шёл и где сигнал был сильнее. Без карт и интернета. */
public class HuntMapView extends View {

    private static final int NEON = 0xFF3BFF9E;
    private static final int CYAN = 0xFF54D9FF;
    private static final int AMBER = 0xFFFFC857;
    private static final int MAGENTA = 0xFFFF3D7F;
    private static final int DIM = 0xFF6F8F93;
    private static final int STROKE = 0xFF16323A;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<HuntSession.Sample> samples = new ArrayList<>();
    private HuntSession.Sample best;
    private HuntSession.Sample current;
    private RssiLocalizer.Estimate estimate;

    public HuntMapView(Context context) {
        super(context);
        init();
    }

    public HuntMapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        text.setColor(DIM);
        text.setTextSize(9f * getResources().getDisplayMetrics().density);
    }

    public void setData(List<HuntSession.Sample> data, HuntSession.Sample best,
                        HuntSession.Sample current) {
        setData(data, best, current, null);
    }

    public void setData(List<HuntSession.Sample> data, HuntSession.Sample best,
                        HuntSession.Sample current, RssiLocalizer.Estimate estimate) {
        samples.clear();
        if (data != null) {
            for (HuntSession.Sample s : data) if (s.hasGeo()) samples.add(s);
        }
        this.best = best;
        this.current = current;
        this.estimate = estimate;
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

        if (samples.size() < 2) {
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText("ЖДУ GPS-ТРЕЙЛ", w / 2f, h / 2f, text);
            return;
        }

        double minLat = Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        double minLon = Double.MAX_VALUE, maxLon = -Double.MAX_VALUE;
        for (HuntSession.Sample s : samples) {
            minLat = Math.min(minLat, s.lat);
            maxLat = Math.max(maxLat, s.lat);
            minLon = Math.min(minLon, s.lon);
            maxLon = Math.max(maxLon, s.lon);
        }
        double dLat = Math.max(0.00001, maxLat - minLat);
        double dLon = Math.max(0.00001, maxLon - minLon);
        float innerW = w - 2 * pad;
        float innerH = h - 2 * pad;

        Path path = new Path();
        float[] last = null;
        for (int i = 0; i < samples.size(); i++) {
            HuntSession.Sample s = samples.get(i);
            float x = pad + (float) ((s.lon - minLon) / dLon) * innerW;
            float y = h - pad - (float) ((s.lat - minLat) / dLat) * innerH;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
            last = new float[]{x, y};
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.6f);
        paint.setColor(0x883BFF9E);
        c.drawPath(path, paint);

        for (HuntSession.Sample s : samples) {
            float x = pad + (float) ((s.lon - minLon) / dLon) * innerW;
            float y = h - pad - (float) ((s.lat - minLat) / dLat) * innerH;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(s.rssi >= -60 ? NEON : s.rssi >= -80 ? CYAN : MAGENTA);
            c.drawCircle(x, y, s.mark ? 4f : 2.2f, paint);
            if (s.mark) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f);
                paint.setColor(AMBER);
                c.drawCircle(x, y, 7f, paint);
            }
        }

        if (best != null && best.hasGeo()) {
            float x = pad + (float) ((best.lon - minLon) / dLon) * innerW;
            float y = h - pad - (float) ((best.lat - minLat) / dLat) * innerH;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setColor(AMBER);
            c.drawCircle(x, y, 9f, paint);
            text.setColor(AMBER);
            text.setTextAlign(Paint.Align.LEFT);
            c.drawText("MAX", x + 11, y + 3, text);
        }
        if (estimate != null) {
            float x = pad + (float) ((estimate.lon - minLon) / dLon) * innerW;
            float y = h - pad - (float) ((estimate.lat - minLat) / dLat) * innerH;
            float rMeters = (float) (estimate.radiusMeters / 111_000.0 * innerH / dLat);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f);
            paint.setColor(0xAAFF3D7F);
            c.drawCircle(x, y, Math.max(8f, Math.min(innerW * 0.4f, rMeters)), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(MAGENTA);
            c.drawCircle(x, y, 5f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.4f);
            paint.setColor(0xFFFFFFFF);
            c.drawLine(x - 9, y, x + 9, y, paint);
            c.drawLine(x, y - 9, x, y + 9, paint);
            text.setColor(MAGENTA);
            text.setTextAlign(Paint.Align.LEFT);
            c.drawText("ЦЕЛЬ?", x + 11, y - 8, text);
        }
        if (last != null) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(CYAN);
            c.drawCircle(last[0], last[1], 4.5f, paint);
        }

        text.setColor(DIM);
        text.setTextAlign(Paint.Align.LEFT);
        c.drawText(String.format(Locale.US, "точек: %d · сильный: %s", samples.size(),
                best == null ? "—" : best.rssi + " dBm"), pad, pad - 4, text);
    }
}
