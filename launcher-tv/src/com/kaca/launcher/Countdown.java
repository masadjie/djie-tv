package com.kaca.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Hitung mundur jam, menit, detik. Angka yang berganti bergulir ke atas. */
final class Countdown extends View {
    private static final long ROLL = 420;
    private final float u;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long start, target, rolled;
    private String now = "000000", old = now;
    private boolean awake;
    private final Runnable tick = this::tick;
    Runnable onZero;

    Countdown(Context c, float u) {
        super(c);
        this.u = u;
        forceHasOverlappingRendering(false);
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        p.setTextAlign(Paint.Align.CENTER);
    }

    void set(long start, long target) { this.start = start; this.target = target; tick(); }
    void setAwake(boolean on) { awake = on; tick(); }

    private void tick() {
        removeCallbacks(tick);
        long t = System.currentTimeMillis();
        long left = Math.max(0, (target - t + 999) / 1000);
        String s = String.format(java.util.Locale.US, "%02d%02d%02d", left / 3600, left / 60 % 60, left % 60);
        if (!s.equals(now)) { old = now; now = s; rolled = t; invalidate(); }
        if (target > 0 && left == 0 && awake && onZero != null) post(onZero);
        if (awake && target > t) postDelayed(tick, Math.max(20, (target - t) % 1000 + 4));
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        bar.setShader(new LinearGradient(0, 0, w, 0, 0xFFFFD9A0, 0xFFFF9466, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas c) {
        float size = 62 * u, cell = 37 * u, gap = 17 * u, base = 56 * u, x = 0;
        float k = Math.min(1, (System.currentTimeMillis() - rolled) / (float) ROLL);
        float e = 1 - (1 - k) * (1 - k) * (1 - k);
        for (int i = 0; i < 6; i++) {
            float cx = x + cell / 2;
            if (now.charAt(i) == old.charAt(i) || k >= 1) digit(c, now.charAt(i), cx, base, size, 1);
            else {
                digit(c, old.charAt(i), cx, base - e * size * .5f, size * (1 - .25f * e), 1 - e);
                digit(c, now.charAt(i), cx, base + (1 - e) * size * .5f, size * (.75f + .25f * e), e);
            }
            x += cell;
            if (i % 2 == 1) {
                p.setTextSize(11 * u);
                p.setColor(0xB3FFFFFF);
                c.drawText(i == 1 ? T.s("jam") : i == 3 ? T.s("menit") : T.s("detik"), x - cell, base + 19 * u, p);
                if (i < 5) {
                    p.setTextSize(size * .72f);
                    p.setColor(0x80FFFFFF);
                    c.drawText(":", x + gap / 2, base - 6 * u, p);
                    x += gap;
                }
            }
        }
        float y = base + 33 * u, h = 2.2f * u, done = target <= start ? 0 : Math.max(0, Math.min(1, (System.currentTimeMillis() - start) / (float) (target - start)));
        p.setColor(0x33FFFFFF);
        c.drawRoundRect(0, y - h, x, y + h, h, h, p);
        c.drawRoundRect(0, y - h, Math.max(2 * h, x * done), y + h, h, h, bar);
        p.setColor(0x4DFFB07A);
        c.drawCircle(Math.max(h, x * done), y, 7 * u, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(Math.max(h, x * done), y, 3.6f * u, p);
        if (k < 1) postInvalidateOnAnimation();
    }

    private void digit(Canvas c, char d, float x, float y, float size, float a) {
        p.setTextSize(size);
        p.setColor(Math.round(255 * Math.max(0, Math.min(1, a))) << 24 | 0xFFFFFF);
        c.drawText(String.valueOf(d), x, y, p);
    }
}
