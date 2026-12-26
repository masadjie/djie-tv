package com.serambi.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.View;
import android.view.ViewOutlineProvider;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Kartu saluran: logo stasiun di atas ubin terang, nomor dan namanya di bawah. */
final class Card extends View {
    final Channel channel;
    private final float u;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final TextPaint ink = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path clip = new Path();
    private final Bitmap logo;
    private boolean playing, liked;
    private static final LruCache<String, Bitmap> LOGOS = new LruCache<String, Bitmap>(9 << 20) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };
    /** Logo berhuruf putih perlu ubin gelap. */
    private static final Set<String> DARK = new HashSet<>(Arrays.asList("l_garuda_tv", "l_abc_australia", "l_the_indonesia_channel", "l_jogja_tv"));

    private static Bitmap logo(Context c, String n) {
        Bitmap b = LOGOS.get(n);
        if (b != null) return b;
        int id = c.getResources().getIdentifier(n, "drawable", c.getPackageName());
        if (id == 0) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        b = BitmapFactory.decodeResource(c.getResources(), id, o);
        if (b != null) LOGOS.put(n, b);
        return b;
    }

    Card(Context c, float u, Channel channel) {
        super(c);
        this.u = u; this.channel = channel;
        logo = logo(c, channel.logo());
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
        setContentDescription(channel.name);
    }

    void mark(boolean playing, boolean liked) { this.playing = playing; this.liked = liked; invalidate(); }

    @Override protected void onFocusChanged(boolean f, int d, android.graphics.Rect q) {
        super.onFocusChanged(f, d, q);
        Spring.to(this, Spring.SCALE, f ? 1.1f : 1, .4f, .7f);
        setTranslationZ(f ? 10 : 0);
        invalidate();
    }

    private static int shade(int c, float k) { return 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k) << 8 | (int) ((c & 255) * k); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        clip.reset();
        clip.addRoundRect(0, 0, w, h, 16 * u, 16 * u, Path.Direction.CW);
        setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 16 * u); } });
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), q = 16 * u, foot = 24 * u, top = h - foot;
        boolean f = isFocused(), dark = logo == null || DARK.contains(channel.logo());
        c.save();
        c.clipPath(clip);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        p.setShader(dark ? new LinearGradient(0, 0, w * .6f, top, shade(channel.color, .62f), shade(channel.color, .2f), Shader.TileMode.CLAMP)
                : new LinearGradient(0, 0, 0, top, 0xFFFFFFFF, 0xFFF1F2F6, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, top, p);
        // Kaki kartu memakai warna khas stasiunnya.
        p.setShader(new LinearGradient(0, 0, w, 0, shade(channel.color, f ? .8f : .46f), shade(channel.color, f ? .55f : .24f), Shader.TileMode.CLAMP));
        c.drawRect(0, top, w, h, p);
        p.setShader(null);
        c.restore();
        if (logo != null) {
            float k = Math.min((w - 40 * u) / logo.getWidth(), (top - 20 * u) / logo.getHeight()), a = logo.getWidth() * k / 2, b = logo.getHeight() * k / 2;
            r.set(w / 2 - a, top / 2 - b, w / 2 + a, top / 2 + b);
            p.setFilterBitmap(true);
            c.drawBitmap(logo, null, r, p);
        } else {
            ink.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            ink.setTextAlign(Paint.Align.CENTER);
            ink.setColor(0xFFFFFFFF);
            ink.setTextSize(21 * u);
            float wide = ink.measureText(channel.name), room = w - 28 * u;
            if (wide > room) ink.setTextSize(21 * u * room / wide);
            c.drawText(channel.name, w / 2, top / 2 + ink.getTextSize() * .35f, ink);
        }
        ink.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        ink.setTextAlign(Paint.Align.LEFT);
        ink.setTextSize(11 * u);
        float base = top + foot / 2 + 4 * u, x = 11 * u;
        if (playing) { p.setColor(0xFFFF5A4F); c.drawCircle(x + 3.5f * u, top + foot / 2, 3.8f * u, p); x += 13 * u; }
        ink.setColor(0x99FFFFFF);
        String no = String.valueOf(channel.number);
        c.drawText(no, x, base, ink);
        x += ink.measureText(no) + 6 * u;
        ink.setColor(0xFFFFFFFF);
        c.drawText(TextUtils.ellipsize(channel.name, ink, w - x - (liked ? 26 : 10) * u, TextUtils.TruncateAt.END).toString(), x, base, ink);
        if (liked) { ink.setTextAlign(Paint.Align.RIGHT); ink.setTextSize(13 * u); ink.setColor(0xFFFFD98A); c.drawText("★", w - 9 * u, base + u, ink); }
        p.setStyle(Paint.Style.STROKE);
        float line = (f ? 3 : 1) * u;
        p.setStrokeWidth(line);
        p.setColor(f ? 0xFFFFFFFF : 0x2EFFFFFF);
        r.set(line / 2, line / 2, w - line / 2, h - line / 2);
        c.drawRoundRect(r, q - line / 2, q - line / 2, p);
    }
}
