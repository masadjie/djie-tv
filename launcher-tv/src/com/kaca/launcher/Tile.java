package com.kaca.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewOutlineProvider;

/** Kartu aplikasi atau sampul film. Yang dipilih terangkat mendekat seperti di Vision Pro. */
final class Tile extends View {
    static final int WIDE = 0, ICON = 1, POSTER = 2;

    /** App atau Film. */
    final Object item;
    private final int kind;
    private Bitmap card;
    private final Paint flat = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float radius, u;
    /** Nama aplikasi, tampil di bawah ikon yang sedang dipilih. */
    private final String name;
    private String shown;

    Tile(Context c, Object item, String name, int kind, Bitmap card, float u) {
        super(c);
        this.item = item; this.kind = kind; this.card = card; this.u = u; this.name = name;
        radius = radius(kind) * u;
        ring.setStyle(Paint.Style.STROKE);
        setFocusable(true);
        setFocusableInTouchMode(false);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
        setContentDescription(name);
        setCameraDistance(2600 * u);
        forceHasOverlappingRendering(false);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius); }
        });
    }

    private static float radius(int kind) { return kind == ICON ? 39 : 14; }

    void setCard(Bitmap b) { card = b; invalidate(); }

    /** Ikon mengambang naik turun, masing-masing dengan irama sendiri. */
    void drift(float t, int i) {
        float k = isFocused() ? .5f : 1;
        setTranslationY(k * u * (3.4f * (float) Math.sin(t * 1.25f + i * 1.9f) + 1.1f * (float) Math.sin(t * 2.1f + i * 2.7f)));
        setRotation(k * 1.7f * (float) Math.sin(t * .9f + i * 2.3f));
    }

    /** Menyatukan alas, gambar, sudut bulat, dan garis tepi menjadi satu gambar siap tempel. */
    static Bitmap bake(Bitmap src, int kind, int color, int w, int h, float u, float progress) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float radius = radius(kind) * u;
        RectF r = new RectF(0, 0, w, h), ir = new RectF(r);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        if (kind == ICON) {
            p.setShader(new LinearGradient(0, 0, 0, h, Art.mix(color, 0xFFFFFFFF, .10f), Art.mix(color, 0xFF000000, .42f), Shader.TileMode.CLAMP));
            c.drawRoundRect(r, radius, radius, p);
            ir.inset(h * .2f, h * .2f);
        }
        BitmapShader s = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float k = Math.max(ir.width() / src.getWidth(), ir.height() / src.getHeight());
        Matrix m = new Matrix();
        m.setScale(k, k);
        m.postTranslate(ir.centerX() - src.getWidth() * k / 2, ir.centerY() - src.getHeight() * k / 2);
        s.setLocalMatrix(m);
        p.setShader(s);
        float q = kind == ICON ? ir.width() * .24f : radius;
        c.drawRoundRect(ir, q, q, p);
        if (kind == ICON) {
            // Kilau di separuh atas, seperti permukaan kaca cembung.
            p.setShader(new LinearGradient(0, 0, 0, h * .5f, 0x4DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawOval(w * .14f, h * .02f, w * .86f, h * .5f, p);
        }
        p.setShader(null);
        if (progress > 0) {
            float x = 9 * u, y = h - 9 * u, t = 1.6f * u;
            p.setColor(0x66FFFFFF);
            c.drawRoundRect(x, y - t, w - x, y + t, t, t, p);
            p.setColor(0xFFFFFFFF);
            c.drawRoundRect(x, y - t, x + (w - 2 * x) * progress, y + t, t, t, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u);
        p.setColor(0x2EFFFFFF);
        c.drawRoundRect(u / 2, u / 2, w - u / 2, h - u / 2, radius - u / 2, radius - u / 2, p);
        return out;
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (kind == ICON && card != null) {
            // Bayangan di bawah ikon membawa sedikit warna ikonnya.
            int c = Art.mix(card.getPixel(w / 2, Math.min(card.getHeight() - 1, h / 9)), 0xFF000000, .35f) & 0xFFFFFF;
            shade.setShader(new android.graphics.RadialGradient(0, 0, 1, 0xB3000000 | c, c, Shader.TileMode.CLAMP));
        }
        sheen.setShader(new LinearGradient(0, 0, w * .55f, h * .8f, 0x3DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (kind == ICON) {
            c.save();
            c.translate(w / 2f, h + 5 * u);
            c.scale(w * .42f, 8 * u);
            c.drawCircle(0, 0, 1, shade);
            c.restore();
        }
        if (card != null) c.drawBitmap(card, 0, 0, flat);
        else {
            ring.setStyle(Paint.Style.FILL);
            ring.setColor(0x24FFFFFF);
            c.drawRoundRect(0, 0, w, h, radius, radius, ring);
            ring.setStyle(Paint.Style.STROKE);
        }
        if (!isFocused()) return;
        c.drawRoundRect(0, 0, w, h, radius, radius, sheen);
        float e = 2.4f * u, g = e + u;
        // Garis gelap tipis di dalam, supaya pilihan tetap jelas di kartu putih.
        ring.setStrokeWidth(2 * u);
        ring.setColor(0x73000000);
        c.drawRoundRect(g, g, w - g, h - g, radius - g, radius - g, ring);
        ring.setStrokeWidth(e);
        ring.setColor(0xF2FFFFFF);
        c.drawRoundRect(e / 2, e / 2, w - e / 2, h - e / 2, radius - e / 2, radius - e / 2, ring);
        if (kind == ICON) tag(c, w, h);
    }

    private void tag(Canvas c, int w, int h) {
        if (name == null || name.isEmpty()) return;
        TEXT.setTextSize(11.5f * u);
        if (shown == null) shown = android.text.TextUtils.ellipsize(name, TEXT, 150 * u, android.text.TextUtils.TruncateAt.END).toString();
        float half = TEXT.measureText(shown) / 2 + 9 * u;
        // Ikon paling kiri: nama panjang digeser supaya tidak terpotong tepi baris.
        float x = getLeft() < 40 * u ? Math.max(w / 2f, half - 4 * u) : w / 2f;
        ring.setStyle(Paint.Style.FILL);
        ring.setColor(0xF2FFFFFF);
        c.drawRoundRect(x - half, h + 6 * u, x + half, h + 23 * u, 8.5f * u, 8.5f * u, ring);
        ring.setStyle(Paint.Style.STROKE);
        c.drawText(shown, x, h + 18.6f * u, TEXT);
    }

    private static final android.text.TextPaint TEXT = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    static {
        TEXT.setColor(0xFF14161C);
        TEXT.setTextAlign(Paint.Align.CENTER);
        TEXT.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
    }

    @Override protected void onFocusChanged(boolean f, int d, android.graphics.Rect p) {
        super.onFocusChanged(f, d, p);
        Spring.to(this, Spring.SCALE, f ? (kind == ICON ? 1.15f : 1.1f) : 1f, .42f, .68f);
        Spring.to(this, Spring.Z, f ? 14 * u : 0, .42f, 1f);
        if (!f) {
            Spring.to(this, Spring.TILT_Y, 0, .4f, .9f);
            Spring.to(this, Spring.TILT_X, 0, .4f, .9f);
        }
        invalidate();
    }

    /** Kartu datang miring dari arah tombol, lalu mengayun tegak. */
    void arrive(int dx, int dy) {
        if (dx != 0) Spring.from(this, Spring.TILT_Y, dx * 16, 0, .55f, .6f);
        if (dy != 0) Spring.from(this, Spring.TILT_X, -dy * 12, 0, .55f, .6f);
    }
}
