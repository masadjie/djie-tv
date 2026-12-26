package com.kaca.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import java.util.Random;

/** Latar layar penuh: pemandangan langit yang bergerak pelan, atau warna dari film yang dipilih. */
final class Backdrop extends View {
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect full = new Rect();
    private final RectF band = new RectF();
    private Bitmap from, to, scene, clouds;
    private RectF grow;
    private final android.graphics.Path hole = new android.graphics.Path();
    private float t = 1, life;
    private ValueAnimator anim;
    private boolean awake, stars;
    private int gloom;
    private final float[] star = new float[34 * 3], drop = new float[60 * 3], lines = new float[60 * 4];

    Backdrop(Context c) {
        super(c);
        Random r = new Random(3);
        for (int i = 0; i < star.length; i++) star[i] = r.nextFloat();
        for (int i = 0; i < drop.length; i++) drop[i] = r.nextFloat();
    }

    void show(Bitmap b) { show(b, null); }

    /** Bila start diisi, gambar membesar dari kotak itu sampai memenuhi layar. */
    void show(Bitmap b, RectF start) {
        if (b == to) return;
        if (anim != null) anim.cancel();
        grow = start;
        from = to;
        to = b;
        t = from == null ? 1 : 0;
        if (from != null) {
            anim = ValueAnimator.ofFloat(0, 1).setDuration(start == null ? 700 : 820);
            anim.addUpdateListener(v -> { t = (float) v.getAnimatedValue(); invalidate(); });
            anim.start();
        }
        invalidate();
    }

    void setSky(Bitmap scene, Bitmap clouds, int gloom, boolean stars) {
        boolean live = to == this.scene && to != null;
        this.scene = scene; this.clouds = clouds; this.gloom = gloom; this.stars = stars;
        if (live) show(scene);
    }

    void showSky() { if (scene != null) show(scene); }

    /** Gerak latar hanya berjalan saat launcher terlihat, supaya TV tidak bekerja percuma. */
    void setAwake(boolean on) { awake = on; }

    /** Dipanggil dari satu irama bersama, supaya semua gerakan digambar dalam satu kali kerja. */
    void beat(float dt) {
        if (!awake || to == null || to != scene) return;
        life += dt;
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { full.set(0, 0, w, h); }

    @Override protected void onDraw(Canvas c) {
        if (t >= 1) from = null;
        if (from != null) { paint.setAlpha(255); c.drawBitmap(from, null, full, paint); }
        if (grow != null && from != null && to != null) {
            float e = 1 - (float) Math.pow(1 - t, 4), q = 1 - e;
            band.set(grow.left * q, grow.top * q, grow.right * q + getWidth() * e, grow.bottom * q + getHeight() * e);
            float r = 26 * q * getHeight() / 540f;
            hole.rewind();
            hole.addRoundRect(band, r, r, android.graphics.Path.Direction.CW);
            c.save();
            c.clipPath(hole);
            paint.setAlpha(255);
            c.drawBitmap(to, null, band, paint);
            c.restore();
            return;
        }
        if (to != null) { paint.setAlpha((int) (255 * t)); c.drawBitmap(to, null, full, paint); }
        if (to == null || to != scene) return;
        int w = getWidth(), h = getHeight();
        float u = h / 540f;
        if (stars) for (int i = 0; i < star.length; i += 3) {
            float glow = .5f + .5f * (float) Math.sin(life * (.6f + star[i + 2] * 1.6f) + star[i + 2] * 40);
            dot.setColor((int) (t * (50 + 170 * glow)) << 24 | 0xFFFFFF);
            c.drawCircle(star[i] * w, star[i + 1] * h * .46f, (.6f + star[i + 2] * .9f) * u, dot);
        }
        // Dua lapis awan dengan kecepatan berbeda.
        if (clouds != null) for (int k = 0; k < 2; k++) {
            float cw = w * (k == 0 ? 1.15f : 1.7f), ch = h * (k == 0 ? .3f : .42f), x = -(life * (k == 0 ? 5 : 9) * u + k * w * .4f) % cw;
            paint.setAlpha((int) (t * (k == 0 ? 200 : 255)));
            for (float l = x; l < w; l += cw) { band.set(l, h * (k == 0 ? .02f : .06f), l + cw, h * (k == 0 ? .02f : .06f) + ch); c.drawBitmap(clouds, null, band, paint); }
        }
        if (gloom == 2) {
            for (int i = 0, j = 0; i < drop.length; i += 3, j += 4) {
                float s = .75f + drop[i + 2] * .6f, y = (drop[i + 1] + life * s * .9f) % 1 * h * 1.1f - h * .05f, x = drop[i] * w * 1.1f - y * .08f;
                lines[j] = x; lines[j + 1] = y; lines[j + 2] = x - 1.6f * u * s; lines[j + 3] = y + 17 * u * s;
            }
            dot.setColor((int) (t * 64) << 24 | 0xD5E6FF);
            dot.setStrokeWidth(1.1f * u);
            c.drawLines(lines, dot);
        }
    }
}
