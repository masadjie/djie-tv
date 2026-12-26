package com.kaca.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.Date;

/**
 * Mode cozy: jam besar, waktu shalat berikutnya, cuaca, dan satu lentera berayun.
 * Hanya lentera kecil yang digambar ulang; sisanya diam, supaya prosesor TV hampir menganggur.
 */
final class Calm extends FrameLayout {
    static final int LANTERN = 0, DARK = 1, STYLES = 2;
    private final float u;
    private final ImageView back;
    private final TextView clock, date, next;
    private final FrameLayout words;
    private final Lamp lamp;
    private int style, minute;

    Calm(Context c, float u, int style) {
        super(c);
        this.u = u;
        setBackgroundColor(Color.BLACK);
        back = new ImageView(c);
        back.setScaleType(ImageView.ScaleType.FIT_XY);
        addView(back, new LayoutParams(-1, -1));
        words = new FrameLayout(c);
        addView(words, new LayoutParams(-1, -1));
        clock = text(132, "sans-serif-thin", 190);
        date = text(18, "sans-serif-light", 168);
        next = text(18, "sans-serif-light", 344);
        lamp = new Lamp(c);
        LayoutParams p = new LayoutParams(Math.round(150 * u), Math.round(250 * u), Gravity.TOP | Gravity.RIGHT);
        p.rightMargin = Math.round(70 * u);
        addView(lamp, p);
        setStyle(style);
    }

    private TextView text(float size, String font, float y) {
        TextView v = new TextView(getContext());
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * u);
        v.setTypeface(Typeface.create(font, Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        LayoutParams p = new LayoutParams(-1, -2);
        p.topMargin = Math.round(y * u);
        words.addView(v, p);
        return v;
    }

    int style() { return style; }

    void setStyle(int s) {
        style = s;
        boolean on = s == LANTERN;
        back.setVisibility(on ? VISIBLE : GONE);
        lamp.setVisibility(on ? VISIBLE : GONE);
        clock.setTextColor(on ? 0xFFFFE9CC : 0xFF8F8474);
        date.setTextColor(on ? 0xB3FFE0B8 : 0xFF655C50);
        next.setTextColor(on ? 0xB3FFE0B8 : 0xFF655C50);
        lamp.setAwake(on);
    }

    /** Pemandangan yang sama dengan Beranda, diredupkan jauh. */
    static Bitmap paint(int period, int gloom) {
        Bitmap b = Sky.scene(period, gloom).copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(b);
        Paint q = new Paint(Paint.DITHER_FLAG);
        q.setShader(new LinearGradient(0, 0, 0, b.getHeight(), new int[]{0xC7000000, 0x9E000000, 0xDB000000}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, b.getWidth(), b.getHeight(), q);
        q.setShader(new RadialGradient(b.getWidth() * .85f, b.getHeight() * .32f, b.getWidth() * .34f, 0x3DFFA24D, 0x00FFA24D, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, b.getWidth(), b.getHeight(), q);
        return b;
    }

    void setBack(Bitmap b) { back.setImageBitmap(b); }

    /** Dipanggil sekali tiap menit. */
    void update(City city, Weather w) {
        Date now = new Date();
        clock.setText(T.hour(now.getTime()));
        String day = T.day(now.getTime());
        date.setText(w != null && w.fresh() ? day + "   ·   " + w.temp + "\u00B0 " + w.name() : day);
        if (city != null) {
            long[] n = Adzan.next(city, now.getTime());
            long left = (n[1] - now.getTime() + 59_999) / 60_000;
            next.setText(Prayer.name((int) n[0]) + " " + T.hour(n[1]) + "   ·   "
                    + (left >= 60 ? left / 60 + T.s(" jam ") : "") + left % 60 + T.s(" menit lagi"));
        }
        // Bergeser sedikit tiap menit supaya gambar diam tidak membekas di layar.
        minute++;
        words.setTranslationX(14 * u * (float) Math.sin(minute * .7));
        words.setTranslationY(10 * u * (float) Math.cos(minute * .9));
    }

    void stop() { lamp.setAwake(false); }

    /** Lentera kecil, sepuluh gambar per detik. */
    private final class Lamp extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private Bitmap body;
        private float t;
        private boolean awake;
        private final Runnable tick = this::step;

        Lamp(Context c) { super(c); }

        void setAwake(boolean on) {
            awake = on;
            removeCallbacks(tick);
            if (on) postDelayed(tick, 100);
        }

        private void step() { t += .1f; invalidate(); if (awake) postDelayed(tick, 100); }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            body = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(body);
            c.scale(u, u);
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            q.setShader(new RadialGradient(75, 172, 74, new int[]{0x85FFB45E, 0x2EFF9A3C, 0x00FF9A3C}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
            c.drawCircle(75, 172, 74, q);
            q.setShader(null);
            q.setColor(0xFF6B4A30);
            c.drawRect(74.4f, 0, 75.6f, 136, q);
            Path cap = new Path();
            cap.moveTo(75, 128); cap.quadTo(78, 140, 93, 150); cap.lineTo(57, 150); cap.quadTo(72, 140, 75, 128); cap.close();
            c.drawPath(cap, q);
            c.drawRoundRect(60, 196, 90, 202, 3, 3, q);
            Path b = new Path();
            b.moveTo(60, 151); b.lineTo(90, 151); b.lineTo(97, 173); b.lineTo(89, 196); b.lineTo(61, 196); b.lineTo(53, 173); b.close();
            q.setShader(new LinearGradient(0, 151, 0, 196, 0xFFFFE2A6, 0xFFF08A35, Shader.TileMode.CLAMP));
            c.drawPath(b, q);
            q.setShader(null);
            q.setStyle(Paint.Style.STROKE);
            q.setStrokeWidth(2);
            c.drawPath(b, q);
            c.drawLine(68, 151, 66, 196, q);
            c.drawLine(82, 151, 84, 196, q);
            c.drawLine(53, 173, 97, 173, q);
        }

        @Override protected void onDraw(Canvas c) {
            if (body == null) return;
            c.rotate(2.6f * (float) Math.sin(t * .8f) + .6f * (float) Math.sin(t * 1.9f), getWidth() / 2f, -30 * u);
            p.setAlpha(228 + (int) (27 * Math.sin(t * 1.3f)));
            c.drawBitmap(body, 0, 0, p);
        }
    }
}
