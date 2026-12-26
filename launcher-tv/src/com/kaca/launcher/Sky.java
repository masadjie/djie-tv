package com.kaca.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import java.util.Random;

/** Pemandangan perbukitan sesuai waktu shalat dan cuaca. Dilukis sekali tiap suasana berganti. */
final class Sky {
    static final int FAJAR = 0, SIANG = 1, SORE = 2, SENJA = 3, MALAM = 4, PAGI = 5;
    static final int W = 640, H = 360;
    private static final int[][] TONE = {
            {0xFF0E1838, 0xFF4B3D7A, 0xFFDD8763}, {0xFF174F8E, 0xFF3D83B8, 0xFF93C3D8}, {0xFF23466F, 0xFF87787E, 0xFFDDA15F},
            {0xFF22174A, 0xFF9C3C66, 0xFFEE914B}, {0xFF0B1236, 0xFF1D2D6B, 0xFF4A5BA6},
            {0xFF3F7DB8, 0xFF86B6D6, 0xFFF6D9A8}};

    static int period(long[] t, long now) {
        long m = 60_000L;
        if (now < t[0] - 20 * m || now >= t[5]) return MALAM;
        if (now < t[1] + 25 * m) return FAJAR;
        if (now < t[1] + 180 * m) return PAGI;
        if (now < t[3]) return SIANG;
        return now < t[4] - 25 * m ? SORE : SENJA;
    }

    static int tone(int p, int i, int gloom) {
        int c = TONE[p][i];
        if (gloom == 0) return c;
        int g = (int) (.3f * Color.red(c) + .59f * Color.green(c) + .11f * Color.blue(c));
        int grey = Color.rgb((int) (g * .86f), (int) (g * .95f), Math.min(255, (int) (g * 1.1f)));
        return Art.mix(Art.mix(c, grey, gloom == 1 ? .28f : .42f), 0xFF000000, gloom == 1 ? .05f : .12f);
    }

    static Bitmap scene(int p, int gloom) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        int top = tone(p, 0, gloom), mid = tone(p, 1, gloom), low = tone(p, 2, gloom);
        q.setShader(new LinearGradient(0, 0, 0, H * .78f, new int[]{top, mid, low}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, q);
        // Cahaya matahari atau bulan di ufuk.
        float gx = p == FAJAR || p == PAGI ? W * .28f : p == SIANG ? W * .7f : W * .78f, gy = p == SIANG ? H * .08f : p == MALAM ? H * .1f : p == PAGI ? H * .4f : H * .62f;
        int light = p == MALAM ? 0x4DB9CBFF : 0x99FFE2B0;
        if (gloom > 0) light = light & 0x00FFFFFF | (Color.alpha(light) / (gloom + 1)) << 24;
        q.setShader(new RadialGradient(gx, gy, W * .42f, light, light & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, q);
        // Lima lapis bukit: yang jauh menyatu dengan langit, yang dekat gelap.
        int dark = Art.mix(top, 0xFF000000, .62f);
        Random r = new Random(11);
        for (int k = 0; k < 5; k++) {
            float base = H * (.5f + .1f * k), a1 = H * (.05f + .008f * k), f1 = 1.2f + r.nextFloat() * 1.3f, f2 = 3 + r.nextFloat() * 3, s = r.nextFloat() * 6;
            Path h = new Path();
            h.moveTo(0, H);
            for (int x = 0; x <= W; x += 6) {
                double t = x / (double) W * Math.PI * 2;
                h.lineTo(x, base - (float) (Math.sin(t * f1 / 2 + s) * a1 + Math.sin(t * f2 / 2 + s * 2) * a1 * .4));
            }
            h.lineTo(W, H);
            h.close();
            int near = Art.mix(low, dark, .32f + .17f * k);
            q.setShader(new LinearGradient(0, base - a1, 0, base + H * .2f, near, Art.mix(near, low, .22f * (4 - k) / 4f), Shader.TileMode.CLAMP));
            c.drawPath(h, q);
        }
        // Tepi digelapkan supaya tulisan dan kartu tetap jelas.
        q.setShader(new LinearGradient(0, 0, 0, H, new int[]{0x4D000000, 0x1F000000, 0x85000000}, new float[]{0, .4f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, q);
        return b;
    }

    /** Pita awan lembut yang ujung kiri dan kanannya menyambung. */
    static Bitmap clouds(int p, int gloom) {
        int w = 512, h = 130;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        int ink = Art.mix(tone(p, 2, gloom), 0xFFFFFFFF, p == MALAM ? .12f : .45f) & 0x00FFFFFF;
        Random r = new Random(5);
        int groups = gloom == 0 ? 3 : gloom == 1 ? 7 : 9;
        for (int g = 0; g < groups; g++) {
            float cx = (g + r.nextFloat() * .6f) * w / groups, cy = 34 + r.nextFloat() * 50;
            for (int i = 0; i < 16; i++) {
                float x = cx + (r.nextFloat() - .5f) * 130, y = cy + (r.nextFloat() - .5f) * 22, s = 14 + r.nextFloat() * 26;
                int a = (gloom == 0 ? 16 : 22) << 24;
                for (int o = -w; o <= w; o += w) {
                    q.setShader(new RadialGradient(x + o, y, s, ink | a, ink, Shader.TileMode.CLAMP));
                    c.drawCircle(x + o, y, s, q);
                }
            }
        }
        return b;
    }
}
