package com.ether.radar.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/** Полоса «сетевых импульсов»: принятые BLE-пакеты и обновления Wi-Fi-скана. */
public class PulseView extends View {

    private static final int NEON = 0xFF3BFF9E;
    private static final int DIM = 0xFF16323A;
    private final int[] history = new int[40];
    private int index;
    private int rate;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public PulseView(Context context) {
        super(context);
    }

    public PulseView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public void setRate(int value) {
        if (Math.abs(value - rate) >= 1) {
            rate = value;
            history[index] = value;
            index = (index + 1) % history.length;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        float pad = 4f;
        int max = 5;
        for (int v : history) max = Math.max(max, v);
        paint.setStrokeWidth(1f);
        paint.setColor(DIM);
        c.drawLine(pad, h - pad, w - pad, h - pad, paint);
        float step = (w - pad * 2) / history.length;
        for (int i = 0; i < history.length; i++) {
            int v = history[(index + i) % history.length];
            float bh = (h - pad * 2) * Math.min(1f, v / (float) max);
            if (v == 0) continue;
            paint.setColor(0xFF3BFF9E);
            paint.setStrokeWidth(Math.max(1f, step * 0.55f));
            float x = pad + i * step + step / 2;
            c.drawLine(x, h - pad, x, h - pad - Math.max(2f, bh), paint);
        }
    }
}
