package com.kaca.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Foto profil bergambar: astronot, kucing, robot, pria berpeci, wanita berhijab, dan panda. Digambar di bidang 100 x 100. */
final class Face extends View {
    static final int COUNT = 6;
    private static final int[][] BACK = {{0xFF5B4BD6, 0xFF150F3D}, {0xFF3ED0C4, 0xFF0E5C7A}, {0xFFFF8FC7, 0xFF6A35C9}, {0xFFFFCF70, 0xFFE8743B}, {0xFFFFB3C6, 0xFFB65CB8}, {0xFFB6E86B, 0xFF1F9A6B}};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final float u;
    private int kind;

    Face(Context c, float u) {
        super(c);
        this.u = u;
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
        setContentDescription(T.s("Profil"));
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    void set(int kind) { this.kind = Math.floorMod(kind, COUNT); invalidate(); }

    private void fill(int a, int b, float y0, float y1) { p.setStyle(Paint.Style.FILL); p.setShader(new LinearGradient(30, y0, 60, y1, a, b, Shader.TileMode.CLAMP)); }
    private void fill(int a) { p.setStyle(Paint.Style.FILL); p.setShader(null); p.setColor(a); }
    private void line(int a, float w) { p.setStyle(Paint.Style.STROKE); p.setShader(null); p.setColor(a); p.setStrokeWidth(w); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); }

    private static Path shape(float... a) {
        Path s = new Path();
        s.moveTo(a[0], a[1]);
        for (int i = 2; i + 3 < a.length; i += 4) s.quadTo(a[i], a[i + 1], a[i + 2], a[i + 3]);
        s.close();
        return s;
    }

    private void smile(Canvas c, float y, float w, int ink) { line(ink, 2.4f); c.drawArc(50 - w, y - w * .8f, 50 + w, y + w * .8f, 25, 130, false, p); }

    private void eyes(Canvas c, float y, float gap, int ink) {
        fill(ink);
        for (int k = -1; k <= 1; k += 2) c.drawOval(50 + k * gap - 2.8f, y - 3.8f, 50 + k * gap + 2.8f, y + 3.8f, p);
        fill(0xFFFFFFFF);
        for (int k = -1; k <= 1; k += 2) c.drawCircle(50 + k * gap + .9f, y - 1.5f, 1.1f, p);
    }

    private void blush(Canvas c, float y, float gap) { fill(0x59FF6B6B); for (int k = -1; k <= 1; k += 2) c.drawOval(50 + k * gap - 4.5f, y - 2.6f, 50 + k * gap + 4.5f, y + 2.6f, p); }

