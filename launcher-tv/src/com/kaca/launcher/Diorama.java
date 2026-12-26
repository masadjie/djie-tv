package com.kaca.launcher;

import android.graphics.Color;
import android.opengl.GLES20;
import android.opengl.Matrix;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Random;

/** Pemandangan tiga dimensi yang digambar GPU: masjid, rumah modern, danau, mercusuar, dan kemah. Bentuknya dibuat dari rumus, tanpa berkas model. */
final class Diorama {
    static final int MASJID = 0, RUMAH = 1, DANAU = 2, PANTAI = 3, KEMAH = 4, SCENES = 5;
    private static final int SOLID = 10, FLAT = 7, SPARK = 8, RINGS = 3, ARC = 40;
    private static final float[] WALL = {.86f, .76f, .64f}, TRIM = {.93f, .72f, .38f}, DOME = {.15f, .43f, .48f}, STONE = {.55f, .47f, .44f}, TREE = {.10f, .20f, .16f}, IRON = {.30f, .18f, .10f};
    /** Lentera di depan kamera: x, y gantungan, jarak, awal ayunan. */
    private static final float[][] LAMPS = {{-3.5f, .95f, 6, 0}, {-3.5f, 1.95f, 7.6f, 1.7f}, {-3.1f, 3, 9, 3.1f}, {3.1f, 3, 9, .8f}, {3.5f, 1.9f, 7.6f, 2.4f}, {3.5f, .85f, 6, 4}};

    private final boolean full;
    private float[] buf = new float[SOLID * 40000];
    private int n;
    private int solid, flat, spark, sky, vbo;
    private int mosqueEnd, treeEnd, lampEnd;
    /** Awal dan akhir tiap pemandangan di memori GPU, lalu perahu. */
    private final int[][] range = new int[SCENES + 1][2];
    private static final int BOAT = SCENES;
    private int scene = -1, next, kind;
    private float veil, last, base;
    private final FloatBuffer moving = ByteBuffer.allocateDirect(4 * 44000).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final float[] tmp = new float[44000];
    private int m;
    private final float[] view = new float[16], proj = new float[16], vp = new float[16], model = new float[16], one = new float[16], v4 = new float[4], r4 = new float[4];
    private final float[] star = new float[110 * 4], fly = new float[34 * 4], hills = new float[2 * 97];
    private int w, h;
    private float scale, fov;
    private final float[] eye = new float[3], top = new float[3], mid = new float[3], low = new float[3];
    private int period = Sky.MALAM, gloom;

    /** Lensa mode cozy: pemandangan lebar di kanan, ruang kosong untuk jam di kiri. */
    private final boolean wide;

    Diorama(boolean full) { this(full, false); }

    Diorama(boolean full, boolean wide) {
        this.full = full; this.wide = wide;
        Random r = new Random(17);
        for (int i = 0; i < star.length; i++) star[i] = r.nextFloat();
        for (int i = 0; i < fly.length; i++) fly[i] = r.nextFloat();
        for (int k = 0; k < 2; k++) for (int i = 0; i <= 96; i++) {
            double a = i * Math.PI * 2 / 96;
            hills[k * 97 + i] = (float) (2.6 - k * 1.1 + 1.1 * Math.sin(a * 5 + k * 2) + .6 * Math.sin(a * 11 + k) + .3 * Math.sin(a * 23));
        }
        Matrix.setIdentityM(one, 0);
    }

    // ---------------------------------------------------------------- bentuk

    private void v(float x, float y, float z, float nx, float ny, float nz, float[] c, float k, float e) {
        if (n + SOLID > buf.length) buf = java.util.Arrays.copyOf(buf, buf.length * 2);
        buf[n++] = x; buf[n++] = y; buf[n++] = z; buf[n++] = nx; buf[n++] = ny; buf[n++] = nz;
        buf[n++] = c[0] * k; buf[n++] = c[1] * k; buf[n++] = c[2] * k; buf[n++] = e;
    }

    private void quad(float[] a, float[] b, float[] c, float[] d, float nx, float ny, float nz, float[] col) {
        for (float[] p : new float[][]{a, b, c, a, c, d}) v(p[0], p[1], p[2], nx, ny, nz, col, 1, 0);
    }

    private void box(float x0, float y0, float z0, float x1, float y1, float z1, float[] c) {
        float[] a = {x0, y0, z0}, b = {x1, y0, z0}, d = {x1, y1, z0}, e = {x0, y1, z0}, f = {x0, y0, z1}, g = {x1, y0, z1}, i = {x1, y1, z1}, j = {x0, y1, z1};
        quad(f, g, i, j, 0, 0, 1, c); quad(a, b, d, e, 0, 0, -1, c);
        quad(b, g, i, d, 1, 0, 0, c); quad(a, f, j, e, -1, 0, 0, c); quad(e, d, i, j, 0, 1, 0, c);
    }

