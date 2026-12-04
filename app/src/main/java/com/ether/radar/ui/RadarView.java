package com.ether.radar.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Радар эфира: сигналы вокруг, радиус — сила сигнала. Направление телефон не знает. */
public class RadarView extends View {

    public interface OnBlipTap {
        void onBlip(Blip blip);
    }

    private static final class BlipPos {
        final Blip blip;
        final float x;
        final float y;

        BlipPos(Blip blip, float x, float y) {
            this.blip = blip;
            this.x = x;
            this.y = y;
        }
    }

    public static final class Blip {
        public final String id;
        public final String label;
        public final int rssi;
        public final int kind; // 0 Wi-Fi, 1 BLE, 2 сота
        public final boolean tracker;
        public final boolean phone;

        public Blip(String id, String label, int rssi, int kind, boolean tracker) {
            this(id, label, rssi, kind, tracker, false);
        }

        public Blip(String id, String label, int rssi, int kind, boolean tracker, boolean phone) {
            this.id = id;
            this.label = label;
            this.rssi = rssi;
            this.kind = kind;
            this.tracker = tracker;
            this.phone = phone;
        }
    }

    private static final int BG = 0xFF03070B;
    private static final int NEON = 0xFF3BFF9E;
    private static final int CYAN = 0xFF54D9FF;
    private static final int MAGENTA = 0xFFFF3D7F;
    private static final int AMBER = 0xFFFFC857;
    private static final int TEXT = 0xFFDDFBEF;
    private static final int DIM = 0xFF6F8F93;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Blip> blips = new ArrayList<>();
    private final Typeface mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
    private final Typeface monoNormal = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL);
    private float density;
    private long start = SystemClock.uptimeMillis();
    private boolean animate = true;
    private float heading = -1;
    private float cameraHeading = -1;
    private String selectedId;
    private OnBlipTap onBlipTap;
    private final List<BlipPos> hitPositions = new ArrayList<>();
    private final Map<String, float[]> trails = new HashMap<>();
    private RadialGradient background;
    private float bgCx, bgCy, bgR;

    public RadarView(Context context) {
        super(context);
        init();
    }

    public RadarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public RadarView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        textPaint.setTypeface(mono);
        textPaint.setColor(TEXT);
        paint.setStrokeCap(Paint.Cap.ROUND);
        setClickable(true);
    }

    public void setOnBlipTapListener(OnBlipTap listener) {
        onBlipTap = listener;
    }

    public void setSelectedId(String id) {
        selectedId = id;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP) {
            float best = 32 * density;
            Blip found = null;
            for (BlipPos p : hitPositions) {
                float dx = event.getX() - p.x;
                float dy = event.getY() - p.y;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < best) {
                    best = d;
                    found = p.blip;
                }
            }
            if (found != null) {
                selectedId = found.id;
                invalidate();
                if (onBlipTap != null) onBlipTap.onBlip(found);
            } else {
                selectedId = null;
                invalidate();
            }
            return true;
        }
        return true;
    }

    /** Курс телефона в градусах (0 = север). -1 = компас недоступен. */
    public void setHeading(float degrees) {
        heading = degrees;
        invalidate();
    }

    /** Направление задней камеры (куда смотрит телефон), -1 если плашмя. */
    public void setCameraHeading(float degrees) {
        cameraHeading = degrees;
        invalidate();
    }

    public void setBlips(List<Blip> list) {
        blips.clear();
        if (list != null) blips.addAll(list);
        Collections.sort(blips, new Comparator<Blip>() {
            @Override
            public int compare(Blip a, Blip b) {
                if (a.tracker != b.tracker) return a.tracker ? -1 : 1;
                if (a.phone != b.phone) return a.phone ? -1 : 1;
                return Integer.compare(b.rssi, a.rssi);
            }
        });
        invalidate();
    }

    public Bitmap snapshot(String place, int wifi, int ble, int cells) {
        int w = 1080;
        int h = 1350;
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);

        paint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF06110E, BG, 0xFF020504}, null, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.FILL);
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(0x333BFF9E);
        c.drawRect(32, 32, w - 32, h - 32, paint);

        textPaint.setTypeface(mono);
        textPaint.setColor(NEON);
        textPaint.setTextSize(76);
        c.drawText("Э Ф И Р", 72, 150, textPaint);
        textPaint.setTextSize(22);
        textPaint.setColor(DIM);
        c.drawText("РАДАР НЕВИДИМОГО МИРА", 76, 196, textPaint);
        textPaint.setColor(CYAN);
        textPaint.setTextSize(26);
        String placeText = place == null ? "МЕСТО: ПОИСК..." : "МЕСТО: " + place;
        c.drawText(trim(placeText, 44), 76, 246, textPaint);

        drawRadar(c, 540, 720, 310, 308, 6, true);

        textPaint.setTypeface(mono);
        int[] values = {wifi, ble, cells};
        String[] labels = {"WI-FI", "BLE", "СОТЫ"};
        for (int i = 0; i < 3; i++) {
            float x = 210 + i * 330;
            textPaint.setColor(NEON);
            textPaint.setTextSize(64);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(String.valueOf(values[i]), x, 1180, textPaint);
            textPaint.setColor(DIM);
            textPaint.setTextSize(20);
            c.drawText(labels[i], x, 1216, textPaint);
        }
        textPaint.setTextAlign(Paint.Align.LEFT);

        paint.setColor(0x553BFF9E);
        paint.setStrokeWidth(1.5f);
        c.drawLine(76, 1258, w - 76, 1258, paint);

        textPaint.setTypeface(monoNormal);
        textPaint.setColor(DIM);
        textPaint.setTextSize(18);
        String stamp = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                .format(new Date());
        c.drawText("ПАССИВНЫЙ СКАН · " + stamp, 76, 1302, textPaint);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        c.drawText("ETHER / ВНЕ СЕТИ", w - 76, 1302, textPaint);
        return bitmap;
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) * 0.44f;
        drawRadar(c, cx, cy, r, sweepAngle(), 6, false);
        if (animate) postInvalidateDelayed(33);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start = SystemClock.uptimeMillis();
    }

    private float sweepAngle() {
        return ((SystemClock.uptimeMillis() - start) % 5000L) / 5000f * 360f;
    }

    private void drawRadar(Canvas c, float cx, float cy, float r, float sweep,
                           int labelLimit, boolean poster) {
        float dp = density;
        if (poster) dp = 0; // для постера используем абсолютные px

        if (background == null || Math.abs(bgCx - cx) > 1 || Math.abs(bgCy - cy) > 1
                || Math.abs(bgR - r) > 1) {
            background = new RadialGradient(cx, cy, r * 1.3f,
                    new int[]{0xFF0A1A16, 0xFF050D0B, BG},
                    new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP);
            bgCx = cx;
            bgCy = cy;
            bgR = r;
        }
        paint.setShader(background);
        paint.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, r * 1.28f, paint);
        paint.setShader(null);

        // кольца
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 1; i <= 4; i++) {
            paint.setStrokeWidth(i == 4 ? 1.4f : 1f);
            paint.setColor(i == 4 ? 0x553BFF9E : 0x2A3BFF9E);
            c.drawCircle(cx, cy, r * i / 4f, paint);
        }

        // перекрестие и риски
        paint.setStrokeWidth(1f);
        paint.setColor(0x223BFF9E);
        c.drawLine(cx - r, cy, cx + r, cy, paint);
        c.drawLine(cx, cy - r, cx, cy + r, paint);
        for (int deg = 0; deg < 360; deg += 15) {
            double a = Math.toRadians(deg);
            float outer = (deg % 90 == 0) ? r : r * 0.985f;
            c.drawLine(cx + (float) Math.cos(a) * outer, cy + (float) Math.sin(a) * outer,
                    cx + (float) Math.cos(a) * r * 0.94f,
                    cy + (float) Math.sin(a) * r * 0.94f, paint);
        }

        // развёртка: хвост из линий
        for (int i = 0; i < 46; i++) {
            float a = sweep - i * 1.35f;
            int alpha = (int) (130 * (1f - i / 46f));
            paint.setColor((alpha << 24) | 0x003BFF9E);
            paint.setStrokeWidth(i == 0 ? 2.4f : 1.2f);
            double rad = Math.toRadians(a);
            c.drawLine(cx, cy,
                    cx + (float) Math.cos(rad) * r,
                    cy + (float) Math.sin(rad) * r, paint);
        }
        paint.setColor(0xAA3BFF9E);
        paint.setStrokeWidth(2.2f);
        double lead = Math.toRadians(sweep);
        c.drawLine(cx, cy, cx + (float) Math.cos(lead) * r,
                cy + (float) Math.sin(lead) * r, paint);

        long t = SystemClock.uptimeMillis() - start;
        if (!poster) hitPositions.clear();
        Set<String> currentIds = poster ? null : new HashSet<>();
        List<Blip> ordered = blips;
        int labelled = 0;
        for (Blip b : ordered) {
            int hash = b.id == null ? 0 : Math.abs(b.id.hashCode());
            double angle = Math.toRadians(hash % 360);
            float norm = clamp((b.rssi + 100f) / 70f);
            float radius = r * (0.92f - 0.74f * norm);
            float x = cx + (float) Math.cos(angle) * radius;
            float y = cy + (float) Math.sin(angle) * radius;
            if (!poster) {
                hitPositions.add(new BlipPos(b, x, y));
                currentIds.add(b.id);
                if (b.id != null) {
                    float[] prev = trails.get(b.id);
                    if (prev != null) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(1.2f);
                        paint.setColor(withAlpha(b.tracker ? MAGENTA
                                : b.kind == 0 ? NEON : b.kind == 1 ? CYAN : AMBER, 60));
                        c.drawLine(prev[0], prev[1], x, y, paint);
                    }
                    trails.put(b.id, new float[]{x, y});
                }
            }
            int color = b.tracker ? MAGENTA : b.kind == 0 ? NEON : b.kind == 1 ? CYAN : AMBER;
            float pulse = 0.5f + 0.5f * (float) Math.sin(t / 420.0 + hash);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(color, 28));
            c.drawCircle(x, y, (7f + pulse * 4f) * (poster ? 1.8f : 1f), paint);
            paint.setColor(color);
            if (b.tracker) {
                float s = (5.5f + pulse * 1.6f) * (poster ? 1.7f : 1f);
                c.save();
                c.rotate(45, x, y);
                c.drawRect(x - s, y - s, x + s, y + s, paint);
                c.restore();
            } else {
                c.drawCircle(x, y, (3.4f + pulse * 1.2f) * (poster ? 1.7f : 1f), paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            paint.setColor(withAlpha(color, 120));
            c.drawCircle(x, y, (8f + pulse * 6f) * (poster ? 1.7f : 1f), paint);
            if (b.phone) {
                paint.setColor(withAlpha(CYAN, 190));
                paint.setStrokeWidth(poster ? 2f : 1.4f);
                c.drawCircle(x, y, (13f + pulse * 4f) * (poster ? 1.7f : 1f), paint);
            }
            if (!poster && b.id != null && b.id.equals(selectedId)) {
                paint.setColor(0xFFFFFFFF);
                paint.setStrokeWidth(2f);
                c.drawCircle(x, y, (19f + pulse * 3f) * (poster ? 1.7f : 1f), paint);
            }

            if (b.label != null && !b.label.isEmpty() && labelled < labelLimit) {
                textPaint.setTypeface(mono);
                textPaint.setTextSize(poster ? 20 : 9 * dp);
                textPaint.setColor(withAlpha(color, 220));
                String label = trim(b.label, poster ? 22 : 16);
                float tw = textPaint.measureText(label);
                float tx = Math.min(x + 10 * (poster ? 1.8f : 1f), cx + r - tw);
                float ty = Math.max(y - 8 * (poster ? 1.8f : 1f), cy - r + 10);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xCC020806);
                float pad = poster ? 5 : 2.5f * dp;
                c.drawRect(tx - pad, ty - textPaint.getTextSize(),
                        tx + tw + pad, ty + pad, paint);
                c.drawText(label, tx, ty, textPaint);
                labelled++;
            }
        }

        if (!poster && currentIds != null) trails.keySet().retainAll(currentIds);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF3BFF9E);
        c.drawCircle(cx, cy, (3.8f) * (poster ? 1.6f : 1f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f);
        paint.setColor(0x883BFF9E);
        c.drawCircle(cx, cy, (10f) * (poster ? 1.6f : 1f), paint);

        // Центр = вы. Стрелка N показывает, где север относительно телефона.
        if (heading >= 0) {
            double na = Math.toRadians(-90 - heading);
            float inner = r * 0.93f;
            float outer = r * 1.0f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(poster ? 2.5f : 1.6f);
            paint.setColor(0xCCFFC857);
            c.drawLine(cx + (float) Math.cos(na) * inner,
                    cy + (float) Math.sin(na) * inner,
                    cx + (float) Math.cos(na) * outer,
                    cy + (float) Math.sin(na) * outer, paint);
            textPaint.setTypeface(mono);
            textPaint.setTextSize(poster ? 22 : 9 * dp);
            textPaint.setColor(0xFFFFC857);
            textPaint.setTextAlign(Paint.Align.CENTER);
            String[] card = {"С", "В", "Ю", "З"};
            for (int i = 0; i < 4; i++) {
                double a = Math.toRadians(-90 - heading + i * 90);
                textPaint.setColor(i == 0 ? 0xFFFFC857 : 0x886F8F93);
                textPaint.setTextSize(poster ? (i == 0 ? 22 : 18) : (i == 0 ? 9 * dp : 7.5f * dp));
                float rr = outer + (poster ? 18 : 10 * dp);
                c.drawText(card[i], cx + (float) Math.cos(a) * rr,
                        cy + (float) Math.sin(a) * rr + 4, textPaint);
            }
            textPaint.setTextAlign(Paint.Align.LEFT);
        }

        // куда смотрит задняя камера: отдельная голубая стрелка
        if (cameraHeading >= 0 && heading >= 0) {
            double ca = Math.toRadians(-90 + (cameraHeading - heading));
            float inner = r * 0.86f;
            float outer = r * 0.99f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(poster ? 2f : 1.4f);
            paint.setColor(0xCC54D9FF);
            c.drawLine(cx + (float) Math.cos(ca) * inner,
                    cy + (float) Math.sin(ca) * inner,
                    cx + (float) Math.cos(ca) * outer,
                    cy + (float) Math.sin(ca) * outer, paint);
            textPaint.setTypeface(mono);
            textPaint.setTextSize(poster ? 18 : 8 * dp);
            textPaint.setColor(0xFF54D9FF);
            textPaint.setTextAlign(Paint.Align.CENTER);
            float rr = outer + (poster ? 12 : 7 * dp);
            c.drawText("К", cx + (float) Math.cos(ca) * rr,
                    cy + (float) Math.sin(ca) * rr + 3, textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }

        // подписи шкалы силы сигнала
        textPaint.setTypeface(monoNormal);
        textPaint.setTextSize(poster ? 13 : 6.5f * dp);
        textPaint.setTextAlign(Paint.Align.LEFT);
        int[] levels = {-90, -70, -50};
        for (int level : levels) {
            float norm = clamp((level + 100f) / 70f);
            float rad = r * (0.92f - 0.74f * norm);
            textPaint.setColor(0x776F8F93);
            c.drawText(level + " dBm", cx + rad * 0.72f, cy - rad * 0.72f, textPaint);
        }
        textPaint.setTypeface(monoNormal);
        textPaint.setTextSize(poster ? 16 : 7.5f * dp);
        textPaint.setColor(DIM);
        textPaint.setTextAlign(Paint.Align.CENTER);
        c.drawText("ВЫ", cx, cy - (poster ? 18 : 9 * dp), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        textPaint.setTypeface(monoNormal);
        textPaint.setTextSize(poster ? 17 : 8 * dp);
        textPaint.setColor(DIM);
        textPaint.setTextAlign(Paint.Align.CENTER);
        c.drawText("ЦЕНТР = СИЛЬНЕЕ · КРАЙ = СЛАБЕЕ", cx,
                cy + r + (poster ? 32 : 12 * dp), textPaint);
        c.drawText("РАДИУС — СИЛА СИГНАЛА, НЕ НАПРАВЛЕНИЕ", cx,
                cy + r + (poster ? 58 : 24 * dp), textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);

        // сканлайны
        paint.setColor(0x08000000);
        paint.setStrokeWidth(1f);
        float step = poster ? 7f : 4f * dp;
        for (float y = cy - r; y < cy + r; y += step) {
            c.drawLine(cx - r, y, cx + r, y, paint);
        }

        // уголки
        paint.setColor(0xAA3BFF9E);
        paint.setStrokeWidth(poster ? 2f : 1.2f * dp);
        float m = poster ? 44 : 10 * dp;
        float a = r * 0.55f;
        c.drawLine(cx - a, cy - r - m, cx - a + m, cy - r - m, paint);
        c.drawLine(cx - a, cy - r - m, cx - a, cy - r, paint);
        c.drawLine(cx + a - m, cy - r - m, cx + a, cy - r - m, paint);
        c.drawLine(cx + a, cy - r - m, cx + a, cy - r, paint);
        c.drawLine(cx - a, cy + r + m, cx - a + m, cy + r + m, paint);
        c.drawLine(cx - a, cy + r + m, cx - a, cy + r, paint);
        c.drawLine(cx + a - m, cy + r + m, cx + a, cy + r + m, paint);
        c.drawLine(cx + a, cy + r + m, cx + a, cy + r, paint);
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, Math.max(1, max - 1)) + "…";
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                getResources().getDisplayMetrics());
    }
}
