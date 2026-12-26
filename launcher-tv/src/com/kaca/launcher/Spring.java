package com.kaca.launcher;

import android.view.Choreographer;
import android.view.View;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Gerak pegas. Bila tujuan berubah di tengah jalan, kecepatannya diteruskan sehingga
 * gerakan tidak pernah tersentak walau tombol remote ditekan cepat.
 */
final class Spring {
    static final int SCALE = 0, X = 1, Y = 2, Z = 3, TILT_Y = 4, TILT_X = 5, ALPHA = 6, SCROLL = 7;
    private static final Map<View, Spring[]> ALL = new WeakHashMap<>();
    private static final ArrayList<Spring> LIVE = new ArrayList<>();
    private static long last;
    private static final Choreographer.FrameCallback TICK = Spring::tick;

    private final View v;
    private final int prop;
    private float x, speed, target, omega, damping;
    private boolean live;

    private Spring(View v, int prop) { this.v = v; this.prop = prop; }

    private static Spring of(View v, int prop) {
        Spring[] s = ALL.get(v);
        if (s == null) ALL.put(v, s = new Spring[8]);
        if (s[prop] == null) s[prop] = new Spring(v, prop);
        return s[prop];
    }

    /** response: lamanya satu ayunan dalam detik. damping: 1 = tanpa pantulan. */
    static void to(View v, int prop, float target, float response, float damping) {
        Spring s = of(v, prop);
        if (!s.live) { s.x = s.read(); s.speed = 0; }
        s.target = target;
        s.omega = (float) (2 * Math.PI / response);
        s.damping = damping;
        if (!s.live) {
            if (Math.abs(s.x - target) < s.eps()) { s.write(target); return; }
            s.live = true;
            if (LIVE.isEmpty()) { last = 0; Choreographer.getInstance().postFrameCallback(TICK); }
            LIVE.add(s);
        }
    }

    static void from(View v, int prop, float start, float target, float response, float damping) {
        set(v, prop, start);
        to(v, prop, target, response, damping);
    }

    static void set(View v, int prop, float value) {
        Spring s = of(v, prop);
        s.x = value; s.speed = 0; s.target = value;
        s.write(value);
    }

    private static void tick(long now) {
        float dt = last == 0 ? 1 / 60f : Math.min(.05f, (now - last) / 1e9f);
        last = now;
        for (int i = LIVE.size() - 1; i >= 0; i--) if (!LIVE.get(i).step(dt)) LIVE.remove(i).live = false;
        if (!LIVE.isEmpty()) Choreographer.getInstance().postFrameCallback(TICK);
    }

    private boolean step(float dt) {
        int n = Math.max(1, (int) Math.ceil(dt / .006f));
        float h = dt / n;
        for (int i = 0; i < n; i++) {
            speed += (-2 * damping * omega * speed - omega * omega * (x - target)) * h;
            x += speed * h;
        }
        float e = eps();
        if (Math.abs(x - target) < e && Math.abs(speed) < e * 20) { x = target; write(x); return false; }
        write(x);
        return true;
    }

    private float eps() { return prop == SCALE || prop == ALPHA ? .001f : prop == TILT_X || prop == TILT_Y ? .03f : .3f; }

    private float read() {
        switch (prop) {
            case SCALE: return v.getScaleX();
            case X: return v.getTranslationX();
            case Y: return v.getTranslationY();
            case Z: return v.getTranslationZ();
            case TILT_Y: return v.getRotationY();
            case TILT_X: return v.getRotationX();
            case ALPHA: return v.getAlpha();
            default: return v.getScrollX();
        }
    }

    private void write(float a) {
        switch (prop) {
            case SCALE: v.setScaleX(a); v.setScaleY(a); break;
            case X: v.setTranslationX(a); break;
            case Y: v.setTranslationY(a); break;
            case Z: v.setTranslationZ(a); break;
            case TILT_Y: v.setRotationY(a); break;
            case TILT_X: v.setRotationX(a); break;
            case ALPHA: v.setAlpha(Math.max(0, Math.min(1, a))); break;
            default: v.scrollTo(Math.round(a), 0);
        }
    }
}
