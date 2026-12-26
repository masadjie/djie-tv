package com.kaca.launcher;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.os.SystemClock;
import android.util.Log;
import android.view.TextureView;

/** Panggung 3D: menjalankan gambar masjid di jalur sendiri supaya menu tetap lancar. */
final class Stage extends TextureView implements TextureView.SurfaceTextureListener {
    private final boolean full;
    private boolean wide;
    private final java.util.function.Consumer<Boolean> ready;
    private Loop loop;
    private volatile boolean awake;
    private volatile int mood = Sky.MALAM * 10;

    /** ready dipanggil sekali: true saat gambar pertama siap, false bila GPU menolak. */
    Stage(Context c, boolean full, float radius, java.util.function.Consumer<Boolean> ready) {
        super(c);
        this.full = full; this.ready = ready;
        setOpaque(true);
        if (radius > 0) {
            setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(android.view.View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius); }
            });
            setClipToOutline(true);
        }
        setSurfaceTextureListener(this);
    }

    /** Dipakai mode cozy: satu layar penuh, tetapi hanya menggambar saat diminta. */
    Stage wide() { wide = true; return this; }

    void setMood(int view, int weather, int period, int gloom) { mood = view * 1000 + weather * 100 + period * 10 + gloom; }

    /** Panggung kecil di panel hanya menggambar saat diminta, seirama dengan gerakan lain. */
    void beat() {
        Loop l = loop;
        if (l != null && awake) synchronized (l) { l.due = true; l.notifyAll(); }
    }

    void setAwake(boolean on) {
        awake = on;
        Loop l = loop;
        if (l != null) synchronized (l) { l.notifyAll(); }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
        // Layar adzan penuh digambar tiga perempat ukuran; panel kecil digambar utuh supaya tajam.
        if (full || wide) { w = w * 3 / 4; h = h * 3 / 4; }
        s.setDefaultBufferSize(w, h);
        loop = new Loop(s, w, h); loop.start();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
        Loop l = loop;
        loop = null;
        if (l != null) {
            l.quit = true;
            synchronized (l) { l.notifyAll(); }
            try { l.join(800); } catch (InterruptedException ignored) { }
        }
        return true;
    }

    private final class Loop extends Thread {
        private final SurfaceTexture target;
        private final int w, h;
        volatile boolean quit, due;
        private EGLDisplay d = EGL14.EGL_NO_DISPLAY;
        private EGLContext c = EGL14.EGL_NO_CONTEXT;
        private EGLSurface s = EGL14.EGL_NO_SURFACE;

        Loop(SurfaceTexture t, int w, int h) { super("Panggung"); target = t; this.w = w; this.h = h; }

        @Override public void run() {
            boolean told = false;
            // GPU TV kadang memutus gambar saat memori sempit: panggung dibangun lagi, bukan dibiarkan rusak.
            for (int again = 0; !quit && again < 20; again++) {
                told = play(told);
                if (quit || !told) return;
                SystemClock.sleep(600);
            }
        }

        private boolean play(boolean told) {
            try {
                open();
                Diorama m = new Diorama(full, wide);
                m.init(w, h);
                long next = SystemClock.uptimeMillis(), last = next;
                float t = 0;
                int shown = -1;
                while (!quit) {
                    if (!awake && told) {
                        synchronized (this) { while (!awake && !quit) wait(); }
                        next = last = SystemClock.uptimeMillis();
                        continue;
                    }
                    if (shown != mood) { shown = mood; m.setMood(shown / 1000, shown / 100 % 10, shown / 10 % 10, shown % 10); }
                    m.draw(t);
                    if (!EGL14.eglSwapBuffers(d, s)) break;
                    if (!told) { told = true; if (ready != null) post(() -> ready.accept(true)); }
                    long now = SystemClock.uptimeMillis();
                    next = Math.max(now, next + 16);
                    if (!full) synchronized (this) { while (!due && !quit && awake) wait(); due = false; }
                    else if (next > now) Thread.sleep(next - now);
                    now = SystemClock.uptimeMillis();
                    t += Math.min(120, now - last) / 1000f;
                    last = now;
                }
            } catch (InterruptedException ignored) {
            } catch (RuntimeException e) {
                Log.w("Serambi", "Panggung 3D tidak bisa dibuka", e);
                if (!told && ready != null) post(() -> ready.accept(false));
            } finally { close(); }
            return told;
        }

        private void open() {
            d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] v = new int[2], n = new int[1];
            if (!EGL14.eglInitialize(d, v, 0, v, 1)) throw new IllegalStateException("EGL");
            EGLConfig[] cfg = new EGLConfig[1];
            // Tepi halus 4x bila GPU sanggup.
            for (int q : new int[]{424, 416, 16}) {
                int samples = q / 100;
                int[] want = {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                        EGL14.EGL_DEPTH_SIZE, q % 100, EGL14.EGL_SAMPLE_BUFFERS, samples > 0 ? 1 : 0, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE};
                if (EGL14.eglChooseConfig(d, want, 0, cfg, 0, 1, n, 0) && n[0] > 0) break;
            }
            if (n[0] == 0) throw new IllegalStateException("EGL config");
            c = EGL14.eglCreateContext(d, cfg[0], EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            s = EGL14.eglCreateWindowSurface(d, cfg[0], target, new int[]{EGL14.EGL_NONE}, 0);
            if (!EGL14.eglMakeCurrent(d, s, s, c)) throw new IllegalStateException("EGL current");
        }

        private void close() {
            if (d == EGL14.EGL_NO_DISPLAY) return;
            EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (s != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(d, s);
            if (c != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(d, c);
            EGL14.eglReleaseThread();
            d = EGL14.EGL_NO_DISPLAY; c = EGL14.EGL_NO_CONTEXT; s = EGL14.EGL_NO_SURFACE;
        }
    }
}
