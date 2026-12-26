package com.kaca.launcher;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Panel kaca: isi tembus pandang dengan pinggiran yang menangkap cahaya dari atas. */
final class Glass extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float radius, line;
    private final int top, bottom;

    Glass(float radius, float line, int top, int bottom) {
        this.radius = radius; this.line = line; this.top = top; this.bottom = bottom;
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(line);
    }

    @Override protected void onBoundsChange(Rect b) {
        r.set(b);
        r.inset(line / 2, line / 2);
        fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, bottom, Shader.TileMode.CLAMP));
        edge.setShader(new LinearGradient(b.left, b.top, b.left + b.width() * .35f, b.bottom, 0x73FFFFFF, 0x1AFFFFFF, Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas c) {
        float q = Math.min(radius, r.height() / 2);
        c.drawRoundRect(r, q, q, fill);
        if (line > 0) c.drawRoundRect(r, q, q, edge);
    }

    @Override public void setAlpha(int a) { fill.setAlpha(a); edge.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
