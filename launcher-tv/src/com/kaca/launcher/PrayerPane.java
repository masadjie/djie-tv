package com.kaca.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.graphics.BitmapShader;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import java.util.Locale;

/** Panel besar: shalat berikutnya, enam waktu hari ini, cuaca, dan masjid di atas kaca buram. */
final class PrayerPane extends View {
    private final float u;
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG), box = new Paint(Paint.ANTI_ALIAS_FLAG), flat = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Typeface bold = Typeface.create("sans-serif-medium", Typeface.NORMAL), plain = Typeface.create("sans-serif", Typeface.NORMAL);
    private City city;
    private Weather weather;
    private Bitmap plate;
    private boolean night = true, live;
    private final Paint side = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), base = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG);

    PrayerPane(Context c, float u) { super(c); this.u = u; forceHasOverlappingRendering(false); }

    void set(City c, Weather w) { city = c; weather = w; invalidate(); }
    /** Pemandangan 3D sudah tampil di belakang; kaca polos tidak diperlukan lagi. */
    void setLive() { live = true; invalidate(); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        side.setShader(new LinearGradient(0, 0, w * .5f, 0, new int[]{0xB3050814, 0x7A050814, 0x00050814}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        base.setShader(new LinearGradient(0, h * .5f, 0, h, 0x00050814, 0x8C050814, Shader.TileMode.CLAMP));
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1, u));
        rim.setShader(new LinearGradient(0, 0, w * .4f, h, 0x8CFFFFFF, 0x26FFFFFF, Shader.TileMode.CLAMP));
    }

    void setPlate(Bitmap b, boolean night) { plate = b; this.night = night; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        if (live) {
            float r = 32 * u, e = Math.max(1, u) / 2, w = getWidth(), h = getHeight();
            c.drawRoundRect(0, 0, w, h, r, r, side);
            c.drawRoundRect(0, 0, w, h, r, r, base);
            c.drawRoundRect(e, e, w - e, h - e, r, r, rim);
        } else if (plate != null) c.drawBitmap(plate, 0, 0, flat);
        float x = 32 * u;
        if (city == null) {
            write(c, T.s("Waktu shalat"), x, 104, 40, Color.WHITE, bold);
            write(c, T.s("Pilih kota dulu supaya jadwal dan cuacanya tepat."), x, 134, 15, 0xD9FFFFFF, plain);
            return;
        }
        long now = System.currentTimeMillis();
        long[] today = Prayer.times(city, now), n = Adzan.next(city, now);
        boolean ringing = AdzanService.playing >= 0;
        write(c, city.name, x, 39, 13, 0xD9FFFFFF, bold);
        if (ringing) {
            write(c, T.s("Waktunya ") + Prayer.name(AdzanService.playing), x, 118, 44, Color.WHITE, bold);
            write(c, T.s("Adzan sedang berkumandang"), x, 146, 15, 0xE6FFFFFF, plain);
        } else write(c, T.s("Menuju ") + Prayer.name((int) n[0]) + "  " + T.hour(n[1]), x, 69, 21, Color.WHITE, bold);
        if (weather != null && weather.fresh()) weather(c);
        float gap = 9 * u, w = (getWidth() - 2 * 26 * u - 5 * gap) / 6, h = 62 * u, y = getHeight() - 24 * u - h;
        for (int i = 0; i < 6; i++) {
            float l = 26 * u + i * (w + gap);
            // Isya sudah lewat: Subuh yang disorot adalah untuk besok.
            boolean next = i == n[0], past = today[i] <= now && !next;
            card(c, l, y, w, h, next ? 0xF7FFFFFF : 0x6B0A0F20, !next);
            text.setTextAlign(Paint.Align.CENTER);
            write(c, Prayer.name(i), l + w / 2, y / u + 23, 12.5f, next ? 0xCC14161C : past ? 0x8CFFFFFF : 0xD9FFFFFF, bold);
            write(c, T.hour(next ? n[1] : today[i]), l + w / 2, y / u + 49, 23, next ? 0xFF14161C : past ? 0x99FFFFFF : Color.WHITE, bold);
            text.setTextAlign(Paint.Align.LEFT);
        }
    }

    private void weather(Canvas c) {
        float w = 236 * u, h = 134 * u, l = getWidth() - 26 * u - w, y = 58 * u;
        card(c, l, y, w, h, 0x6B0A0F20, true);
        Weather.icon(c, l + 38 * u, y + 38 * u, 23 * u, weather.kind, night);
        write(c, weather.temp + "\u00B0", l + 74 * u, 58 + 49, 36, Color.WHITE, bold);
        write(c, weather.name(), l + 140 * u, 58 + 33, 14, Color.WHITE, bold);
        write(c, T.s("Terasa ") + weather.feels + "\u00B0", l + 140 * u, 58 + 51, 11.5f, 0xBFFFFFFF, plain);
        text.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 4; i++) {
            float x = l + w * (i + .5f) / 4;
            write(c, String.format(Locale.US, T.id() ? "%02d.00" : "%02d:00", weather.hour[i]), x, 58 + 81, 10.5f, 0xB3FFFFFF, plain);
            Weather.icon(c, x, y + 95 * u, 9.5f * u, weather.hourKind[i], weather.hour[i] < 6 || weather.hour[i] >= 18);
            write(c, weather.hourTemp[i] + "\u00B0", x, 58 + 122, 12.5f, Color.WHITE, bold);
        }
        text.setTextAlign(Paint.Align.LEFT);
    }

    private void card(Canvas c, float l, float y, float w, float h, int fill, boolean line) {
        float r = 18 * u;
        box.setStyle(Paint.Style.FILL);
        box.setColor(fill);
        c.drawRoundRect(l, y, l + w, y + h, r, r, box);
        if (!line) return;
        box.setStyle(Paint.Style.STROKE);
        box.setStrokeWidth(u);
        box.setColor(0x33FFFFFF);
        c.drawRoundRect(l, y, l + w, y + h, r, r, box);
    }

    private void write(Canvas c, String s, float x, float y, float size, int color, Typeface f) {
        text.setTypeface(f);
        text.setTextSize(size * u);
        text.setColor(color);
        c.drawText(s, x, y * u, text);
    }

    // ---------------------------------------------------------------- lukisan kaca

    /** Dipakai sebelum pemandangan 3D siap, atau bila GPU menolaknya: kaca buram berisi pemandangan di belakang panel yang sudah diburamkan. */
    static Bitmap plate(Bitmap scene, int px, int py, int w, int h, int screenW, int screenH, float u) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888), soft = Art.soft(scene);
        Canvas c = new Canvas(b);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        float r = 32 * u, e = Math.max(1, u);
        BitmapShader s = new BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(screenW / (float) soft.getWidth(), screenH / (float) soft.getHeight());
        m.postTranslate(-px, -py);
        s.setLocalMatrix(m);
        q.setShader(s);
        c.drawRoundRect(0, 0, w, h, r, r, q);
        q.setShader(new LinearGradient(0, 0, 0, h, 0x3DFFFFFF, 0x14FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(0, 0, w, h, r, r, q);
        q.setStyle(Paint.Style.STROKE);
        q.setStrokeWidth(e);
        q.setShader(new LinearGradient(0, 0, w * .4f, h, 0x8CFFFFFF, 0x21FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(e / 2, e / 2, w - e / 2, h - e / 2, r, r, q);
        return b;
    }
}
