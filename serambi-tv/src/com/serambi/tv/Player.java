package com.serambi.tv;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceHolder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Pemutar siaran dengan pemutar bawaan Android; mencoba ulang sekali sebelum menyerah. */
final class Player {
    interface Listener { void opening(); void showing(); void size(int w, int h); void failed();
        /** Stasiun meminta penonton masuk akun dulu. */
        void locked(); }

    private static final long PATIENCE = 22_000;
    private final Context c;
    private final Listener l;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService closer = Executors.newSingleThreadExecutor();
    private final AudioManager am;
    private final AudioFocusRequest focus;
    private final Runnable late = () -> trouble();
    private MediaPlayer p;
    private SurfaceHolder on;
    private String url;
    private int tries, turn;

    Player(Context c, Listener l) {
        this.c = c; this.l = l;
        am = c.getSystemService(AudioManager.class);
        AudioAttributes a = attributes();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(a).setOnAudioFocusChangeListener(this::focused).build();
    }

    private static AudioAttributes attributes() {
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();
    }

    /** Adzan atau aplikasi lain yang bersuara: siaran dibisukan dulu, lalu bersuara lagi. */
    private void focused(int f) {
        if (p == null) return;
        float v = f == AudioManager.AUDIOFOCUS_GAIN ? 1 : 0;
        try { p.setVolume(v, v); } catch (IllegalStateException e) { /* sedang ditutup */ }
    }

    void surface(SurfaceHolder h) {
        on = h;
        if (h == null) stop(); else if (url != null) open();
    }

    void play(String u) { url = u; tries = 0; if (on != null) open(); }

    private void open() {
        close();
        l.opening();
        am.requestAudioFocus(focus);
        ui.postDelayed(late, PATIENCE);
        // Dekoder TV terbatas: yang lama harus benar-benar lepas sebelum yang baru dibuka.
        int mine = ++turn;
        closer.execute(() -> ui.post(() -> { if (mine == turn && on != null) begin(); }));
    }

    private void begin() {
        MediaPlayer m = new MediaPlayer();
        p = m;
        m.setAudioAttributes(attributes());
        m.setDisplay(on);
        m.setOnPreparedListener(x -> { if (x == p) x.start(); });
        m.setOnVideoSizeChangedListener((x, w, h) -> { if (x == p && w > 0) l.size(w, h); });
        m.setOnInfoListener((x, what, extra) -> {
            if (x != p) return false;
            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) { ui.removeCallbacks(late); l.showing(); }
            if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) { ui.removeCallbacks(late); ui.postDelayed(late, PATIENCE); }
            if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) { ui.removeCallbacks(late); l.showing(); }
            return false;
        });
        m.setOnErrorListener((x, a, b) -> { android.util.Log.w("SerambiTV", "galat " + a + " " + b + " " + url); if (x == p) trouble(); return true; });
        m.setOnCompletionListener(x -> { if (x == p) trouble(); });
        try { m.setDataSource(c, Uri.parse(url)); m.prepareAsync(); } catch (java.io.IOException | RuntimeException e) { trouble(); }
    }

    private void trouble() {
        if (tries++ < 1) { open(); return; }
        close();
        l.failed();
    }

    /** Menutup pemutar bisa lama bila jaringan macet, jadi tidak dilakukan di layar utama. */
    private void close() {
        ui.removeCallbacks(late);
        turn++;
        MediaPlayer old = p;
        p = null;
        if (old != null) { old.setDisplay(null); closer.execute(old::release); }
    }

    void clear() { url = null; stop(); }

    void stop() { close(); am.abandonAudioFocusRequest(focus); }
}
