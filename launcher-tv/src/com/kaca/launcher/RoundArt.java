package com.kaca.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Gambar aplikasi bersudut bulat untuk panel besar. */
final class RoundArt extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Bitmap b;
    private final float radius;

    RoundArt(Bitmap b, float radius) {
        this.b = b; this.radius = radius;
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1.5f);
        edge.setColor(0x40FFFFFF);
    }

    @Override protected void onBoundsChange(Rect r) {
        BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(r.width() / (float) b.getWidth(), r.height() / (float) b.getHeight());
        s.setLocalMatrix(m);
        p.setShader(s);
    }

    @Override public void draw(Canvas c) {
        Rect r = getBounds();
        c.drawRoundRect(r.left, r.top, r.right, r.bottom, radius, radius, p);
        c.drawRoundRect(r.left + 1, r.top + 1, r.right - 1, r.bottom - 1, radius, radius, edge);
    }

    @Override public void getOutline(Outline o) { o.setRoundRect(getBounds(), radius); o.setAlpha(1); }
    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter f) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
