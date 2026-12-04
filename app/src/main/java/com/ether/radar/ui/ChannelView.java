package com.ether.radar.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.Locale;

/** Загрузка каналов 2.4 ГГц: сразу видно, где тесно. */
public class ChannelView extends View {

    private static final int NEON = 0xFF3BFF9E;
    private static final int DIM = 0xFF6F8F93;
    private static final int STROKE = 0xFF16323A;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] channels = new int[14];
    private int count5;
    private int count6;

    public ChannelView(Context context) {
        super(context);
        init();
    }

    public ChannelView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        text.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        text.setColor(DIM);
    }

    public void setData(int[] ch, int count5, int count6) {
        for (int i = 0; i < channels.length; i++) {
            channels[i] = ch != null && i < ch.length ? ch[i] : 0;
        }
        this.count5 = count5;
        this.count6 = count6;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        float left = 8f;
        float right = w - 8f;
        float top = 14f;
        float bottom = h - 22f;
        float maxH = bottom - top;
        int max = 1;
        for (int v : channels) max = Math.max(max, v);

        paint.setStrokeWidth(1f);
        paint.setColor(STROKE);
        c.drawLine(left, bottom, right, bottom, paint);

        float slot = (right - left) / 13f;
        float barW = slot * 0.58f;
        for (int i = 0; i < 13; i++) {
            int value = channels[i];
            float x = left + i * slot + (slot - barW) / 2f;
            float bh = value == 0 ? 2f : Math.max(3f, maxH * value / max);
            paint.setColor(value == 0 ? 0x2216323A : (value >= 4 ? 0xFFFFC857 : NEON));
            c.drawRoundRect(x, bottom - bh, x + barW, bottom, 2f, 2f, paint);
            text.setTextSize(9f * getResources().getDisplayMetrics().density);
            text.setTextAlign(Paint.Align.CENTER);
            text.setColor(value == 0 ? DIM : NEON);
            c.drawText(String.valueOf(i + 1), x + barW / 2f, bottom + 14f, text);
            if (value > 0) {
                text.setColor(DIM);
                c.drawText(String.valueOf(value), x + barW / 2f, bottom - bh - 4f, text);
            }
        }

        if (count5 + count6 > 0) {
            text.setTextAlign(Paint.Align.RIGHT);
            text.setColor(DIM);
            text.setTextSize(9f * getResources().getDisplayMetrics().density);
            c.drawText(String.format(Locale.US, "5 ГГц: %d · 6 ГГц: %d", count5, count6),
                    right, top + 4f, text);
        }
    }
}
