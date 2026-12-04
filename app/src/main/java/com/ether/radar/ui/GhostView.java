package com.ether.radar.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.ether.radar.core.CompassMath;
import com.ether.radar.core.GhostMath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * AR-оверлей «Призрак»: камера + компас + кольца вероятности.
 * Направление на цель одной антенной не определяется, поэтому цель
 * показывается кольцом «где-то здесь», а не фальшивой точкой.
 */
public class GhostView extends View {

    public static final class Target {
        public final String id;
        public final String label;
        public final int kind; // 0 Wi-Fi, 1 BLE, 2 метка
        public final int rssi;
        public final float distance;
        public final float radius;
        public final int confidence;
        public final boolean tracker;

        public Target(String id, String label, int kind, int rssi,
                      float distance, float radius, int confidence, boolean tracker) {
            this.id = id;
            this.label = label;
            this.kind = kind;
            this.rssi = rssi;
            this.distance = Math.max(0.4f, distance);
            this.radius = Math.max(0.6f, radius);
            this.confidence = confidence;
            this.tracker = tracker;
        }
    }

    private static final int NEON = 0xFF3BFF9E;
    private static final int CYAN = 0xFF54D9FF;
    private static final int MAGENTA = 0xFFFF3D7F;
    private static final int AMBER = 0xFFFFC857;
    private static final int TEXT = 0xFFDDFBEF;
    private static final int DIM = 0xFF6F8F93;

