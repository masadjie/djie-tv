package com.kaca.launcher;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

/** Baris kartu yang bergeser sendiri supaya kartu terpilih tetap nyaman dilihat. */
final class Row extends HorizontalScrollView {
    final LinearLayout line;

    Row(Context c, int padH, int padV) {
        super(c);
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setClipToPadding(false);
        setFocusable(false);
        line = new LinearLayout(c);
        line.setPadding(padH, padV, padH, padV);
        line.setClipChildren(false);
        line.setClipToPadding(false);
        addView(line);
    }

    /** Kartu tidak boleh lewat di atas bilah samping, tapi boleh membesar ke atas dan bawah. */
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        setClipBounds(new Rect(0, -h, w, 2 * h));
    }

    void reveal(View v) {
        int max = Math.max(0, line.getWidth() - getWidth());
        int x = Math.max(0, Math.min(max, v.getLeft() - (getWidth() - v.getWidth()) / 2));
        Spring.to(this, Spring.SCROLL, x, .5f, 1f);
        // Tetangga menyingkir sedikit supaya kartu terpilih punya ruang.
        int at = line.indexOfChild(v);
        for (int i = Math.max(0, at - 5); i < Math.min(line.getChildCount(), at + 6); i++) {
            int d = i - at;
            Spring.to(line.getChildAt(i), Spring.X, d == 0 ? 0 : Math.signum(d) * v.getWidth() * .05f / Math.abs(d), .45f, .75f);
        }
    }

    void relax() { for (int i = 0; i < line.getChildCount(); i++) Spring.to(line.getChildAt(i), Spring.X, 0, .45f, .9f); }

    @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) { return 0; }
}
