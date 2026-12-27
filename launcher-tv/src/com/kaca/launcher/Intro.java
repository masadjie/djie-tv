package com.kaca.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import java.util.Random;

/** Animasi pembuka sekali tiap TV dinyalakan: matahari terbit di balik lempeng kaca, lalu nama muncul. */
final class Intro extends View {
    /** Detik ke berapa Beranda mulai masuk, dan kapan semuanya selesai. */
    static final float HOME = 3.5f, END = 4.3f;
    private final float u;
    private final String name, line;
    private final Runnable home, done;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path pane = new Path();
    private final Camera cam = new Camera();
    private final Matrix turn = new Matrix();
    private final Bitmap glow = glow();
    private final float[] dust = new float[40 * 4];
    private long start;
    private float skip = -1;
    private boolean sent, ended;

    Intro(Context c, float u, String name, String line, Runnable home, Runnable done) {
        super(c);
        this.u = u; this.name = name; this.line = line; this.home = home; this.done = done;
        Random n = new Random(12);
        for (int i = 0; i < dust.length; i++) dust[i] = n.nextFloat();
        ink.setTextAlign(Paint.Align.LEFT);
        cam.setLocation(0, 0, -14);
    }

    private static Bitmap glow() {
        Bitmap b = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        q.setShader(new RadialGradient(80, 80, 80, new int[]{0xFFFFC27A, 0x8CFF8A4C, 0x26E0588A, 0x00602A8C}, new float[]{0, .26f, .62f, 1}, Shader.TileMode.CLAMP));
        new Canvas(b).drawCircle(80, 80, 80, q);
        return b;
    }

    /** Tombol apa pun mempersingkat animasi. */
    void hurry() { if (skip < 0 && start > 0) skip = Math.max(0, HOME - now()); }

    private float now() { return (System.nanoTime() - start) / 1e9f + Math.max(0, skip); }

    /** Nilai 0..1 yang melambat di akhir, dari detik a sampai b. */
    private static float ease(float t, float a, float b) { float k = Math.max(0, Math.min(1, (t - a) / (b - a))); return 1 - (1 - k) * (1 - k) * (1 - k); }

    private void light(Canvas c, float x, float y, float s, float a) {
        p.setAlpha((int) (255 * Math.max(0, Math.min(1, a))));
        r.set(x - s, y - s, x + s, y + s);
        c.drawBitmap(glow, null, r, p);
    }

    @Override protected void onDraw(Canvas c) {
        if (start == 0) start = System.nanoTime();
        float t = now(), w = getWidth(), h = getHeight(), x = w / 2, y = h * .4f, out = ease(t, HOME, END);
        if (t >= HOME && !sent) { sent = true; post(home); }
        if (t >= END) { if (!ended) { ended = true; post(done); } return; }
        c.drawColor((int) (255 * (1 - out)) << 24 | 0x070914);
        c.save();
        c.scale(1 + .35f * out, 1 + .35f * out, x, y);
        float show = 1 - out, rise = ease(t, .15f, 1.7f), sy = y + (92 - 122 * rise) * u, sx = x + 30 * u;
        light(c, sx, sy, (120 + 420 * ease(t, .1f, 2.4f)) * u, show * .85f * rise);
        for (int i = 0; i < dust.length; i += 4) {
            float q = (dust[i + 1] + t * (.05f + .07f * dust[i + 2])) % 1, a = (float) Math.sin(q * Math.PI) * ease(t, .4f, 1.8f) * show;
            light(c, w * dust[i] + 14 * u * (float) Math.sin(t + i), h * (1.05f - 1.1f * q), (2.5f + 5 * dust[i + 3]) * u, a * .8f);
        }
        // Matahari.
        ink.setShader(new LinearGradient(0, sy - 46 * u, 0, sy + 46 * u, 0xFFFFE3AE, 0xFFFF7A52, Shader.TileMode.CLAMP));
        ink.setAlpha((int) (255 * rise * show));
        c.drawCircle(sx, sy, 46 * u, ink);
        // Lempeng kaca berputar masuk, menangkap cahaya matahari di belakangnya.
        float in = ease(t, .55f, 1.75f), pw = 78 * u, ph = 50 * u, py = y + 24 * u + (1 - in) * 60 * u;
        if (in > 0) {
            c.save();
            cam.save();
            cam.rotateY(-74 * (1 - in) + 5 * (float) Math.sin(t * 1.2f) * in);
            cam.rotateX(18 * (1 - in));
            cam.getMatrix(turn);
            cam.restore();
            turn.preTranslate(-(x - 10 * u), -py);
            turn.postTranslate(x - 10 * u, py);
            c.concat(turn);
            r.set(x - 10 * u - pw, py - ph, x - 10 * u + pw, py + ph);
            RectF box = new RectF(r);
            pane.rewind();
            pane.addRoundRect(box, 26 * u, 26 * u, Path.Direction.CW);
            c.save();
            c.clipPath(pane);
            c.drawColor((int) (0xC4 * in * show) << 24 | 0x8460AC);
            light(c, sx, sy, 98 * u, in * show);
            light(c, sx, sy, 62 * u, .8f * in * show);
            float beam = box.left - 60 * u + (box.width() + 120 * u) * ease(t, 1.5f, 2.6f);
            ink.setShader(new LinearGradient(beam - 34 * u, 0, beam + 34 * u, 26 * u, new int[]{0, 0x66FFFFFF, 0}, null, Shader.TileMode.CLAMP));
            ink.setAlpha((int) (255 * show));
            c.drawRect(box, ink);
            c.restore();
            ink.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom, new int[]{0xF2FFFFFF, 0x4DFFFFFF, 0xA6FFFFFF}, null, Shader.TileMode.CLAMP));
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeWidth(1.8f * u);
            ink.setAlpha((int) (255 * in * show));
            c.drawRoundRect(box, 26 * u, 26 * u, ink);
            ink.setStyle(Paint.Style.FILL);
            c.restore();
        }
        // Nama: huruf demi huruf naik dan merapat.
        ink.setShader(null);
        ink.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        ink.setTextSize(58 * u);
        float gap = (3 + 16 * (1 - ease(t, 1.35f, 2.7f))) * u, full = -gap;
        for (int i = 0; i < name.length(); i++) full += ink.measureText(name, i, i + 1) + gap;
        float lx = x - full / 2;
        for (int i = 0; i < name.length(); i++) {
            float k = ease(t, 1.35f + .09f * i, 2.15f + .09f * i);
            ink.setColor(0xFFFFFFFF);
            ink.setAlpha((int) (255 * k * show));
            c.drawText(name, i, i + 1, lx, h * .685f + 34 * u * (1 - k), ink);
            lx += ink.measureText(name, i, i + 1) + gap;
        }
        ink.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        ink.setTextSize(16 * u);
        ink.setColor(0xFFFFE3C4);
        ink.setAlpha((int) (215 * ease(t, 2.1f, 3) * show));
        c.drawText(line, x - ink.measureText(line) / 2, h * .75f, ink);
        c.restore();
        postInvalidateOnAnimation();
    }
}