    private static final float EYE_HEIGHT = 1.45f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
    private final Typeface monoNormal = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL);
    private final Path path = new Path();
    private final List<Target> targets = new ArrayList<>();

    private float density;
    private long start = SystemClock.uptimeMillis();
    private float heading = -1;
    private float pitch;
    private float fovH = 55f;
    private float fovV = 65f;
    private boolean cameraReady;
    private String selectedId;

    public GhostView(Context context) {
        super(context);
        init();
    }

    public GhostView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public GhostView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        paint.setStrokeCap(Paint.Cap.ROUND);
        text.setTypeface(mono);
    }

    public void setTargets(List<Target> list) {
        targets.clear();
        if (list != null) targets.addAll(list);
        Collections.sort(targets, new Comparator<Target>() {
            @Override
            public int compare(Target a, Target b) {
                if (a.tracker != b.tracker) return a.tracker ? -1 : 1;
                return Float.compare(b.distance, a.distance);
            }
        });
        invalidate();
    }

    public void setSelectedId(String id) {
        selectedId = id;
        invalidate();
    }

    public void setOrientation(float headingDeg, float pitchDeg) {
        heading = headingDeg;
        pitch = pitchDeg;
        invalidate();
    }

    public void setFov(float horizontalDeg, float verticalDeg) {
        fovH = Math.max(30f, horizontalDeg);
        fovV = Math.max(30f, verticalDeg);
        invalidate();
    }

    public void setCameraReady(boolean ready) {
        cameraReady = ready;
        invalidate();
    }

    public void setPlace(String place) {
        // место рисуется в HUD Activity; оставлено для совместимости
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start = SystemClock.uptimeMillis();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        long t = SystemClock.uptimeMillis() - start;

        drawFilm(c, w, h);
        drawGround(c, w, h);
        drawTargets(c, w, h, t);
        drawHorizon(c, w, h);
        drawHeadingTape(c, w, h);
        drawReticle(c, w, h, t);
        drawFrame(c, w, h);
        if (!cameraReady) drawCameraWarning(c, w, h);

        if (isAttachedToWindow()) postInvalidateOnAnimation();
    }

    private void drawFilm(Canvas c, int w, int h) {
        // лёгкая тёмная вуаль, чтобы HUD читался поверх любого кадра
        paint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xCC020607, 0x22020607, 0x00020607, 0xAA020607},
                new float[]{0f, 0.22f, 0.68f, 1f}, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.FILL);
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        paint.setColor(0x14000000);
        paint.setStrokeWidth(1f);
        float step = 4f * density;
        for (float y = 0; y < h; y += step) c.drawLine(0, y, w, y, paint);

        // виньетка по краям
        paint.setShader(new RadialGradient(w / 2f, h / 2f, Math.max(w, h) * 0.62f,
                new int[]{0x00000000, 0x00000000, 0x66000000},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private void drawGround(Canvas c, int w, int h) {
        if (heading < 0) return;
        paint.setStyle(Paint.Style.STROKE);
        text.setTypeface(monoNormal);
        text.setTextAlign(Paint.Align.CENTER);
        for (int meters : new int[]{2, 4, 8, 16, 32}) {
            paint.setStrokeWidth(0.8f);
            paint.setColor(0x183BFF9E);
            drawGroundArc(c, w, h, meters, 0, 360);
            float y = GhostMath.ringY(meters, 0, EYE_HEIGHT, pitch, fovV, h);
            if (y > h * 0.34f && y < h * 0.9f) {
                text.setTextSize(7.5f * density);
                text.setColor(0x663BFF9E);
                c.drawText(meters + " м", w / 2f + 26 * density, y - 3 * density, text);
            }
        }
        text.setTextAlign(Paint.Align.LEFT);
    }

    private void drawGroundArc(Canvas c, int w, int h, float meters, float from, float to) {
        path.reset();
        boolean started = false;
        for (float a = from; a <= to; a += 4f) {
            float rel = GhostMath.relativeBearing(a, heading);
            if (!GhostMath.inView(rel, fovH * 1.8f)) {
                started = false;
                continue;
            }
            float x = GhostMath.screenX(rel, fovH, w);
            float y = GhostMath.ringY(meters, rel, EYE_HEIGHT, pitch, fovV, h);
            if (x < -w || x > w * 2f || y < -h || y > h * 2f) {
                started = false;
                continue;
            }
            if (!started) {
                path.moveTo(x, y);
                started = true;
            } else {
                path.lineTo(x, y);
            }
        }
        c.drawPath(path, paint);
    }

    private void drawTargets(Canvas c, int w, int h, long t) {
        if (heading < 0) return;
        Target selected = null;
        for (Target target : targets) {
            if (target.id != null && target.id.equals(selectedId)) selected = target;
        }
        // дальние рисуем первыми, ближние — поверх
        List<Target> ordered = new ArrayList<>(targets);
        Collections.sort(ordered, new Comparator<Target>() {
            @Override
            public int compare(Target a, Target b) {
                return Float.compare(b.distance, a.distance);
            }
        });
        int labelled = 0;
        for (Target target : ordered) {
            boolean isSelected = target == selected;
            int color = color(target);
            drawProbabilityRing(c, w, h, target, color, isSelected, t);
            if (isSelected || labelled < 2) {
                drawTargetLabel(c, w, h, target, color, isSelected);
                labelled++;
            }
        }
        if (selected != null) drawGhostParticles(c, w, h, selected, color(selected), t);
        if (selected == null && !targets.isEmpty()) {
            // без выбранной цели подсвечиваем самую близкую
            Target nearest = targets.get(0);
            for (Target target : targets) {
                if (target.distance < nearest.distance) nearest = target;
            }
            drawTargetLabel(c, w, h, nearest, color(nearest), true);
        }
    }

    private void drawProbabilityRing(Canvas c, int w, int h, Target target,
                                     int color, boolean selected, long t) {
        int alpha = selected ? 210 : 90;
        float pulse = 0.5f + 0.5f * (float) Math.sin(t / 420.0 + target.id.hashCode());
        if (selected) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((7f + pulse * 5f) * density);
            paint.setColor(withAlpha(color, 26));
            drawGroundArc(c, w, h, target.distance, 0, 360);
            paint.setStrokeWidth(1f);
            paint.setColor(withAlpha(color, 20));
            drawGroundArc(c, w, h, target.distance - target.radius, 0, 360);
            drawGroundArc(c, w, h, target.distance + target.radius, 0, 360);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth((selected ? 2.4f : 1.2f) * density);
        paint.setColor(withAlpha(color, alpha));
        drawGroundArc(c, w, h, target.distance, 0, 360);
    }

    private void drawTargetLabel(Canvas c, int w, int h, Target target, int color, boolean selected) {
        float y = GhostMath.ringY(target.distance, 0, EYE_HEIGHT, pitch, fovV, h);
        if (y < -40 || y > h + 40) return;
        float x = w / 2f;
        boolean tooLow = y > h - 190 * density;

        text.setTypeface(mono);
        text.setTextSize((selected ? 12 : 9) * density);
        text.setTextAlign(Paint.Align.CENTER);
        String title = trim(target.label, selected ? 24 : 16);
        String sub = GhostMath.distanceLabel(target.distance)
                + " ± " + GhostMath.distanceLabel(target.radius)
                + " · 360°";
        float tw = Math.max(text.measureText(title), text.measureText(sub)) + 22 * density;
        float pillH = (selected ? 45 : 32) * density;
        float px = Math.min(Math.max(x, tw / 2 + 6 * density), w - tw / 2 - 6 * density);
        float py = Math.min(Math.max(y - pillH - 8 * density, 84 * density), h - 210 * density);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xD9081210);
        c.drawRoundRect(px - tw / 2, py, px + tw / 2, py + pillH,
                10 * density, 10 * density, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(withAlpha(color, selected ? 220 : 110));
        c.drawRoundRect(px - tw / 2, py, px + tw / 2, py + pillH,
                10 * density, 10 * density, paint);

        text.setColor(color);
        c.drawText(title, px, py + (selected ? 18 : 14) * density, text);
        if (selected) {
            text.setTypeface(monoNormal);
            text.setTextSize(8.5f * density);
            text.setColor(0xCCDDFBEF);
            c.drawText(sub, px, py + 33 * density, text);
        }
        if (tooLow) {
            text.setTextSize(8 * density);
            text.setColor(AMBER);
            c.drawText("↓ ОПУСТИ КАМЕРУ · ЦЕЛЬ БЛИЗКО", x, h - 214 * density, text);
        }
        text.setTextAlign(Paint.Align.LEFT);
    }

    private void drawGhostParticles(Canvas c, int w, int h, Target target, int color, long t) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 26; i++) {
            float az = (i * 137.508f + t * 0.018f) % 360f;
            float rel = GhostMath.relativeBearing(az, heading);
            if (!GhostMath.inView(rel, fovH)) continue;
            float wobble = (float) Math.sin(t / 520.0 + i * 1.7) * target.radius * 0.22f;
            float dist = Math.max(0.4f, target.distance + wobble);
            float x = GhostMath.screenX(rel, fovH, w);
            float y = GhostMath.ringY(dist, rel, EYE_HEIGHT, pitch, fovV, h);
            if (x < 0 || x > w || y < 0 || y > h) continue;
            float rise = (float) ((Math.sin(t / 700.0 + i * 2.3) + 1) * 12 * density);
            float size = (1.2f + (i % 4) * 0.6f) * density;
            int alpha = 70 + (int) (80 * (0.5f + 0.5f * Math.sin(t / 300.0 + i)));
            paint.setColor(withAlpha(color, alpha));
            c.drawCircle(x, y - rise, size, paint);
        }
    }

    private void drawHorizon(Canvas c, int w, int h) {
        if (heading < 0) return;
        float y = GhostMath.horizonY(pitch, fovV, h);
        if (y < 0 || y > h) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.8f);
        paint.setColor(0x3354D9FF);
        float dash = 8 * density;
        for (float x = 0; x < w; x += dash * 2) {
            c.drawLine(x, y, Math.min(w, x + dash), y, paint);
        }
        text.setTypeface(monoNormal);
        text.setTextSize(7 * density);
        text.setTextAlign(Paint.Align.LEFT);
        text.setColor(0x6654D9FF);
        c.drawText("ГОРИЗОНТ", 12 * density, y - 5 * density, text);
    }

    private void drawHeadingTape(Canvas c, int w, int h) {
        if (heading < 0) {
            text.setTypeface(mono);
            text.setTextSize(9 * density);
            text.setTextAlign(Paint.Align.CENTER);
            text.setColor(AMBER);
            c.drawText("КОМПАС НЕДОСТУПЕН · КАЛИБРУЙ ДАТЧИК", w / 2f, 104 * density, text);
            text.setTextAlign(Paint.Align.LEFT);
            return;
        }
        float y = 104 * density;
        float cx = w / 2f;
        paint.setStyle(Paint.Style.STROKE);
        text.setTypeface(monoNormal);
        text.setTextAlign(Paint.Align.CENTER);

        for (int deg = -90; deg <= 90; deg += 5) {
            float azimuth = heading < 0 ? deg : heading + deg;
            float x = cx + (deg - 0) * (w / 180f);
            if (x < 0 || x > w) continue;
            boolean major = deg % 15 == 0;
            paint.setStrokeWidth(major ? 1.4f : 0.8f);
            paint.setColor(major ? 0x993BFF9E : 0x443BFF9E);
            float len = (major ? 9 : 5) * density;
            c.drawLine(x, y - len, x, y, paint);
            if (deg % 30 == 0) {
                int norm = Math.round((azimuth + 720) % 360);
                text.setTextSize(8 * density);
                text.setColor(0xBB3BFF9E);
                String label = String.format(java.util.Locale.US, "%03d", norm);
                c.drawText(label, x, y - 13 * density, text);
            }
            if (deg % 45 == 0) {
                text.setTextSize(9 * density);
                text.setColor(AMBER);
                c.drawText(CompassMath.cardinal((azimuth + 720) % 360), x, y + 17 * density, text);
            }
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFC857);
        c.drawCircle(cx, y - 2 * density, 3.2f * density, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * density);
        paint.setColor(0xFFFFC857);
        c.drawCircle(cx, y - 2 * density, 7 * density, paint);
        text.setTextAlign(Paint.Align.LEFT);
    }

    private void drawReticle(Canvas c, int w, int h, long t) {
        float cx = w / 2f;
        float cy = h / 2f;
        float pulse = (float) (t % 2200) / 2200f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(0x553BFF9E);
        c.drawCircle(cx, cy, (18 + pulse * 10) * density, paint);
        paint.setColor(0xAA3BFF9E);
        paint.setStrokeWidth(1.4f * density);
        c.drawLine(cx - 8 * density, cy, cx + 8 * density, cy, paint);
        c.drawLine(cx, cy - 8 * density, cx, cy + 8 * density, paint);
    }

    private void drawFrame(Canvas c, int w, int h) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * density);
        paint.setColor(0x993BFF9E);
        float m = 12 * density;
        float len = 24 * density;
        c.drawLine(m, m + 56 * density, m, m, paint);
        c.drawLine(m, m, m + len, m, paint);
        c.drawLine(w - m - len, m, w - m, m, paint);
        c.drawLine(w - m, m, w - m, m + 56 * density, paint);
        c.drawLine(m, h - m, m + len, h - m, paint);
        c.drawLine(m, h - m - 40 * density, m, h - m, paint);
        c.drawLine(w - m - len, h - m, w - m, h - m, paint);
        c.drawLine(w - m, h - m - 40 * density, w - m, h - m, paint);
    }

    private void drawCameraWarning(Canvas c, int w, int h) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xCC081017);
        c.drawRoundRect(w / 2f - 150 * density, h * 0.34f,
                w / 2f + 150 * density, h * 0.34f + 50 * density,
                10 * density, 10 * density, paint);
        text.setTypeface(mono);
        text.setTextSize(9 * density);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(AMBER);
        c.drawText("КАМЕРА НЕДОСТУПНА", w / 2f, h * 0.34f + 20 * density, text);
        text.setTypeface(monoNormal);
        text.setTextSize(7.5f * density);
        text.setColor(DIM);
        c.drawText("КОМПАС И КОЛЬЦА ПРОДОЛЖАЮТ РАБОТАТЬ", w / 2f,
                h * 0.34f + 36 * density, text);
        text.setTextAlign(Paint.Align.LEFT);
    }

    private static int color(Target target) {
        if (target.tracker) return MAGENTA;
        return target.kind == 0 ? NEON : target.kind == 1 ? CYAN : AMBER;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, Math.max(1, max - 1)) + "…";
    }
}