    private void picture(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(34, 22, 92, BACK[kind][0], BACK[kind][1], Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 100, 100, p);
        switch (kind) {
            case 0:
                fill(0xE6FFFFFF);
                for (float[] s : new float[][]{{16, 34, 1.2f}, {25, 17, 1.7f}, {79, 19, 1.3f}, {88, 40, 1.8f}, {12, 58, 1}, {68, 10, 1}, {90, 63, 1}}) c.drawCircle(s[0], s[1], s[2], p);
                fill(0xFFFFB067, 0xFFE2557A, 8, 28);
                c.drawCircle(83, 27, 7, p);
                line(0xCCFFE1B8, 1.6f);
                c.save(); c.rotate(-20, 83, 27); c.drawOval(71, 24.5f, 95, 29.5f, p); c.restore();
                fill(0xFFFFFFFF, 0xFFB9C2DC, 74, 100);
                c.drawRoundRect(17, 76, 83, 130, 20, 20, p);
                fill(0xFFFF7A59); c.drawRoundRect(27, 88, 37, 93, 2, 2, p);
                fill(0xFF4FC3F7); c.drawCircle(68, 91, 3.4f, p);
                fill(0xFFD5DCEE, 0xFF8E99BC, 40, 62);
                c.drawRoundRect(14, 41, 24, 61, 4, 4, p); c.drawRoundRect(76, 41, 86, 61, 4, 4, p);
                fill(0xFFFFFFFF, 0xFFC4CCE2, 18, 82);
                c.drawCircle(50, 50, 32, p);
                p.setShader(new LinearGradient(28, 34, 74, 68, new int[]{0xFF1A1C4E, 0xFF5A3FC0, 0xFFFF8A6B}, new float[]{0, .6f, 1}, Shader.TileMode.CLAMP));
                c.drawRoundRect(25, 35, 75, 67, 16, 16, p);
                line(0xCCFFFFFF, 3); c.drawArc(29, 39, 57, 63, 185, 62, false, p);
                fill(0xB3FFFFFF); c.drawCircle(66, 58, 1.8f, p);
                break;
            case 1:
                fill(0xFFFFB45E, 0xFFEF7E2E, 78, 100); c.drawOval(20, 76, 80, 130, p);
                fill(0xFFFFB45E, 0xFFF08A35, 14, 44);
                c.drawPath(shape(20, 46, 17, 24, 23, 15, 34, 20, 45, 30), p); c.drawPath(shape(80, 46, 83, 24, 77, 15, 66, 20, 55, 30), p);
                fill(0xFFFF9FA8); c.drawPath(shape(25, 36, 23, 27, 26, 22, 32, 25, 37, 30), p); c.drawPath(shape(75, 36, 77, 27, 74, 22, 68, 25, 63, 30), p);
                fill(0xFFFFC36E, 0xFFF39140, 26, 84); c.drawOval(18, 27, 82, 84, p);
                line(0xFFD96A1E, 3); c.drawLine(50, 29, 50, 37, p); c.drawLine(42, 31, 43.5f, 37, p); c.drawLine(58, 31, 56.5f, 37, p);
                fill(0xFFFFF1DE); c.drawOval(36, 57, 64, 79, p);
                line(0xFF3A2418, 3); c.drawArc(28, 47, 42, 59, 200, 140, false, p); c.drawArc(58, 47, 72, 59, 200, 140, false, p);
                fill(0xFFE8637A); c.drawPath(shape(46, 60, 50, 58.5f, 54, 60, 53, 64, 50, 64.5f, 47, 64, 46, 60), p);
                line(0xFF3A2418, 1.9f); c.drawArc(43, 62, 50, 69, 0, 170, false, p); c.drawArc(50, 62, 57, 69, 10, 170, false, p);
                blush(c, 63, 22);
                line(0xFF252A46, 5.5f); c.drawArc(14, 12, 86, 86, 192, 156, false, p);
                fill(0xFF4B5BE8, 0xFF252A6B, 40, 68); c.drawRoundRect(8, 42, 22, 67, 7, 7, p); c.drawRoundRect(78, 42, 92, 67, 7, 7, p);
                break;
            case 2:
                fill(0xFFE4EAF7, 0xFF97A5C8, 78, 100); c.drawRoundRect(24, 80, 76, 130, 14, 14, p);
                fill(0xFF8D9BC2); c.drawRect(43, 72, 57, 82, p);
                line(0xFFDDE4F5, 3); c.drawLine(50, 14, 50, 26, p);
                fill(0xFFFFE066, 0xFFFF9E3D, 8, 18); c.drawCircle(50, 13, 5, p);
                fill(0xFFB4C0DE, 0xFF7C8AB4, 42, 62); c.drawRoundRect(11, 41, 23, 61, 5, 5, p); c.drawRoundRect(77, 41, 89, 61, 5, 5, p);
                fill(0xFFFFFFFF, 0xFFB7C3E0, 24, 76); c.drawRoundRect(18, 25, 82, 76, 20, 20, p);
                fill(0xFF1D2350, 0xFF0C1030, 34, 68); c.drawRoundRect(25, 33, 75, 68, 13, 13, p);
                fill(0x4066F6FF); c.drawCircle(38, 48, 9, p); c.drawCircle(62, 48, 9, p);
                fill(0xFF7DF9FF); c.drawRoundRect(34.5f, 42, 41.5f, 54, 3.5f, 3.5f, p); c.drawRoundRect(58.5f, 42, 65.5f, 54, 3.5f, 3.5f, p);
                line(0xFF7DF9FF, 2.6f); c.drawArc(42, 50, 58, 63, 25, 130, false, p);
                fill(0x26FFFFFF); c.drawPath(shape(29, 46, 28, 36, 40, 36, 38, 40, 29, 46), p);
                break;
            case 3:
                fill(0xFFFFFFFF, 0xFFD8DEEA, 78, 100); c.drawOval(12, 77, 88, 140, p);
                fill(0xFFD79A6B); c.drawRoundRect(41, 66, 59, 87, 8, 8, p);
                line(0xFFB9C2D4, 1.8f); c.drawLine(50, 88, 50, 100, p);
                line(0xFF2E8C7C, 2.6f); c.drawLine(42, 84, 50, 91, p); c.drawLine(58, 84, 50, 91, p);
                fill(0xFFE3A878); c.drawOval(20, 45, 31, 61, p); c.drawOval(69, 45, 80, 61, p);
                fill(0xFF2A1C18); c.drawRoundRect(25, 30, 75, 53, 10, 10, p);
                fill(0xFFF6C598, 0xFFE2A272, 34, 78); c.drawPath(shape(27, 44, 27, 38, 50, 38, 73, 38, 73, 44, 74, 78, 50, 78, 26, 78, 27, 44), p);
                fill(0xFF33363F, 0xFF0D0E13, 12, 40); c.drawPath(shape(26, 40, 26, 24, 31, 16, 50, 10, 69, 16, 74, 24, 74, 40, 50, 34, 26, 40), p);
                line(0xFFE8BE62, 1.9f); c.drawArc(26, 31.5f, 74, 43, 197, 146, false, p);
                line(0xFF2A1C18, 2.6f); c.drawArc(34, 43, 45, 50, 205, 120, false, p); c.drawArc(55, 43, 66, 50, 215, 120, false, p);
                eyes(c, 53.5f, 10.5f, 0xFF2A1C18);
                line(0xFFC07F52, 1.9f); c.drawArc(47, 55, 53, 62, 30, 120, false, p);
                smile(c, 62, 9, 0xFF7A2E2A);
                blush(c, 62, 17);
                break;
            case 4:
                fill(0xFF2BB3A6, 0xFF0E6B72, 70, 100); c.drawOval(10, 70, 90, 140, p);
                fill(0xFF45D0BF, 0xFF158388, 12, 92); c.drawPath(shape(50, 10, 82, 12, 82, 48, 82, 74, 72, 92, 50, 104, 28, 92, 18, 74, 18, 48, 18, 12, 50, 10), p);
                fill(0xFF0E6B72); c.drawOval(26, 25, 74, 79, p);
                fill(0xFFFFD9B8, 0xFFF0B184, 28, 76); c.drawOval(28.5f, 27, 71.5f, 76, p);
                line(0x66FFFFFF, 1.8f); c.drawArc(22, 15, 70, 80, 185, 70, false, p);
                line(0xFF0C5C63, 1.9f); c.drawPath(open(30, 74, 44, 88, 68, 84), p); c.drawPath(open(27, 82, 42, 97, 62, 95), p);
                fill(0xFFFFD66B); c.drawCircle(68.5f, 80, 3, p);
                line(0xFF4A2B22, 2.1f); c.drawArc(34, 41, 45, 48, 205, 125, false, p); c.drawArc(55, 41, 66, 48, 210, 125, false, p);
                eyes(c, 51.5f, 10.5f, 0xFF35201B);
                line(0xFF35201B, 1.7f); c.drawLine(36.8f, 49.4f, 34.2f, 47.6f, p); c.drawLine(63.2f, 49.4f, 65.8f, 47.6f, p);
                smile(c, 60, 8, 0xFFC4384F);
                blush(c, 60, 15.5f);
                break;
            default:
                fill(0xFF23262F, 0xFF0C0D12, 78, 100); c.drawOval(18, 78, 82, 136, p);
                fill(0xFF2B2E38, 0xFF0F1015, 14, 40); c.drawCircle(25, 28, 13, p); c.drawCircle(75, 28, 13, p);
                fill(0xFFFFFFFF, 0xFFD3DAE6, 20, 86); c.drawOval(15, 20, 85, 84, p);
                fill(0xFF1B1D25); c.drawPath(shape(20, 44, 35, 39, 49, 44, 50, 46.5f, 51, 44, 65, 39, 80, 44, 81, 61, 66, 61, 54, 61, 51.5f, 50, 50, 48, 48.5f, 50, 46, 61, 34, 61, 19, 61, 20, 44), p);
                p.setShader(new LinearGradient(20, 42, 80, 62, new int[]{0xFF5EE7FF, 0xFF7B5CFF, 0xFFFF6FB1}, null, Shader.TileMode.CLAMP));
                c.drawRoundRect(24, 44.5f, 45, 57.5f, 6, 6, p); c.drawRoundRect(55, 44.5f, 76, 57.5f, 6, 6, p);
                line(0xCCFFFFFF, 2); c.drawLine(28, 53, 33, 47.5f, p); c.drawLine(59, 53, 64, 47.5f, p);
                fill(0xFF1B1D25); c.drawOval(45, 62, 55, 68.5f, p);
                line(0xFF1B1D25, 2.2f); c.drawArc(42, 65, 50, 74, 5, 165, false, p); c.drawArc(50, 65, 58, 74, 10, 165, false, p);
                blush(c, 69, 21);
        }
    }

    private static Path open(float x, float y, float a, float b, float d, float e) { Path s = new Path(); s.moveTo(x, y); s.quadTo(a, b, d, e); return s; }

    @Override protected void onDraw(Canvas c) {
        float m = getWidth() / 2f, r = m - 3.5f * u;
        Path clip = new Path();
        clip.addCircle(m, m, r, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.translate(m - r, m - r);
        c.scale(r / 50, r / 50);
        picture(c);
        c.restore();
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(isFocused() ? 2.4f * u : 1.2f * u);
        p.setColor(isFocused() ? 0xFFFFFFFF : 0x80FFFFFF);
        c.drawCircle(m, m, isFocused() ? m - 1.3f * u : r, p);
    }

    @Override protected void onFocusChanged(boolean f, int d, android.graphics.Rect r) {
        super.onFocusChanged(f, d, r);
        Spring.to(this, Spring.SCALE, f ? 1.16f : 1, .38f, .65f);
        invalidate();
    }
}
