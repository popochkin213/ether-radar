package com.ether.radar.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/** История RSSI: линия в реальном времени, без сглаживания до неузнаваемости. */
public class SignalTraceView extends View {

    private static final int NEON = 0xFF3BFF9E;
    private static final int MAGENTA = 0xFFFF3D7F;
    private static final int DIM = 0xFF6F8F93;
    private static final int STROKE = 0xFF16323A;

    private final List<Integer> values = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public SignalTraceView(Context context) {
        super(context);
        init();
    }

    public SignalTraceView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        text.setColor(DIM);
        text.setTextSize(9f * getResources().getDisplayMetrics().density);
    }

    public void add(int rssi) {
        values.add(Math.max(-100, Math.min(-30, rssi)));
        while (values.size() > 90) values.remove(0);
        invalidate();
    }

    public void clear() {
        values.clear();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        float pad = 12f * getResources().getDisplayMetrics().density;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(STROKE);
        for (int i = 0; i <= 3; i++) {
            float y = pad + (h - 2 * pad) * i / 3f;
            c.drawLine(pad, y, w - pad, y, paint);
        }
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(DIM);
        c.drawText("−30", 2, pad + 4, text);
        c.drawText("−100", 2, h - pad + 4, text);

        if (values.size() < 2) {
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText("ЖДУ СИГНАЛ", w / 2f, h / 2f, text);
            return;
        }

        float step = (w - 2 * pad) / Math.max(1, values.size() - 1);
        path.reset();
        for (int i = 0; i < values.size(); i++) {
            float x = pad + i * step;
            float y = pad + (h - 2 * pad) * (1f - (values.get(i) + 100f) / 70f);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }

        // заливка под линией
        Path fill = new Path(path);
        fill.lineTo(pad + (values.size() - 1) * step, h - pad);
        fill.lineTo(pad, h - pad);
        fill.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, pad, 0, h - pad,
                new int[]{0x333BFF9E, 0x0003070B}, null, Shader.TileMode.CLAMP));
        c.drawPath(fill, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.2f);
        paint.setColor(NEON);
        c.drawPath(path, paint);

        int last = values.get(values.size() - 1);
        float lx = pad + (values.size() - 1) * step;
        float ly = pad + (h - 2 * pad) * (1f - (last + 100f) / 70f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(last > -70 ? MAGENTA : NEON);
        c.drawCircle(lx, ly, 3.5f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(0xAA3BFF9E);
        c.drawCircle(lx, ly, 7f, paint);
    }
}