    /** Benda putar: p berisi pasangan jari-jari dan tinggi dari bawah ke atas. rib membuat alur tipis. */
    private void lathe(float cx, float y, float cz, int seg, float[] c, float e, float rib, float... p) {
        for (int k = 0; k + 3 < p.length; k += 2) {
            float dr = p[k + 2] - p[k], dy = p[k + 3] - p[k + 1], l = (float) Math.max(1e-4, Math.hypot(dr, dy)), ny = -dr / l, nr = dy / l;
            for (int i = 0; i < seg; i++) {
                double a = i * 2 * Math.PI / seg, b = (i + 1) * 2 * Math.PI / seg;
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b), t = i % 2 == 0 ? 1 : 1 - rib;
                float x0 = cx + p[k] * ca, z0 = cz + p[k] * sa, x1 = cx + p[k] * cb, z1 = cz + p[k] * sb;
                float x2 = cx + p[k + 2] * cb, z2 = cz + p[k + 2] * sb, x3 = cx + p[k + 2] * ca, z3 = cz + p[k + 2] * sa, y0 = y + p[k + 1], y1 = y + p[k + 3];
                v(x0, y0, z0, ca * nr, ny, sa * nr, c, t, e); v(x1, y0, z1, cb * nr, ny, sb * nr, c, t, e); v(x2, y1, z2, cb * nr, ny, sb * nr, c, t, e);
                v(x0, y0, z0, ca * nr, ny, sa * nr, c, t, e); v(x2, y1, z2, cb * nr, ny, sb * nr, c, t, e); v(x3, y1, z3, ca * nr, ny, sa * nr, c, t, e);
            }
        }
    }

    /** Lengkung khas masjid di sebuah dinding. side: 0 depan, 1 belakang, 2 kanan, 3 kiri. */
    private void arch(int side, float at, float y, float wall, float a, float h) {
        for (int pass = 0; pass < 2; pass++) {
            float g = pass == 0 ? .07f : 0, off = pass == 0 ? .02f : .035f;
            float[] px = new float[19], py = new float[19];
            px[0] = -a - g; py[0] = 0;
            for (int i = 0; i <= 8; i++) {
                float t = i / 8f, x = (float) Math.cos(t * Math.PI / 2), up = (float) (.62 + .38 * (.72 * Math.sin(t * Math.PI / 2) + .28 * t * t));
                px[1 + i] = -(a + g) * x; py[1 + i] = (h + g * 1.4f) * up;
                px[17 - i] = (a + g) * x; py[17 - i] = (h + g * 1.4f) * up;
            }
            px[18] = a + g; py[18] = 0;
            for (int i = 0; i < 19; i++) {
                int j = (i + 1) % 19;
                spot(side, at, y, wall + off, 0, h * .35f, pass); spot(side, at, y, wall + off, px[i], py[i], pass); spot(side, at, y, wall + off, px[j], py[j], pass);
            }
        }
    }

    private void spot(int side, float at, float y, float wall, float lx, float ly, int pass) {
        float s = side % 2 == 0 ? 1 : -1, x = side < 2 ? at + lx : s * wall, z = side < 2 ? s * wall : at + lx;
        float[] c = pass == 0 ? TRIM : new float[]{1, .86f - .22f * Math.min(1, ly), .56f - .28f * Math.min(1, ly)};
        v(x, y + ly, z, side < 2 ? 0 : s, 0, side < 2 ? s : 0, c, 1, pass == 0 ? .12f : 1);
    }

    private void crescent(float x, float y, float z, float r) {
        lathe(x, y, z, 8, TRIM, .25f, 0, .03f * r / .16f, 0, .02f * r / .16f, r * 1.6f);
        float cy = y + r * 2.5f;
        for (int i = 0; i < 20; i++) {
            float[] q = new float[8];
            for (int k = 0; k < 2; k++) {
                float s = (i + k) / 20f;
                double a = Math.toRadians(128 + 284 * s);
                float in = r * (1 - .46f * (float) Math.sin(Math.PI * s)), ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                q[k * 4] = x + r * ca; q[k * 4 + 1] = cy + r * sa; q[k * 4 + 2] = x + in * ca; q[k * 4 + 3] = cy + in * sa;
            }
            int[] o = {0, 4, 6, 0, 6, 2};
            for (int j : o) v(q[j], q[j + 1], z, 0, 0, 1, TRIM, 1, .55f);
        }
    }

    private void dome(float x, float y, float z, float r, int seg) {
        lathe(x, y, z, seg, WALL, 0, 0, r * .96f, 0, r * .96f, r * .34f, r * 1.04f, r * .36f, r * 1.04f, r * .42f);
        lathe(x, y + r * .42f, z, seg, DOME, 0, .16f, r * .98f, 0, r * 1.09f, r * .22f, r * 1.12f, r * .42f, r * 1.05f, r * .66f, r * .88f, r * .9f, r * .62f, r * 1.12f, r * .34f, r * 1.3f, r * .13f, r * 1.46f, .02f, r * 1.62f);
        crescent(x, y + r * 2.02f, z, .1f + r * .07f);
    }

    private void minaret(float x, float z, float k) {
        lathe(x, 0, z, 8, STONE, 0, 0, .52f, 0, .52f, .5f, .42f, .6f);
        lathe(x, 0, z, 16, WALL, 0, .05f, .36f, .6f, .31f, 3.7f * k, .5f, 3.95f * k, .52f, 4.02f * k, .52f, 4.22f * k, .46f, 4.22f * k, .46f, 4.08f * k, .25f, 4.08f * k, .24f, 4.45f * k);
        lathe(x, 0, z, 12, new float[]{1, .74f, .4f}, 1, .5f, .22f, 4.45f * k, .22f, 4.95f * k);
        lathe(x, 0, z, 16, WALL, 0, 0, .25f, 4.95f * k, .36f, 5.05f * k, .36f, 5.13f * k);
        lathe(x, 0, z, 16, DOME, 0, .16f, .33f, 5.13f * k, .36f, 5.3f * k, .27f, 5.6f * k, .1f, 5.95f * k, .02f, 6.2f * k);
        crescent(x, 6.18f * k, z, .13f);
    }

    private void build() {
        box(-4.0f, 0, -3.2f, 4.0f, .16f, 3.75f, STONE);
        box(-3.7f, .16f, -2.95f, 3.7f, .32f, 3.4f, STONE);
        box(-3.2f, .32f, -2.6f, 3.2f, 2.35f, 2.6f, WALL);
        box(-3.3f, 2.35f, -2.7f, 3.3f, 2.52f, 2.7f, TRIM);
        for (int i = 0; i < 13; i++) for (int s = -1; s <= 1; s += 2) box(-3.22f + i * .52f, 2.52f, s * 2.6f - .08f, -3.02f + i * .52f, 2.7f, s * 2.6f + .08f, WALL);
        box(-1.1f, .32f, 2.6f, 1.1f, 2.95f, 3.05f, WALL);
        box(-1.18f, 2.95f, 2.55f, 1.18f, 3.08f, 3.12f, TRIM);
        arch(0, 0, .32f, 3.05f, .62f, 2.1f);
        for (float x : new float[]{-2.7f, -1.75f, 1.75f, 2.7f}) arch(0, x, .62f, 2.6f, .27f, 1.35f);
        for (float x : new float[]{-2.4f, -1.2f, 0, 1.2f, 2.4f}) arch(1, x, .62f, 2.6f, .27f, 1.35f);
        for (float z : new float[]{-1.8f, -.6f, .6f, 1.8f}) { arch(2, z, .62f, 3.2f, .27f, 1.35f); arch(3, z, .62f, 3.2f, .27f, 1.35f); }
        // Tambur kubah utama dengan deretan jendela menyala.
        lathe(0, 2.52f, 0, 32, WALL, 0, 0, 1.72f, 0, 1.72f, .14f);
        lathe(0, 2.66f, 0, 32, new float[]{1, .76f, .42f}, .9f, .68f, 1.6f, 0, 1.6f, .3f);
        dome(0, 2.9f, 0, 1.62f, 32);
        for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) dome(a * 2.4f, 2.5f, b * 1.85f, .62f, 18);
        minaret(-4.5f, 3.3f, 1.08f); minaret(4.5f, 3.3f, 1.08f);
        minaret(-4.5f, -3.3f, .95f); minaret(4.5f, -3.3f, .95f);
        mosqueEnd = n / SOLID;
        Random r = new Random(4);
        for (int i = 0; i < 26; i++) {
            double a = i * Math.PI * 2 / 26 + r.nextFloat() * .16;
            float q = 8.2f + r.nextFloat() * 7, x = q * (float) Math.cos(a), z = q * (float) Math.sin(a), k = .8f + r.nextFloat() * .9f;
            // Halaman depan dibiarkan lapang supaya masjid tidak tertutup.
            if (z > 4) continue;
            lathe(x, 0, z, 9, TREE, 0, .2f, .1f, 0, .1f, .3f * k, .42f * k, .5f * k, .48f * k, .9f * k, .34f * k, 1.9f * k, .02f, 3.1f * k);
        }
        treeEnd = n / SOLID;
        // Lentera: titik nol di gantungan, badan di bawahnya.
        box(-.008f, 0, -.008f, .008f, 4, .008f, IRON);
        lathe(0, -.18f, 0, 6, IRON, 0, 0, .2f, 0, .13f, .07f, .03f, .15f, .02f, .2f);
        lathe(0, -.62f, 0, 6, new float[]{1, .74f, .36f}, 1, .14f, .14f, 0, .21f, .2f, .16f, .44f);
        lathe(0, -.72f, 0, 6, IRON, 0, 0, .02f, -.1f, .05f, 0, .15f, .05f, .15f, .1f);
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            for (float[] s : new float[][]{{.145f, -.62f, .215f, -.42f}, {.215f, -.42f, .165f, -.18f}}) {
                float tx = -sa * .011f, tz = ca * .011f;
                quad(new float[]{s[0] * ca - tx, s[1], s[0] * sa - tz}, new float[]{s[0] * ca + tx, s[1], s[0] * sa + tz}, new float[]{s[2] * ca + tx, s[3], s[2] * sa + tz}, new float[]{s[2] * ca - tx, s[3], s[2] * sa - tz}, ca, 0, sa, IRON);
            }
        }
        lampEnd = n / SOLID;
        range[MASJID][1] = mosqueEnd;
        for (int i = 1; i < range.length; i++) {
            range[i][0] = n / SOLID;
            if (i == RUMAH) house(); else if (i == DANAU) lake(); else if (i == PANTAI) shore(); else if (i == KEMAH) camp(); else boat();
            range[i][1] = n / SOLID;
        }
    }

    private static final float[] WOOD = {.52f, .32f, .19f}, DARKWOOD = {.27f, .16f, .10f}, THATCH = {.43f, .27f, .18f}, LEAF = {.20f, .42f, .20f}, RED = {.80f, .17f, .15f}, WHITE = {.95f, .93f, .90f}, ROCK = {.36f, .35f, .39f}, FIRE = {1, .78f, .44f};

    /** Bidang empat sudut; arah hadapnya dihitung sendiri. */
    private void face(float[] c, float e, float... p) {
        float ax = p[3] - p[0], ay = p[4] - p[1], az = p[5] - p[2], bx = p[p.length - 3] - p[0], by = p[p.length - 2] - p[1], bz = p[p.length - 1] - p[2];
        float x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx, l = (float) Math.max(1e-6, Math.sqrt(x * x + y * y + z * z));
        for (int i = 1; i + 1 < p.length / 3; i++) for (int j : new int[]{0, i, i + 1}) v(p[j * 3], p[j * 3 + 1], p[j * 3 + 2], x / l, y / l, z / l, c, 1, e);
    }

    private void window(float x, float y, float z, float a, float h) {
        box(x - a - .07f, y - .07f, z, x + a + .07f, y + h + .07f, z + .03f, TRIM);
        face(FIRE, 1, x - a, y, z + .04f, x + a, y, z + .04f, x + a, y + h, z + .04f, x - a, y + h, z + .04f);
        box(x - .02f, y, z + .045f, x + .02f, y + h, z + .06f, DARKWOOD);
    }

    private void palm(float x, float z, float k, float lean) {
        float px = x, py = 0;
        for (int i = 0; i < 7; i++) {
            float w = .15f - .012f * i;
            lathe(px, py, z, 7, WOOD, 0, .15f, w, 0, w * .82f, .62f * k);
            py += .6f * k;
            px += lean * .05f * i;
        }
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI * 2 / 10 + x;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), r0 = 0, y0 = py;
            for (int j = 0; j < 4; j++) {
                float r1 = r0 + .5f * k, y1 = py + k * (.34f * (j + 1) - .17f * (j + 1) * (j + 1)), w0 = .2f * (1 - j / 4.4f) * (j == 0 ? .4f : 1), w1 = .2f * (1 - (j + 1) / 4.4f);
                face(LEAF, 0, px + ca * r0 - sa * w0, y0, z + sa * r0 + ca * w0, px + ca * r1 - sa * w1, y1, z + sa * r1 + ca * w1, px + ca * r1 + sa * w1, y1, z + sa * r1 - ca * w1, px + ca * r0 + sa * w0, y0, z + sa * r0 - ca * w0);
                r0 = r1; y0 = y1;
            }
        }
        lathe(px + .1f, py - .18f, z + .1f, 6, WOOD, 0, 0, .02f, 0, .11f, .1f, .02f, .2f);
        lathe(px - .12f, py - .2f, z + .05f, 6, WOOD, 0, 0, .02f, 0, .11f, .1f, .02f, .2f);
    }

    private void pine(float x, float z, float k) {
        lathe(x, 0, z, 6, DARKWOOD, 0, 0, .13f * k, 0, .1f * k, .8f * k);
        for (int i = 0; i < 4; i++) lathe(x, (.55f + .72f * i) * k, z, 8, TREE, 0, .22f, (1.02f - .2f * i) * k, 0, .03f, 1.25f * k);
    }

    private static final float[] COAL = {.12f, .13f, .16f}, OAK = {.68f, .46f, .28f}, PLASTER = {.90f, .87f, .82f}, STONEWARE = {.52f, .50f, .50f}, GLOW = {1, .80f, .50f}, GREEN = {.24f, .42f, .25f}, MAPLE = {.86f, .46f, .22f}, CREAM = {.88f, .80f, .69f}, POOL = {.16f, .56f, .62f};
    /** Lampu gantung taman: dari tiang kiri dan kanan naik ke puncak atap. */
    private static final float[][] BULB = new float[18][3];
    static {
        for (int i = 0; i < 18; i++) {
            float s = i < 9 ? -1 : 1, q = (i % 9 + .6f) / 9.4f;
            BULB[i][0] = (s < 0 ? -4.3f : 4.7f) * (1 - q) - 1.0f * q;
            BULB[i][1] = 2.75f * (1 - q) + 4.55f * q - .75f * (float) Math.sin(q * Math.PI);
            BULB[i][2] = 3.2f * (1 - q) + 2.1f * q;
        }
    }

    /** Ruangan terang yang terbuka ke arah penonton. */
    private void room(float x0, float y0, float z0, float x1, float y1, float z1) {
        float[] side = {.93f, .66f, .38f}, roof = {.80f, .56f, .33f};
        face(GLOW, .72f, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
        face(side, .5f, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        face(side, .5f, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
        face(OAK, .4f, x0, y0 + .01f, z0, x1, y0 + .01f, z0, x1, y0 + .01f, z1, x0, y0 + .01f, z1);
        face(roof, .5f, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
    }

    private void ball(float x, float y, float z, float r, float[] c) {
        lathe(x, y, z, 11, c, 0, .07f, .02f, -r * .92f, r * .55f, -r * .72f, r * .92f, -r * .3f, r, r * .12f, r * .82f, r * .56f, r * .45f, r * .86f, .02f, r);
    }

    private void tree(float x, float z, float k, float[] c) {
        lathe(x, 0, z, 7, WOOD, 0, .1f, .12f * k, 0, .07f * k, 1.7f * k);
        ball(x, 2.35f * k, z, .95f * k, c); ball(x - .62f * k, 1.95f * k, z + .25f, .62f * k, c); ball(x + .6f * k, 2.05f * k, z + .15f, .66f * k, c); ball(x + .12f * k, 3.0f * k, z - .1f, .6f * k, c);
    }

    private void pendant(float x, float top, float y, float z) {
        box(x - .008f, y + .1f, z - .008f, x + .008f, top, z + .008f, COAL);
        lathe(x, y, z, 10, COAL, 0, 0, .17f, 0, .12f, .1f, .03f, .15f);
        lathe(x, y - .07f, z, 8, FIRE, 1, 0, .02f, 0, .09f, .04f, .1f, .08f);
    }

    /** Rumah modern bergaya kabin: atap pelana hitam berdinding kaca, sayap kayu, teras, dan kolam kecil. */
    private void house() {
        float cx = -1, ridge = 4.82f, slope = 1.297f;
        // Alas dan dinding bangunan utama.
        box(-2.8f, 0, -2.4f, .8f, .3f, 1.7f, STONEWARE);
        box(-2.72f, .3f, -2.4f, -2.6f, 2.5f, 1.5f, COAL);
        box(.6f, .3f, -2.4f, .72f, 2.5f, 1.5f, COAL);
        face(COAL, 0, -2.72f, .3f, -2.4f, .72f, .3f, -2.4f, .72f, 2.5f, -2.4f, cx, 4.65f, -2.4f, -2.72f, 2.5f, -2.4f);
        // Ruang keluarga berlangit-langit tinggi.
        float[] side = {.93f, .66f, .38f};
        face(GLOW, .74f, -2.6f, .3f, -1.3f, .6f, .3f, -1.3f, .6f, 2.5f, -1.3f, cx, 4.56f, -1.3f, -2.6f, 2.5f, -1.3f);
        face(OAK, .4f, -2.6f, .31f, -1.3f, .6f, .31f, -1.3f, .6f, .31f, 1.46f, -2.6f, .31f, 1.46f);
        for (int s = -1; s <= 1; s += 2) {
            face(side, .5f, cx + s * 1.59f, .3f, -1.3f, cx + s * 1.59f, .3f, 1.46f, cx + s * 1.59f, 2.5f, 1.46f, cx + s * 1.59f, 2.5f, -1.3f);
            face(OAK, .5f, cx + s * 1.59f, 2.5f, -1.3f, cx + s * 1.59f, 2.5f, 1.46f, cx, 4.56f, 1.46f, cx, 4.56f, -1.3f);
        }
        // Loteng dengan pagar tipis, tempat tidur, dan lampu baca.
        box(-2.6f, 2.42f, -1.3f, .6f, 2.52f, -.25f, OAK);
        for (int i = 0; i <= 12; i++) box(-2.5f + i * .25f - .01f, 2.52f, -.29f, -2.5f + i * .25f + .01f, 2.86f, -.27f, COAL);
        box(-2.5f, 2.85f, -.3f, .5f, 2.89f, -.26f, COAL);
        box(-1.7f, 2.52f, -1.2f, -.3f, 2.8f, -.5f, CREAM);
        // Sofa, meja, rak buku, tanaman, dan lampu.
        float[] rust = {.60f, .28f, .17f}, teal = {.16f, .42f, .44f};
        box(-2.3f, .31f, -.75f, -.75f, .62f, 0, rust); box(-2.3f, .62f, -.75f, -.75f, 1.02f, -.52f, rust); box(-2.42f, .31f, -.75f, -2.26f, .82f, 0, rust); box(-.79f, .31f, -.75f, -.63f, .82f, 0, rust);
        box(-2.1f, .62f, -.5f, -1.75f, .92f, -.36f, CREAM); box(-1.3f, .62f, -.5f, -.95f, .92f, -.36f, teal);
        lathe(-1.5f, .31f, .62f, 12, OAK, .1f, 0, .06f, 0, .06f, .26f, .4f, .27f, .4f, .33f, 0, .33f);
        box(-.35f, .31f, -1.28f, .48f, 2.12f, -1.0f, DARKWOOD);
        float[][] book = {rust, teal, CREAM, TRIM, {.36f, .45f, .33f}};
        for (int a = 0; a < 4; a++) {
            face(GLOW, .6f, -.3f, .42f + a * .43f, -.99f, .43f, .42f + a * .43f, -.99f, .43f, .78f + a * .43f, -.99f, -.3f, .78f + a * .43f, -.99f);
            for (int i = 0; i < 6; i++) if ((a + i) % 4 != 3) box(-.28f + i * .115f, .42f + a * .43f, -1, -.19f + i * .115f, .66f + a * .43f + .03f * (i % 3), -.93f, book[(a * 2 + i) % 5]);
        }
        box(-2.05f, 1.42f, -1.28f, -1.05f, 2.08f, -1.25f, COAL);
        face(CREAM, .5f, -2.0f, 1.47f, -1.24f, -1.1f, 1.47f, -1.24f, -1.1f, 2.03f, -1.24f, -2.0f, 2.03f, -1.24f);
        lathe(-1.55f, 1.53f, -1.22f, 14, rust, .4f, 0, .24f, 0, .24f, .01f);
        box(-2.42f, .31f, .5f, -2.39f, 1.72f, .53f, COAL);
        lathe(-2.4f, 1.66f, .51f, 10, FIRE, 1, 0, .2f, 0, .12f, .28f);
        lathe(.2f, .31f, .35f, 9, PLASTER, 0, 0, .15f, 0, .19f, .34f);
        for (int i = 0; i < 9; i++) { double a = i * .7; float ca = (float) Math.cos(a), sa = (float) Math.sin(a); face(GREEN, .12f, .2f, .62f, .35f, .2f + .3f * ca - .07f * sa, 1.1f + .1f * (i % 3), .35f + .3f * sa + .07f * ca, .2f + .42f * ca, 1.36f + .12f * (i % 3), .35f + .42f * sa, .2f + .3f * ca + .07f * sa, 1.1f + .1f * (i % 3), .35f + .3f * sa - .07f * ca); }
        for (int i = 0; i < 3; i++) pendant(-1.45f + i * .45f, 4.0f, 2.05f - .22f * (i % 2), .75f);
        // Rangka kaca depan yang ramping.
        for (int i = 0; i < 5; i++) {
            float x = -2.62f + i * .81f, top = 2.5f + (1 - Math.abs(x - cx) / 1.7f) * 2.08f;
            box(x - .03f, .3f, 1.44f, x + .03f, top, 1.5f, COAL);
        }
        box(-2.65f, 2.44f, 1.44f, .65f, 2.5f, 1.5f, COAL); box(-2.65f, .3f, 1.44f, .65f, .36f, 1.5f, COAL);
        // Atap pelana hitam dengan sisi bawah kayu dan garis cahaya di tepinya.
        for (int s = -1; s <= 1; s += 2) {
            float ex = cx + s * 2.05f, ey = ridge - 2.05f * slope;
            face(COAL, 0, cx, ridge, -2.65f, ex, ey, -2.65f, ex, ey, 2.1f, cx, ridge, 2.1f);
            face(OAK, .16f, cx, ridge - .2f, -2.65f, ex, ey - .2f, -2.65f, ex, ey - .2f, 2.08f, cx, ridge - .2f, 2.08f);
            face(new float[]{.18f, .19f, .23f}, 0, cx, ridge, 2.1f, ex, ey, 2.1f, ex, ey - .2f, 2.1f, cx, ridge - .2f, 2.1f);
            face(COAL, 0, ex, ey, -2.65f, ex, ey, 2.1f, ex, ey - .2f, 2.1f, ex, ey - .2f, -2.65f);
            face(FIRE, .95f, cx, ridge - .21f, 2.07f, ex, ey - .21f, 2.07f, ex, ey - .26f, 2.07f, cx, ridge - .26f, 2.07f);
            for (int i = 0; i < 8; i++) { float z = -2.4f + i * .6f; face(new float[]{.22f, .23f, .28f}, 0, cx, ridge + .02f, z, ex, ey + .02f, z, ex, ey + .02f, z + .04f, cx, ridge + .02f, z + .04f); }
        }
        box(-2.25f, 3.0f, -1.6f, -1.85f, 5.0f, -1.2f, STONEWARE); box(-2.3f, 5.0f, -1.65f, -1.8f, 5.08f, -1.15f, COAL);
        // Sayap kayu beratap datar: dapur kecil yang menyala.
        box(.8f, 0, -2, 4.0f, .3f, 1.35f, STONEWARE);
        box(.8f, .3f, -2, 3.9f, 2.4f, -.7f, OAK);
        box(3.8f, .3f, -.7f, 3.9f, 2.4f, 1.1f, OAK);
        room(.8f, .3f, -.68f, 3.78f, 2.38f, 1.04f);
        box(.72f, .3f, 1.02f, 1.2f, 2.4f, 1.12f, OAK); box(3.2f, .3f, 1.02f, 3.9f, 2.4f, 1.12f, OAK);
        for (int i = 0; i < 4; i++) box(.78f + i * .11f, .3f, 1.12f, .82f + i * .11f, 2.4f, 1.16f, DARKWOOD);
        for (int i = 0; i < 6; i++) box(3.24f + i * .11f, .3f, 1.12f, 3.28f + i * .11f, 2.4f, 1.16f, DARKWOOD);
        for (float x : new float[]{1.2f, 2.2f, 3.2f}) box(x - .025f, .3f, 1.06f, x + .025f, 2.4f, 1.14f, COAL);
        box(1.45f, .3f, .05f, 2.95f, 1.02f, .45f, PLASTER); box(1.4f, 1.02f, 0, 3.0f, 1.08f, .5f, DARKWOOD);
        for (float x : new float[]{1.7f, 2.2f, 2.7f}) { pendant(x, 2.38f, 1.72f, .25f); lathe(x, .3f, .75f, 8, OAK, .1f, 0, .1f, 0, .03f, .1f, .03f, .42f, .13f, .44f, .13f, .5f, 0, .5f); }
        box(1.3f, 1.55f, -.66f, 3.4f, 1.6f, -.45f, DARKWOOD);
        for (int i = 0; i < 9; i++) box(1.4f + i * .22f, 1.6f, -.62f, 1.52f + i * .22f, 1.74f + .05f * (i % 3), -.5f, book[i % 5]);
        box(.66f, 2.4f, -2.2f, 4.3f, 2.58f, 1.75f, COAL);
        face(FIRE, .95f, .7f, 2.39f, 1.76f, 4.28f, 2.39f, 1.76f, 4.28f, 2.44f, 1.76f, .7f, 2.44f, 1.76f);
        face(OAK, .22f, .7f, 2.395f, 1.1f, 4.28f, 2.395f, 1.1f, 4.28f, 2.395f, 1.74f, .7f, 2.395f, 1.74f);
        for (int i = 0; i < 5; i++) ball(1.5f + i * .6f, 2.74f, .9f - .3f * (i % 2), .24f + .05f * (i % 3), i == 2 ? MAPLE : GREEN);
        // Teras kayu dengan kursi santai di sekeliling perapian.
        box(-3.3f, 0, 1.7f, 4.6f, .17f, 3.5f, OAK);
        for (int i = 0; i < 26; i++) box(-3.28f + i * .305f, .17f, 1.7f, -3.265f + i * .305f, .176f, 3.5f, DARKWOOD);
        lathe(2.45f, .17f, 2.6f, 14, COAL, 0, 0, .2f, 0, .16f, .1f, .42f, .3f, .42f, .36f, .3f, .32f);
        lathe(2.45f, .4f, 2.6f, 7, FIRE, 1, .25f, .26f, 0, .2f, .16f, .02f, .46f);
        for (int s = -1; s <= 1; s += 2) {
            float x = 2.45f + s * 1.15f;
            box(x - .32f, .36f, 2.25f, x + .32f, .5f, 2.95f, CREAM);
            box(s < 0 ? x - .4f : x + .26f, .36f, 2.25f, s < 0 ? x - .26f : x + .4f, .98f, 2.95f, CREAM);
            for (int a = -1; a <= 1; a += 2) for (int b = 0; b < 2; b++) box(x + a * .27f - .02f, .17f, 2.32f + b * .56f - .02f, x + a * .27f + .02f, .36f, 2.32f + b * .56f + .02f, DARKWOOD);
        }
        for (float x : new float[]{-3.0f, .95f}) { box(x - .22f, .17f, 1.78f, x + .22f, .56f, 2.2f, PLASTER); ball(x, .8f, 2, .34f, GREEN); }
        // Kolam dengan cahaya di dalam air.
        box(-.4f, 0, 3.8f, 4.4f, .07f, 5.7f, PLASTER);
        face(POOL, .62f, -.25f, .075f, 3.95f, 4.25f, .075f, 3.95f, 4.25f, .075f, 5.55f, -.25f, .075f, 5.55f);
        for (int i = 0; i < 4; i++) box(-2.4f, 0, 3.7f + i * .62f, -1.2f, .05f, 4.15f + i * .62f, STONEWARE);
        // Tiang lampu taman.
        for (float x : new float[]{-4.3f, 4.7f}) box(x - .03f, 0, 3.17f, x + .03f, 2.8f, 3.23f, COAL);
        for (int i = 0; i < 18; i++) {
            float[] b = BULB[i], q = i % 9 == 0 ? new float[]{i < 9 ? -4.3f : 4.7f, 2.75f, 3.2f} : BULB[i - 1];
            face(COAL, 0, q[0], q[1] + .1f, q[2], b[0], b[1] + .1f, b[2], b[0], b[1] + .115f, b[2], q[0], q[1] + .115f, q[2]);
            lathe(b[0], b[1], b[2], 6, FIRE, 1, 0, .01f, -.05f, .05f, 0, .02f, .1f);
        }
        tree(-5.1f, -.9f, 1.2f, MAPLE); tree(5.9f, -1.1f, 1.25f, GREEN); tree(-7.7f, -3, 1.45f, GREEN); tree(8.4f, -3.2f, 1.4f, MAPLE); tree(-3.8f, -4, 1.6f, GREEN); tree(3.3f, -4.4f, 1.55f, GREEN); tree(11.5f, -2.4f, 1.35f, GREEN); tree(-11.4f, -2, 1.5f, GREEN);
        Random r = new Random(9);
        float[] lav = {.52f, .44f, .70f};
        for (int i = 0; i < 26; i++) { float s = i % 2 == 0 ? -1 : 1, x = s * (4.9f + r.nextFloat() * 5), z = 2.2f + r.nextFloat() * 3.4f; ball(x, .16f, z, .2f + .16f * r.nextFloat(), i % 3 == 0 ? lav : GREEN); }
        for (float x : new float[]{-3.4f, -2.7f, -.9f, 5.2f}) lathe(x, 0, 4.6f, 7, FIRE, 1, 0, .05f, 0, .05f, .16f);
    }

    private void lake() {
        float[] far = {.30f, .40f, .50f}, snow = {.86f, .89f, .95f};
        for (float[] a : new float[][]{{-12, -17, 8, 6.4f}, {2, -21, 11, 9}, {15, -17, 9, 7}}) {
            lathe(a[0], 0, a[1], 9, far, 0, .2f, a[2], 0, a[2] * .62f, a[3] * .4f, a[2] * .24f, a[3] * .76f);
            lathe(a[0], 0, a[1], 9, snow, 0, .12f, a[2] * .24f, a[3] * .76f, .05f, a[3]);
        }
        for (int i = 0; i < 9; i++) box(5.2f + i * .5f, .42f, .4f, 5.64f + i * .5f, .5f, 1.7f, WOOD);
        for (int i = 0; i < 3; i++) for (int s = 0; s < 2; s++) box(5.3f + i * 1.9f, 0, .4f + s * 1.2f, 5.42f + i * 1.9f, .62f, .52f + s * 1.2f, DARKWOOD);
        box(5.3f, .5f, 1.62f, 5.38f, 2.1f, 1.7f, DARKWOOD);
        lathe(5.34f, 2.08f, 1.66f, 6, FIRE, 1, 0, .07f, 0, .13f, .12f, .06f, .32f);
        for (float[] a : new float[][]{{-8, -7, 1.1f}, {-9.6f, -6, .9f}, {-6.6f, -8.5f, 1.2f}, {8.4f, -7, 1.2f}, {10, -5.6f, 1}, {11.6f, -7, 1.25f}, {-11.6f, -7.4f, 1.3f}}) pine(a[0], a[1], a[2]);
    }

    /** Perahu layar kecil berbendera merah putih. */
    private void boat() {
        float[] hull = {.62f, .27f, .17f};
        for (int i = 0; i < 12; i++) {
            float[] q = new float[8];
            for (int k = 0; k < 2; k++) {
                float s = -1 + 2 * (i + k) / 12f, b = Math.abs(s);
                q[k * 4] = 2.3f * s; q[k * 4 + 1] = .64f * (1 - (float) Math.pow(b, 2.6)) + .01f; q[k * 4 + 2] = .46f + .36f * s * s; q[k * 4 + 3] = -.15f + .5f * b * b * b;
            }
            for (int s = -1; s <= 1; s += 2) {
                face(hull, 0, q[0], q[3], 0, q[4], q[7], 0, q[4], q[6], s * q[5], q[0], q[2], s * q[1]);
                face(TRIM, 0, q[0], q[2] - .09f, s * (q[1] + .01f), q[4], q[6] - .09f, s * (q[5] + .01f), q[4], q[6] + .02f, s * (q[5] + .02f), q[0], q[2] + .02f, s * (q[1] + .02f));
            }
            face(WOOD, 0, q[0], q[2] - .12f, -q[1], q[4], q[6] - .12f, -q[5], q[4], q[6] - .12f, q[5], q[0], q[2] - .12f, q[1]);
        }
        lathe(.25f, .3f, 0, 7, DARKWOOD, 0, 0, .055f, 0, .035f, 4.6f);
        box(-1.95f, .98f, -.03f, .25f, 1.04f, .03f, DARKWOOD);
        for (int i = 0; i < 7; i++) for (int j = 0; j < 5; j++) {
            float[] p = new float[12];
            float[][] o = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
            for (int k = 0; k < 4; k++) {
                float y = o[k][0] / 7f, x = o[k][1] / 5f;
                p[k * 3] = .19f - 2.05f * x * (1 - y); p[k * 3 + 1] = 1.08f + 3.5f * y; p[k * 3 + 2] = .42f * (float) (Math.sin(x * Math.PI) * Math.sin((.15 + .85 * y) * Math.PI) * (1 - y));
            }
            face(i % 3 == 1 ? new float[]{.93f, .62f, .36f} : WHITE, .10f, p);
        }
        face(WHITE, .08f, .33f, 4.3f, 0, .36f, 1.0f, .02f, 2.15f, .95f, .05f);
        face(RED, .25f, .25f, 4.9f, 0, -.4f, 4.92f, .06f, -.4f, 4.74f, .06f, .25f, 4.72f, 0);
        face(WHITE, .25f, .25f, 4.72f, 0, -.4f, 4.74f, .06f, -.4f, 4.56f, .06f, .25f, 4.54f, 0);
        lathe(1.75f, .72f, 0, 6, FIRE, 1, 0, .06f, 0, .12f, .12f, .05f, .3f);
    }

    private void shore() {
        lathe(0, 0, 0, 9, ROCK, 0, .3f, 4.1f, 0, 3.5f, .4f, 2.7f, .82f, 2.1f, 1, 0, 1.02f);
        lathe(-2.6f, 0, 2, 6, ROCK, 0, .25f, 1.1f, 0, .75f, .5f, .1f, .8f);
        lathe(3.4f, 0, 1.6f, 7, ROCK, 0, .25f, .9f, 0, .6f, .4f, .1f, .6f);
        for (int i = 0; i < 5; i++) lathe(0, 1, 0, 22, i % 2 == 0 ? WHITE : RED, 0, .04f, .98f - .075f * i, .84f * i, .98f - .075f * (i + 1), .84f * (i + 1));
        lathe(0, 5.2f, 0, 22, DARKWOOD, 0, 0, .6f, 0, .92f, .06f, .92f, .16f, .5f, .16f);
        for (int i = 0; i < 14; i++) { double a = i * Math.PI / 7; float x = .88f * (float) Math.cos(a), z = .88f * (float) Math.sin(a); box(x - .015f, 5.36f, z - .015f, x + .015f, 5.66f, z + .015f, WHITE); }
        lathe(0, 5.66f, 0, 22, WHITE, 0, 0, .87f, 0, .9f, .03f, .87f, .05f);
        lathe(0, 5.36f, 0, 14, FIRE, 1, .3f, .46f, 0, .46f, .74f);
        lathe(0, 6.1f, 0, 18, RED, 0, .1f, .66f, 0, .6f, .12f, .3f, .48f, .06f, .64f, .03f, .95f);
        arch(0, 0, 1.0f, .97f, .24f, .85f);
        for (float y : new float[]{2.75f, 3.9f}) arch(0, 0, y, .98f - .089f * (y - 1), .11f, .36f);
        box(1.35f, .7f, -.9f, 3.0f, 1.75f, .7f, WALL);
        for (int s = -1; s <= 1; s += 2) face(RED, 0, 1.2f, 1.68f, -.1f + s * .98f, 3.15f, 1.68f, -.1f + s * .98f, 3.15f, 2.45f, -.1f, 1.2f, 2.45f, -.1f);
        face(WALL, 0, 3.0f, 1.75f, -.9f, 3.0f, 1.75f, .7f, 3.0f, 2.4f, -.1f);
        window(1.8f, 1.05f, .7f, .16f, .4f); window(2.55f, 1.05f, .7f, .16f, .4f);
        int from = n;
        palm(-2.2f, -.6f, .82f, -1.3f);
        for (int i = from + 1; i < n; i += SOLID) buf[i] += .75f;
    }

    private void camp() {
        float[] tent = {.94f, .50f, .22f}, dark = {.72f, .33f, .15f};
        float x = -1.7f;
        for (int s = -1; s <= 1; s += 2) {
            face(s < 0 ? tent : dark, .16f, x + s * 2, 0, 1.7f, x + s * 1.9f, 0, -1.9f, x, 2.75f, -1.7f, x, 2.95f, 1.4f);
            face(tent, .12f, x + s * 2, 0, 1.7f, x + s * .75f, 0, 1.85f, x, 2.95f, 1.4f);
            box(x + s * 3.0f - .03f, 0, 2.2f, x + s * 3.0f + .03f, .3f, 2.26f, WOOD);
            face(WHITE, .1f, x, 2.95f, 1.4f, x + s * 3.0f, .24f, 2.23f, x + s * 3.0f, .27f, 2.23f);
        }
        face(new float[]{1, .70f, .34f}, .95f, x - .95f, 0, 1.55f, x + .95f, 0, 1.55f, x, 2.6f, 1.3f);
        for (int i = 0; i < 9; i++) { double a = i * Math.PI * 2 / 9; lathe(2 + .62f * (float) Math.cos(a), 0, 2.2f + .62f * (float) Math.sin(a), 6, ROCK, 0, .2f, .19f, 0, .17f, .12f, .02f, .22f); }
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), tx = -sa * .06f, tz = ca * .06f;
            face(WOOD, .22f, 2 + .5f * ca - tx, .06f, 2.2f + .5f * sa - tz, 2 + .5f * ca + tx, .06f, 2.2f + .5f * sa + tz, 2 + tx, .62f, 2.2f + tz, 2 - tx, .62f, 2.2f - tz);
        }
        lathe(3.9f, 0, 2.4f, 9, WOOD, 0, .1f, .36f, 0, .36f, .46f, 0, .47f);
        lathe(.4f, 0, 3.4f, 9, WOOD, 0, .1f, .34f, 0, .34f, .42f, 0, .43f);
        for (float[] a : new float[][]{{-5.6f, -1.6f, 1.4f}, {-7.6f, -3.4f, 1.75f}, {-4.4f, -4.6f, 1.6f}, {4.6f, -2.2f, 1.45f}, {6.4f, -3.8f, 1.8f}, {2.2f, -5, 1.6f}, {8.6f, -1.6f, 1.35f}, {-10, -1.4f, 1.4f}, {11, -4, 1.7f}, {-12.4f, -4, 1.7f}, {.2f, -7, 1.9f}}) pine(a[0], a[1], a[2]);
    }

    // ---------------------------------------------------------------- GPU

    private static final String FP = "precision highp float;";

    void init(int width, int height) {
        w = width; h = height;
        n = 0;
        build();
        FloatBuffer b = ByteBuffer.allocateDirect(4 * n).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(buf, 0, n).position(0);
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0);
        vbo = id[0];
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 4 * n, b, GLES20.GL_STATIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        buf = new float[0];
        solid = program("attribute vec3 p,q;attribute vec4 c;uniform mat4 vp,m;uniform float mir;varying vec3 wp,wn;varying vec4 vc;"
                + "void main(){vec4 a=m*vec4(p,1.);wp=a.xyz;wn=(m*vec4(q,0.)).xyz;vc=c;a.y*=mir;gl_Position=vp*a;}",
                FP + "varying vec3 wp,wn;varying vec4 vc;uniform vec3 eye,sky,hor,sun,sunc;uniform float t,lit,dim,lamp;uniform vec3 warm;"
                + "void main(){vec3 N=normalize(wn),V=normalize(eye-wp);if(dot(N,V)<0.)N=-N;"
                + "vec3 l=mix(hor*.34,sky*.85+.09,N.y*.5+.5)+sunc*max(dot(N,sun),0.);"
                + "vec3 k=warm-wp;l+=vec3(1.,.6,.28)*lit*(1.-lamp)*(max(dot(N,normalize(k)),0.)*11./(7.+dot(k,k))+.26*exp(-wp.y*1.1));"
                + "float f=.88+.12*sin(t*1.5+wp.x*2.1+wp.z*3.7);"
                + "vec3 o=vc.rgb*l*(1.-vc.a)+vc.rgb*vc.a*1.12*f*mix(.45,1.,lit);"
                + "o+=pow(1.-max(dot(N,V),0.),3.)*hor*.4*(1.-vc.a);gl_FragColor=vec4(o*dim,1.);}", "p", "q", "c");
        flat = program("attribute vec3 p;attribute vec4 c;uniform mat4 vp;varying vec4 vc;void main(){vc=c;gl_Position=vp*vec4(p,1.);}",
                FP + "varying vec4 vc;void main(){gl_FragColor=vc;}", "p", "c");
        spark = program("attribute vec3 p;attribute float s;attribute vec4 c;uniform mat4 vp;uniform float k;varying vec4 vc;void main(){vc=c;gl_Position=vp*vec4(p,1.);gl_PointSize=max(1.5,s*k/gl_Position.w);}",
                FP + "varying vec4 vc;void main(){float d=length(gl_PointCoord-.5)*2.;float a=max(0.,1.-d);a=a*a*(.6+.4*a);gl_FragColor=vec4(vc.rgb*vc.a*a,0.);}", "p", "s", "c");
        sky = program("attribute vec3 p;varying vec2 q;void main(){q=p.xy;gl_Position=vec4(p.xy,.9999,1.);}",
                FP + "varying vec2 q;uniform vec3 a,b,c;uniform vec4 sun;uniform float asp,cres;"
                + "void main(){float y=clamp((q.y+.45)/1.45,0.,1.);vec3 o=mix(mix(c,b,smoothstep(0.,.5,y)),a,smoothstep(.35,1.,y));"
                + "vec2 d=(q-sun.xy)*vec2(asp,1.);float r=length(d);o+=vec3(1.,.8,.55)*sun.w*exp(-r*2.6);"
                + "float disc=smoothstep(sun.z+.005,sun.z-.005,r);float cut=smoothstep(sun.z*.86-.005,sun.z*.86+.005,length(d-vec2(sun.z*.45,sun.z*.2)));"
                + "o=mix(o,vec3(1.,.96,.86),disc*mix(1.,cut,cres));o+=(fract(sin(dot(gl_FragCoord.xy,vec2(12.9898,78.233)))*43758.5453)-.5)/160.;gl_FragColor=vec4(o,1.);}", "p");
        fov = full ? 40 : wide ? 34 : 30;
        Matrix.perspectiveM(proj, 0, fov, w / (float) h, full ? 2 : 5, 90);
        scale = h / (float) (2 * Math.tan(Math.toRadians(fov / 2)));
        GLES20.glViewport(0, 0, w, h);
        GLES20.glDepthFunc(GLES20.GL_LEQUAL);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        setMood(next, kind, period, gloom);
    }

    private static int program(String vs, String fs, String... names) {
        int p = GLES20.glCreateProgram();
        for (int i = 0; i < 2; i++) {
            int s = GLES20.glCreateShader(i == 0 ? GLES20.GL_VERTEX_SHADER : GLES20.GL_FRAGMENT_SHADER);
            GLES20.glShaderSource(s, i == 0 ? vs : fs);
            GLES20.glCompileShader(s);
            int[] ok = new int[1];
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) throw new IllegalStateException(GLES20.glGetShaderInfoLog(s));
            GLES20.glAttachShader(p, s);
        }
        for (int i = 0; i < names.length; i++) GLES20.glBindAttribLocation(p, i, names[i]);
        GLES20.glLinkProgram(p);
        return p;
    }

    void setMood(int view, int weather, int p, int g) { next = view; kind = weather; if (scene < 0) scene = next; period = p; gloom = g; rgb(Sky.tone(p, 0, g), top); rgb(Sky.tone(p, 1, g), mid); rgb(Sky.tone(p, 2, g), low); }

    private static void rgb(int c, float[] o) { o[0] = Color.red(c) / 255f; o[1] = Color.green(c) / 255f; o[2] = Color.blue(c) / 255f; }

    /** Alamat setelan GPU dicari sekali saja; mencarinya tiap gambar memperlambat. */
    private final java.util.HashMap<String, Integer>[] known = new java.util.HashMap[64];
    private int u(int p, String s) {
        if (p >= known.length) return GLES20.glGetUniformLocation(p, s);
        if (known[p] == null) known[p] = new java.util.HashMap<>();
        Integer i = known[p].get(s);
        if (i == null) known[p].put(s, i = GLES20.glGetUniformLocation(p, s));
        return i;
    }

    void draw(float clock) {
        float t = clock - base;
        // Pergantian pemandangan lewat tirai gelap yang menutup lalu membuka.
        float dt = Math.min(.2f, t - last);
        last = t;
        if (next != scene || !full && t > 1500) { veil += dt * 1.5f; if (veil >= 1) { veil = 1; scene = next; base = clock; last = 0; t = 0; } } else veil = Math.max(0, veil - dt * 1.1f);
        boolean night = period == Sky.MALAM || period == Sky.FAJAR;
        float lit = period == Sky.SIANG ? .25f : period == Sky.PAGI ? .35f : period == Sky.SORE ? .5f : 1;
        if (scene == KEMAH) lit = Math.max(lit, .55f);
        if (full) {
            // Kamera datang dari jauh dan rendah, lalu mengitari masjid pelan-pelan.
            float e = 1 - (float) Math.exp(-t / 3.6f), a = (float) Math.toRadians(-64 * (1 - e) + 23 * Math.sin(t * .15f) * e), r = 24 - 8.2f * e + .7f * (float) Math.sin(t * .21f) * e;
            eye[0] = r * (float) Math.sin(a); eye[1] = 1.1f + 1.5f * e + .7f * (float) Math.sin(t * .17f) * e; eye[2] = r * (float) Math.cos(a);
            Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], 0, 3.75f, 0, 0, 1, 0);
        } else if (wide) {
            float a = (float) Math.toRadians(11 * Math.sin(t * .07f)), x = -4.3f;
            eye[0] = 23 * (float) Math.sin(a) + x * (float) Math.cos(a); eye[1] = 3 + .4f * (float) Math.sin(t * .09f); eye[2] = 23 * (float) Math.cos(a) - x * (float) Math.sin(a);
            Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], x * (float) Math.cos(a), 3.3f, -x * (float) Math.sin(a), 0, 1, 0);
        } else {
            // Masjid berdiri di halaman; bagian bawah layar disisakan untuk deretan jam shalat.
            float a = (float) Math.toRadians(20 * Math.sin(t * .16f));
            eye[0] = 21.5f * (float) Math.sin(a); eye[1] = 2.9f + .5f * (float) Math.sin(t * .12f); eye[2] = 21.5f * (float) Math.cos(a);
            Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], 0, 2.05f, 0, 0, 1, 0);
        }
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
        GLES20.glDepthMask(true);
        GLES20.glClearColor(0, 0, 0, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        {
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            sky(night, t);
            m = 0;
            hills();
            send(flat, FLAT, GLES20.GL_TRIANGLES, vp, 3, 4);
            GLES20.glEnable(GLES20.GL_BLEND);
            m = 0;
            if (night && gloom == 0) stars(t);
            send(spark, SPARK, GLES20.GL_POINTS, vp, 3, 1, 4);
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            if (!full) { clouds(t); storm(t); }
            // Pantulan di permukaan air atau marmer: benda yang sama, dibalik.
            GLES20.glDisable(GLES20.GL_BLEND);
            things(t, lit, -1, .55f);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glDepthMask(false);
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            m = 0;
            ground();
            send(flat, FLAT, GLES20.GL_TRIANGLES, vp, 3, 4);
            GLES20.glDepthMask(true);
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT);
        }
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glDepthMask(false);
        m = 0;
        pool(lit);
        send(flat, FLAT, GLES20.GL_TRIANGLES, vp, 3, 4);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        things(t, lit, 1, 1);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glDepthMask(false);
        m = 0;
        if (full) ripples(t);
        if (!night && gloom < 2) birds(t);
        if (scene == DANAU || scene == PANTAI) waves(t);
        if (scene == PANTAI) beam(t, lit);
        if (gloom == 2) rain(t);
        send(flat, FLAT, GLES20.GL_TRIANGLES, vp, 3, 4);
        m = 0;
        glows(t, lit);
        send(spark, SPARK, GLES20.GL_POINTS, vp, 3, 1, 4);
        if (full) lamps(t);
        if (veil > 0) {
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            m = 0;
            screen(.02f, .03f, .07f, veil, 1);
            send(flat, FLAT, GLES20.GL_TRIANGLES, one, 3, 4);
        }
        GLES20.glDepthMask(true);
    }

    private void screen(float r, float g, float b, float a, float solid) {
        for (float[] o : new float[][]{{-1, -1}, {1, -1}, {1, 1}, {-1, -1}, {1, 1}, {-1, 1}}) f(o[0], o[1], 0, r, g, b, a, solid);
    }

    private void things(float t, float lit, float mirror, float dim) {
        solid(vp, one, t, lit, mirror, dim, 0, range[scene][0], range[scene][1]);
        if (scene == MASJID) solid(vp, one, t, lit, mirror, dim, 0, mosqueEnd, treeEnd);
        if (scene == DANAU || scene == PANTAI) {
            boolean near = scene == DANAU;
            Matrix.setIdentityM(model, 0);
            float drift = near ? .5f * (float) Math.sin(t * .13f) : 11 * (float) Math.sin(t * .03f + 1);
            Matrix.translateM(model, 0, drift, .02f + .06f * (float) Math.sin(t * 1.1f), near ? 1.2f : -9);
            Matrix.rotateM(model, 0, near ? 14 + 10 * (float) Math.sin(t * .11f) : (float) Math.cos(t * .03f + 1) > 0 ? 0 : 180, 0, 1, 0);
            Matrix.rotateM(model, 0, 3.2f * (float) Math.sin(t * .9f), 1, 0, 0);
            Matrix.rotateM(model, 0, 1.6f * (float) Math.sin(t * .7f + 1), 0, 0, 1);
            if (near) Matrix.scaleM(model, 0, 1.32f, 1.32f, 1.32f);
            solid(vp, model, t, lit, mirror, dim, 0, range[BOAT][0], range[BOAT][1]);
        }
    }

    private static final float[][] PUFF = {{0, 0, 2.6f, 1}, {2.3f, -.25f, 1.9f, .85f}, {-2.4f, -.3f, 2, .85f}, {4.1f, -.55f, 1.25f, .6f}, {-4.2f, -.6f, 1.3f, .6f}, {.9f, .75f, 1.9f, .9f}, {-1.2f, .6f, 1.6f, .8f}};
    private static final float[] CIRCLE = new float[2 * 21];
    static { for (int i = 0; i <= 20; i++) { CIRCLE[i * 2] = (float) Math.cos(i * Math.PI / 10); CIRCLE[i * 2 + 1] = (float) Math.sin(i * Math.PI / 10); } }

    /** Awan lembut dari gumpalan cahaya yang memudar di tepinya, sewarna langit saat itu. */
    private void clouds(float t) {
        int count = kind == Weather.CLEAR ? 2 : kind == Weather.PARTLY ? 5 : 8;
        boolean dark = period == Sky.MALAM || period == Sky.FAJAR;
        float mix = dark ? .22f : gloom == 2 ? .45f : .78f, top = dark ? .16f : 1, a = gloom == 2 ? .5f : .42f;
        float r = mid[0] * (1 - mix) + top * mix + .05f, g = mid[1] * (1 - mix) + top * mix + .05f, b = mid[2] * (1 - mix) + (dark ? .24f : top) * mix + .06f;
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        for (int i = 0; i < count; i++) {
            float x = (star[i * 4] * 64 + i * 8 + t * (.22f + .16f * star[i * 4 + 1])) % 64 - 32, k = .8f + .7f * star[i * 4 + 2], y = 8.2f + 3.6f * star[i * 4 + 3], z = -22;
            m = 0;
            for (float[] q : PUFF) {
                float px = x + q[0] * k, py = y + q[1] * k, rx = q[2] * k * 1.25f, ry = q[2] * k * .62f, c = a * q[3];
                for (int o = 0; o < 20; o++) {
                    float c0 = CIRCLE[o * 2], s0 = CIRCLE[o * 2 + 1], c1 = CIRCLE[o * 2 + 2], s1 = CIRCLE[o * 2 + 3], h = c * .5f;
                    f(px, py, z, r, g, b, c, 1); f(px + rx * .5f * c0, py + ry * .5f * s0, z, r, g, b, h, 1); f(px + rx * .5f * c1, py + ry * .5f * s1, z, r, g, b, h, 1);
                    f(px + rx * .5f * c0, py + ry * .5f * s0, z, r, g, b, h, 1); f(px + rx * c0, py + ry * s0, z, r, g, b, 0, 1); f(px + rx * c1, py + ry * s1, z, r, g, b, 0, 1);
                    f(px + rx * .5f * c0, py + ry * .5f * s0, z, r, g, b, h, 1); f(px + rx * c1, py + ry * s1, z, r, g, b, 0, 1); f(px + rx * .5f * c1, py + ry * .5f * s1, z, r, g, b, h, 1);
                }
            }
            send(flat, FLAT, GLES20.GL_TRIANGLES, vp, 3, 4);
        }
        m = 0;
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }

    /** Kilat sesekali saat hujan petir. */
    private void storm(float t) {
        if (kind != Weather.STORM) return;
        float q = t % 7.3f, f = q < .12f ? 1 : q < .2f ? .25f : q < .34f ? .8f : q < .7f ? (.7f - q) : 0;
        if (f <= 0) return;
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        m = 0;
        screen(.75f, .82f, 1, .34f * f, 0);
        send(flat, FLAT, GLES20.GL_TRIANGLES, one, 3, 4);
        m = 0;
        Random r = new Random((long) (t / 7.3f) * 31 + 5);
        float x = -14 + 28 * r.nextFloat(), y = 13;
        for (int i = 0; i < 9; i++) {
            float nx = x + (r.nextFloat() - .5f) * 2.2f, ny = y - 1.35f, w = .1f * (1 - i / 11f);
            for (float[] o : new float[][]{{x - w, y}, {x + w, y}, {nx + w, ny}, {x - w, y}, {nx + w, ny}, {nx - w, ny}}) f(o[0], o[1], -24, .9f, .94f, 1, f, 0);
            x = nx; y = ny;
        }
        send(flat, FLAT, GLES20.GL_TRIANGLES, vp, 3, 4);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }

    /** Lingkaran riak yang menjauh dari perahu atau karang. */
    private void waves(float t) {
        for (int k = 0; k < 4; k++) {
            float q = (t * .13f + k / 4f) % 1, r = (scene == DANAU ? 2.4f : 4) + 4.6f * q, a = .22f * (float) Math.sin(q * Math.PI), z = scene == DANAU ? 1.2f : 0;
            for (int i = 0; i < ARC; i++) {
                float a0 = i * 6.28319f / ARC, a1 = (i + 1) * 6.28319f / ARC;
                for (float[] o : new float[][]{{a0, 0}, {a1, 0}, {a1, 1}, {a0, 0}, {a1, 1}, {a0, 1}}) { float rr = r + .07f * o[1]; f(rr * (float) Math.cos(o[0]), .03f, z + rr * .8f * (float) Math.sin(o[0]), .85f, .92f, 1, a, 0); }
            }
        }
    }

    private void beam(float t, float lit) {
        if (lit < .4f) return;
        for (int s = 0; s < 2; s++) {
            double a = t * .55f + s * Math.PI;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), y = 5.75f, l = 17, w = 1.5f, h = .32f * lit;
            f(0, y, 0, 1, .86f, .58f, h, 0); f(ca * l - sa * w, y, sa * l + ca * w, 0, 0, 0, 0, 0); f(ca * l + sa * w, y, sa * l - ca * w, 0, 0, 0, 0, 0);
            f(0, y, 0, 1, .86f, .58f, h, 0); f(ca * l, y + w, sa * l, 0, 0, 0, 0, 0); f(ca * l, y - w, sa * l, 0, 0, 0, 0, 0);
        }
    }

    private void solid(float[] cam, float[] mod, float t, float lit, float mirror, float dim, float lamp, int from, int to) {
        GLES20.glUseProgram(solid);
        GLES20.glUniformMatrix4fv(u(solid, "vp"), 1, false, cam, 0);
        GLES20.glUniformMatrix4fv(u(solid, "m"), 1, false, mod, 0);
        GLES20.glUniform1f(u(solid, "mir"), mirror);
        GLES20.glUniform3f(u(solid, "eye"), lamp > 0 ? 0 : eye[0], lamp > 0 ? 0 : eye[1], lamp > 0 ? 0 : eye[2]);
        GLES20.glUniform3fv(u(solid, "sky"), 1, mid, 0);
        GLES20.glUniform3fv(u(solid, "hor"), 1, low, 0);
        GLES20.glUniform3f(u(solid, "sun"), -.52f, .62f, .59f);
        float k = period == Sky.MALAM ? .34f : period == Sky.FAJAR ? .42f : period == Sky.SIANG ? .9f : period == Sky.PAGI ? .8f : .62f;
        boolean cool = period == Sky.MALAM;
        GLES20.glUniform3f(u(solid, "sunc"), k * (cool ? .75f : 1), k * (cool ? .85f : .86f), k * (cool ? 1.1f : .7f));
        GLES20.glUniform1f(u(solid, "t"), t);
        float jump = scene == KEMAH ? .12f * (float) Math.sin(t * 9) + .08f * (float) Math.sin(t * 14.3f) : 0;
        if (scene == KEMAH) GLES20.glUniform3f(u(solid, "warm"), 2 + jump, .9f, 3 + jump);
        else GLES20.glUniform3f(u(solid, "warm"), scene == RUMAH ? .6f : 0, scene == RUMAH ? 1.5f : 1.3f, scene == RUMAH ? 4.4f : 6.5f);
        GLES20.glUniform1f(u(solid, "lit"), lit);
        GLES20.glUniform1f(u(solid, "dim"), dim);
        GLES20.glUniform1f(u(solid, "lamp"), lamp);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        int[] size = {3, 3, 4}, at = {0, 12, 24};
        for (int i = 0; i < 3; i++) { GLES20.glEnableVertexAttribArray(i); GLES20.glVertexAttribPointer(i, size[i], GLES20.GL_FLOAT, false, 4 * SOLID, at[i]); }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, from, to - from);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
    }

    private void send(int p, int stride, int mode, float[] cam, int... size) {
        if (m == 0) return;
        moving.clear();
        moving.put(tmp, 0, m);
        GLES20.glUseProgram(p);
        GLES20.glUniformMatrix4fv(u(p, "vp"), 1, false, cam, 0);
        if (p == spark) GLES20.glUniform1f(u(p, "k"), scale);
        for (int i = 0, o = 0; i < size.length; o += size[i++]) {
            GLES20.glEnableVertexAttribArray(i);
            moving.position(o);
            GLES20.glVertexAttribPointer(i, size[i], GLES20.GL_FLOAT, false, 4 * stride, moving);
        }
        for (int i = size.length; i < 3; i++) GLES20.glDisableVertexAttribArray(i);
        GLES20.glDrawArrays(mode, 0, m / stride);
    }

    /** Warna sudah dikalikan bening, supaya pas ditumpuk di atas kaca panel. */
    private void f(float x, float y, float z, float r, float g, float b, float a, float solid) {
        tmp[m++] = x; tmp[m++] = y; tmp[m++] = z; tmp[m++] = r * a; tmp[m++] = g * a; tmp[m++] = b * a; tmp[m++] = a * solid;
    }

    private void s(float x, float y, float z, float size, float r, float g, float b, float a) {
        tmp[m++] = x; tmp[m++] = y; tmp[m++] = z; tmp[m++] = size; tmp[m++] = r; tmp[m++] = g; tmp[m++] = b; tmp[m++] = a;
    }

    private void sky(boolean night, float t) {
        GLES20.glUseProgram(sky);
        float x = full ? -.8f + .05f * (float) Math.sin(t * .15f) : -.27f + .02f * (float) Math.sin(t * .16f), y = full ? .3f : .66f;
        GLES20.glUniform4f(u(sky, "sun"), x, y, gloom == 2 ? -1 : (night ? .06f : .085f) * (full ? 1 : 1.7f), (night ? .22f : .5f) * (gloom == 0 ? 1 : gloom == 1 ? .5f : .2f));
        GLES20.glUniform3fv(u(sky, "a"), 1, top, 0);
        GLES20.glUniform3fv(u(sky, "b"), 1, mid, 0);
        GLES20.glUniform3fv(u(sky, "c"), 1, low, 0);
        GLES20.glUniform1f(u(sky, "asp"), w / (float) h);
        GLES20.glUniform1f(u(sky, "cres"), night ? 1 : 0);
        moving.clear();
        moving.put(new float[]{-1, -1, 0, 1, -1, 0, -1, 1, 0, 1, 1, 0}).position(0);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glDisableVertexAttribArray(1);
        GLES20.glDisableVertexAttribArray(2);
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 12, moving);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    private void hills() {
        for (int k = 0; k < 2; k++) {
            float r = 52 - 14 * k, q = k == 0 ? .62f : .36f;
            for (int i = 0; i < 96; i++) {
                double a = i * Math.PI * 2 / 96, b = (i + 1) * Math.PI * 2 / 96;
                float x0 = r * (float) Math.cos(a), z0 = r * (float) Math.sin(a), x1 = r * (float) Math.cos(b), z1 = r * (float) Math.sin(b), h0 = 1.6f * hills[k * 97 + i], h1 = 1.6f * hills[k * 97 + i + 1];
                hill(x0, h0, z0, q); hill(x1, h1, z1, q); hill(x1, -1, z1, q * 1.25f);
                hill(x0, h0, z0, q); hill(x1, -1, z1, q * 1.25f); hill(x0, -1, z0, q * 1.25f);
            }
        }
    }

    private void hill(float x, float y, float z, float k) { f(x, y, z, (low[0] * .6f + mid[0] * .4f) * k, (low[1] * .6f + mid[1] * .4f) * k, (low[2] * .6f + mid[2] * .4f) * k, 1, 1); }

    private void ground() {
        float[] rad = {0, 9, 18, 60}, al = {.70f, .78f, .92f, 1}, k = {.16f, .16f, .2f, .42f};
        // Air memantul lebih jernih; tanah perkemahan hampir tidak memantul.
        if (scene == DANAU || scene == PANTAI) { al[0] = .52f; al[1] = .62f; al[2] = .84f; k[0] = k[1] = .26f; k[2] = .32f; }
        if (scene == KEMAH) { al[0] = .93f; al[1] = .94f; al[2] = .97f; }
        float gr = scene == KEMAH ? .8f : 1, gg = scene == KEMAH ? 1.25f : 1, gb = scene == KEMAH ? .75f : 1;
        float[] tone = scene == DANAU || scene == PANTAI ? mid : low;
        for (int j = 0; j < 3; j++) for (int i = 0; i < 48; i++) {
            float a = i * 6.28319f / 48, b = (i + 1) * 6.28319f / 48;
            float[][] p = {{a, j}, {b, j}, {b, j + 1}, {a, j}, {b, j + 1}, {a, j + 1}};
            for (float[] q : p) { int o = (int) q[1]; f(rad[o] * (float) Math.cos(q[0]), 0, rad[o] * (float) Math.sin(q[0]), tone[0] * k[o] * gr, tone[1] * k[o] * gg, tone[2] * k[o] * gb, al[o], 1); }
        }
    }

    /** Cahaya hangat yang tumpah di halaman. */
    private void pool(float lit) {
        float x = scene == KEMAH ? 2 : scene == DANAU ? 1.6f : 0;
        if (scene == DANAU || scene == PANTAI) lit *= .45f;
        for (int i = 0; i < 40; i++) {
            float a = i * 6.28319f / 40, b = (i + 1) * 6.28319f / 40, z = 2.6f, rx = 9, rz = 7;
            f(x, .02f, z, 1, .58f, .24f, .42f * lit, 0);
            f(x + rx * (float) Math.cos(a), .02f, z + rz * (float) Math.sin(a), 0, 0, 0, 0, 0);
            f(x + rx * (float) Math.cos(b), .02f, z + rz * (float) Math.sin(b), 0, 0, 0, 0, 0);
        }
    }

    private void stars(float t) {
        for (int i = 0; i < star.length; i += 4) {
            double a = star[i] * 6.28319, e = .1 + 1.2 * star[i + 1];
            float c = (float) Math.cos(e), b = .35f + .65f * (float) Math.pow(.5 + .5 * Math.sin(t * (.7f + star[i + 2] * 2) + star[i + 3] * 30), 2);
            s(70 * c * (float) Math.cos(a), 70 * (float) Math.sin(e), 70 * c * (float) Math.sin(a), .3f + .45f * star[i + 2], 1, .96f, .88f, b);
        }
    }

    /** Lingkaran suara yang mengembang mendatar dari balkon kedua menara depan. */
    private void ripples(float t) {
        for (int side = -1; side <= 1; side += 2) for (int k = 0; k < RINGS; k++) {
            float q = (t / 4.6f + k / (float) RINGS + (side > 0 ? .16f : 0)) % 1, a = .5f * (float) Math.sin(q * Math.PI) * (1 - q * .55f), r = .5f + 3.4f * q, y = 4.75f + .5f * q, wd = .05f + .05f * q;
            for (int i = 0; i < ARC; i++) {
                float a0 = i * 6.28319f / ARC, a1 = (i + 1) * 6.28319f / ARC;
                float[][] p = {{a0, 0}, {a1, 0}, {a1, 1}, {a0, 0}, {a1, 1}, {a0, 1}};
                for (float[] o : p) { float rr = r + o[1] * wd; f(side * 4.5f + rr * (float) Math.cos(o[0]), y, 3.3f + rr * (float) Math.sin(o[0]), 1, .8f, .5f, a, 0); }
            }
        }
    }

    /** Hujan di halaman beserta riaknya di lantai. */
    private void rain(float t) {
        for (int i = 0; i < 110; i++) {
            float a = star[i * 4], b = star[i * 4 + 1], c = star[i * 4 + 2], x = -17 + 34 * a, z = -5 + 17 * b, y = 12 * (1 - (c + t * (.95f + .3f * a)) % 1), o = .30f + .2f * c;
            f(x, y, z, .75f, .86f, 1, 0, 0); f(x + .025f, y, z, .75f, .86f, 1, 0, 0); f(x - .05f, y - .75f, z, .75f, .86f, 1, o, 0);
        }
        for (int i = 0; i < 16; i++) {
            float q = (t * .9f + star[i * 4 + 3]) % 1, k = (float) Math.floor(t * .9f + star[i * 4 + 3]), h1 = (float) Math.abs(Math.sin(k * 12.9 + i * 78.2) * 43758.5 % 1), h2 = (float) Math.abs(Math.sin(k * 39.3 + i * 11.1) * 24634.6 % 1);
            float x = -13 + 26 * h1, z = 5 + 8 * h2, r = .12f + .75f * q, a = .34f * (1 - q);
            for (int j = 0; j < 16; j++) {
                float a0 = j * 6.28319f / 16, a1 = (j + 1) * 6.28319f / 16;
                float[][] p = {{a0, 0}, {a1, 0}, {a1, 1}, {a0, 0}, {a1, 1}, {a0, 1}};
                for (float[] o : p) { float rr = r + .05f * o[1]; f(x + rr * (float) Math.cos(o[0]), .03f, z + rr * (float) Math.sin(o[0]), .8f, .88f, 1, a, 0); }
            }
        }
    }

    private void birds(float t) {
        for (int i = 0; i < 9; i++) {
            float a = -t * (.2f + .012f * (i % 3)) + i * .19f + (i % 2) * .1f, r = 6.4f + (i % 4) * .5f, x = r * (float) Math.cos(a), z = r * (float) Math.sin(a), y = 6.1f + .5f * (float) Math.sin(t * .5f + i) + (i % 3) * .3f;
            float dx = (float) Math.sin(a), dz = -(float) Math.cos(a), ox = (float) Math.cos(a), oz = (float) Math.sin(a), flap = .2f * (float) Math.sin(t * 8.5f + i * 1.7f);
            for (int k = -1; k <= 1; k += 2) {
                f(x + dx * .13f, y, z + dz * .13f, .1f, .08f, .12f, 1, 1);
                f(x - dx * .1f, y, z - dz * .1f, .1f, .08f, .12f, 1, 1);
                f(x + k * ox * .36f - dx * .05f, y + flap, z + k * oz * .36f - dz * .05f, .1f, .08f, .12f, 1, 1);
            }
        }
    }

    private void glows(float t, float lit) {
        float p = .8f + .2f * (float) Math.sin(t * 1.1f);
        if (scene == RUMAH) {
            s(-1, 1.7f, 1.9f, 5, 1, .60f, .27f, .24f * lit * p); s(2.2f, 1.4f, 1.6f, 3.2f, 1, .60f, .27f, .22f * lit * p);
            for (float[] b : BULB) s(b[0], b[1] + .02f, b[2] + .05f, .62f, 1, .74f, .40f, .75f * Math.max(.3f, lit) * (.85f + .15f * (float) Math.sin(t * 1.3f + b[0] * 3)));
            float j = .85f + .1f * (float) Math.sin(t * 9) + .06f * (float) Math.sin(t * 14.3f);
            s(2.45f, .7f, 2.75f, 2.2f, 1, .52f, .2f, .55f * j);
            s(2, .2f, 4.8f, 4.2f, .2f, .75f, .82f, .2f * lit * p);
            // Asap tipis dari cerobong.
            for (int i = 0; i < 9; i++) { float q = (t * .09f + i / 9f) % 1; s(-2.05f + 1.5f * q * q + .1f * (float) Math.sin(t + i), 5.15f + 2.4f * q, -1.4f, .5f + 1.5f * q, .62f, .62f, .70f, .15f * (float) Math.sin(q * Math.PI)); }
        } else if (scene == DANAU) {
            v4[0] = 1.75f; v4[1] = .9f; v4[2] = 0; v4[3] = 1;
            Matrix.multiplyMV(r4, 0, model, 0, v4, 0);
            s(r4[0], r4[1], r4[2] + .2f, 2.6f, 1, .66f, .3f, .6f * p * Math.max(.4f, lit));
            s(5.34f, 2.25f, 1.8f, 2.2f, 1, .66f, .3f, .55f * p * Math.max(.4f, lit));
        } else if (scene == PANTAI) {
            s(0, 5.75f, .5f, 3.6f, 1, .82f, .5f, .7f * p * Math.max(.4f, lit));
            s(2.2f, 1.3f, 1, 2, 1, .6f, .26f, .4f * p * lit);
        } else if (scene == KEMAH) {
            float j = .85f + .1f * (float) Math.sin(t * 9) + .06f * (float) Math.sin(t * 14.3f);
            s(2, .8f, 2.4f, 5.4f, 1, .5f, .18f, .42f * j);
            s(-1.7f, 1, 1.8f, 3.4f, 1, .6f, .26f, .3f * p);
            for (int i = 0; i < 30; i++) {
                float a = star[i * 4], q = (t * (.75f + .5f * a) + star[i * 4 + 1]) % 1, w = .3f * (1 - q * .8f);
                s(2 + w * (float) Math.sin(i * 2.4f + t * 3 * a), .22f + 1.45f * q, 2.2f + w * (float) Math.cos(i * 1.7f), .82f * (1 - .72f * q), 1, .74f - .5f * q, .3f - .26f * q, .85f * (1 - q));
            }
            for (int i = 0; i < 12; i++) {
                float a = star[120 + i * 4], q = (t * .28f + a) % 1;
                s(2 + 1.1f * q * (float) Math.sin(t + i * 2), .8f + 4.4f * q, 2.2f + .5f * (float) Math.cos(i), .13f, 1, .62f, .25f, 1 - q);
            }
        } else {
        s(0, 1.3f, 3.5f, 4.6f, 1, .58f, .24f, .34f * lit * p);
        for (int k = -1; k <= 1; k += 2) {
            s(k * 2.2f, 1.3f, 3, 3.2f, 1, .56f, .24f, .26f * lit * (.8f + .2f * (float) Math.sin(t * 1.3f + k)));
            s(k * 4.5f, 5.08f, 3.3f, 2.3f, 1, .66f, .32f, .5f * Math.max(.4f, lit) * p);
            s(k * 4.5f, 4.46f, -3.3f, 1.7f, 1, .66f, .32f, .32f * lit);
        }
        }
        int count = gloom == 2 ? 0 : fly.length;
        for (int i = 0; i < count; i += 4) {
            float q = .1f + .16f * fly[i + 2], o = fly[i + 3] * 6.28f, sx = full ? 7.5f : 10;
            float b = (float) Math.max(0, Math.sin(t * (.8f + fly[i + 2]) + o * 3));
            s(sx * (float) Math.sin(t * q + o + fly[i] * 6), .4f + 3.4f * (.5f + .5f * (float) Math.sin(t * q * 1.4f + fly[i + 1] * 6)), 3.6f + 4 * (float) Math.sin(t * q * .8f + fly[i + 1] * 9), .34f, 1, .8f, .42f, b * lit);
        }
    }

    private void lamps(float t) {
        m = 0;
        for (float[] l : LAMPS) {
            float a = 4.6f * (float) Math.sin(t * .9f + l[3]) + 1.4f * (float) Math.sin(t * 2.1f + l[3] * 2), b = 3 * (float) Math.sin(t * .7f + l[3] * 1.7f);
            // Berayun dari titik gantung tinggi di atas layar.
            Matrix.setIdentityM(model, 0);
            Matrix.translateM(model, 0, l[0], l[1] + 4, -l[2]);
            Matrix.rotateM(model, 0, a, 0, 0, 1);
            Matrix.rotateM(model, 0, b, 1, 0, 0);
            Matrix.translateM(model, 0, 0, -4, 0);
            Matrix.rotateM(model, 0, t * 9 + l[3] * 40, 0, 1, 0);
            GLES20.glDepthMask(true);
            GLES20.glDisable(GLES20.GL_BLEND);
            solid(proj, model, t, 1, 1, 1, 1, treeEnd, lampEnd);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glDepthMask(false);
            v4[0] = 0; v4[1] = -.4f; v4[2] = 0; v4[3] = 1;
            Matrix.multiplyMV(r4, 0, model, 0, v4, 0);
            s(r4[0], r4[1], r4[2] + .3f, 2.3f, 1, .6f, .26f, .5f + .08f * (float) Math.sin(t * 2.6f + l[3] * 3));
        }
        send(spark, SPARK, GLES20.GL_POINTS, proj, 3, 1, 4);
    }
}
