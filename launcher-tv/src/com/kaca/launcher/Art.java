package com.kaca.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Semua olah gambar dikerjakan sekali di latar belakang, supaya menggambar layar tetap ringan. */
final class Art {
    static final int W = 400, H = 225, ICON = 144;
    private static final int AW = 160, AH = 90;

    static Bitmap icon(Drawable d) {
        Bitmap b = Bitmap.createBitmap(ICON, ICON, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, ICON, ICON);
        d.draw(new Canvas(b));
        return b;
    }

    /** Banner asli aplikasi, atau kartu buatan dari ikon bila aplikasi tidak punya banner. */
    static Bitmap wide(Drawable banner, Bitmap icon, int color) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, W, H, mix(color, Color.WHITE, .12f), mix(color, Color.BLACK, .45f), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        if (banner != null) {
            banner.setBounds(0, 0, W, H);
            banner.draw(c);
        } else {
            int s = 124;
            android.graphics.Rect r = new android.graphics.Rect((W - s) / 2, (H - s) / 2, (W + s) / 2, (H + s) / 2);
            c.drawBitmap(icon, null, r, p);
        }
        return b;
    }

    /** Warna paling mewakili: piksel berwarna diberi bobot lebih besar daripada abu-abu. */
    static int dominant(Bitmap src) {
        Bitmap s = Bitmap.createScaledBitmap(src, 24, 24, true);
        int[] px = new int[24 * 24];
        s.getPixels(px, 0, 24, 0, 0, 24, 24);
        double r = 0, g = 0, b = 0, n = 0;
        float[] hsv = new float[3];
        for (int x : px) {
            if (Color.alpha(x) < 128) continue;
            Color.colorToHSV(x, hsv);
            double w = .02 + hsv[1] * hsv[1] * hsv[2];
            r += Color.red(x) * w; g += Color.green(x) * w; b += Color.blue(x) * w; n += w;
        }
        if (n == 0) return 0xFF33405A;
        Color.colorToHSV(Color.rgb((int) (r / n), (int) (g / n), (int) (b / n)), hsv);
        hsv[1] = Math.min(hsv[1], .78f);
        hsv[2] = Math.max(.34f, Math.min(hsv[2], .72f));
        return Color.HSVToColor(hsv);
    }

    /** Latar buram seukuran perangko; GPU yang membesarkannya ke layar penuh. */
    static Bitmap ambient(Bitmap art, int color) {
        Bitmap b = Bitmap.createBitmap(AW, AH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        c.drawColor(color);
        p.setAlpha(170);
        Bitmap tiny = Bitmap.createScaledBitmap(art, 32, 18, true);
        c.drawBitmap(tiny, null, new android.graphics.Rect(-20, -12, AW + 20, AH + 12), p);
        int[] a = new int[AW * AH], t = new int[AW * AH];
        b.getPixels(a, 0, AW, 0, 0, AW, AH);
        for (int i = 0; i < 3; i++) {
            blur(a, t, AW, AH, 13);
            blur(t, a, AH, AW, 13);
        }
        double lum = 0;
        for (int x : a) lum += .3 * Color.red(x) + .59 * Color.green(x) + .11 * Color.blue(x);
        lum /= a.length * 255.0;
        float k = (float) Math.min(.8, .19 / Math.max(.05, lum));
        for (int i = 0; i < a.length; i++) {
            int x = a[i];
            float y = (i / AW) / (float) (AH - 1), q = k * (y < .35f ? .85f + .15f * y / .35f : 1 - .5f * (y - .35f) / .65f);
            a[i] = Color.rgb((int) (Color.red(x) * q), (int) (Color.green(x) * q), (int) (Color.blue(x) * q));
        }
        b.setPixels(a, 0, AW, 0, 0, AW, AH);
        return b;
    }

    /** Versi buram pemandangan, dipakai sebagai isi kaca. */
    static Bitmap soft(Bitmap src) {
        Bitmap b = Bitmap.createScaledBitmap(src, AW, AH, true).copy(Bitmap.Config.ARGB_8888, true);
        int[] a = new int[AW * AH], t = new int[AW * AH];
        b.getPixels(a, 0, AW, 0, 0, AW, AH);
        for (int i = 0; i < 2; i++) { blur(a, t, AW, AH, 6); blur(t, a, AH, AW, 6); }
        b.setPixels(a, 0, AW, 0, 0, AW, AH);
        return b;
    }

    /** Sampul film selayar penuh, digelapkan di tempat tulisan dan rak berada. */
    static Bitmap cinema(Bitmap art) {
        int w = 960, h = 540;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        android.graphics.Rect all = new android.graphics.Rect(0, 0, w, h);
        if (art.getWidth() > art.getHeight() * 1.2f) {
            float k = Math.max(w / (float) art.getWidth(), h / (float) art.getHeight());
            // Tepi atas dibuang: aplikasi sering menaruh label seperti "FILM BARU" di sana.
            k *= 1.21f;
            int cw = Math.round(w / k), ch = Math.round(h / k), x = (art.getWidth() - cw) / 2, y = Math.round((art.getHeight() - ch) * (art.getHeight() * 1.5f > art.getWidth() ? .5f : 1));
            c.drawBitmap(art, new android.graphics.Rect(x, y, x + cw, y + ch), all, p);
        } else {
            // Poster tegak: warna poster memenuhi layar, gambarnya melebur di sisi kanan.
            c.drawBitmap(ambient(art, dominant(art)), null, all, p);
            c.drawBitmap(fade(art, 580, h, 0), w - 580, 0, p);
        }
        p.setShader(new LinearGradient(0, 0, w * .74f, 0, new int[]{0xDB05070E, 0x9905070E, 0x0005070E}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(all, p);
        p.setShader(new LinearGradient(0, h * .4f, 0, h, new int[]{0x0005070E, 0xB305070E, 0xF205070E}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(all, p);
        p.setShader(new LinearGradient(0, 0, 0, h * .2f, 0x8C05070E, 0x0005070E, Shader.TileMode.CLAMP));
        c.drawRect(all, p);
        return b;
    }

    /** Potongan sampul film yang memudar ke kiri, untuk panel besar. */
    static Bitmap fade(Bitmap poster, int w, int h, float radius) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        android.graphics.Path clip = new android.graphics.Path();
        clip.addRoundRect(-radius * 2, 0, w, h, radius, radius, android.graphics.Path.Direction.CW);
        c.clipPath(clip);
        int ph = Math.min(poster.getHeight(), poster.getWidth() * h / w);
        int y = Math.min(poster.getHeight() - ph, (int) (poster.getHeight() * (poster.getHeight() > poster.getWidth() ? .14f : .2f)));
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        c.drawBitmap(poster, new android.graphics.Rect(0, y, poster.getWidth(), y + ph), new android.graphics.Rect(0, 0, w, h), p);
        p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
        p.setShader(new LinearGradient(0, 0, w * .62f, 0, new int[]{0, 0x59000000, 0xFF000000}, new float[]{0, .4f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        return b;
    }

    /** Buram kotak satu arah, hasilnya diputar sehingga dua kali panggil = dua arah. */
    private static void blur(int[] in, int[] out, int w, int h, int r) {
        int d = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int sr = 0, sg = 0, sb = 0, o = y * w;
            for (int i = -r; i <= r; i++) {
                int x = in[o + Math.max(0, Math.min(w - 1, i))];
                sr += x >> 16 & 255; sg += x >> 8 & 255; sb += x & 255;
            }
            for (int x = 0; x < w; x++) {
                out[x * h + y] = 0xFF000000 | sr / d << 16 | sg / d << 8 | sb / d;
                int q = in[o + Math.max(0, x - r)], n = in[o + Math.min(w - 1, x + r + 1)];
                sr += (n >> 16 & 255) - (q >> 16 & 255);
                sg += (n >> 8 & 255) - (q >> 8 & 255);
                sb += (n & 255) - (q & 255);
            }
        }
    }

    static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }
}
