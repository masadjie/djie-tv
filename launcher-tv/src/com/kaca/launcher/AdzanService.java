package com.kaca.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import java.io.IOException;

/** Memutar adzan. Video yang sedang diputar dijeda, dan tombol jeda di remote menghentikan adzan. */
public final class AdzanService extends Service {
    /** Shalat yang sedang dikumandangkan, atau -1. Dibaca launcher di utas utama. */
    static int playing = -1;
    static Runnable listener;

    private MediaPlayer player;
    private MediaSession session;
    private AudioManager audio;
    private AudioFocusRequest focus;

    static void play(Context c, int prayer) { c.startForegroundService(new Intent(c, AdzanService.class).putExtra("shalat", prayer)); }
    static void stop(Context c) { c.stopService(new Intent(c, AdzanService.class)); }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        int p = i == null ? 0 : Math.max(0, i.getIntExtra("shalat", 0));
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("adzan", "Adzan", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "adzan").setSmallIcon(R.drawable.ic_shalat)
                .setContentTitle(T.s("Waktunya ") + Prayer.name(p)).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(1, n);
        release();
        AudioAttributes a = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        audio = getSystemService(AudioManager.class);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(a)
                .setOnAudioFocusChangeListener(f -> { if (f == AudioManager.AUDIOFOCUS_LOSS || f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) stopSelf(); }).build();
        audio.requestAudioFocus(focus);
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(a);
            player.setDataSource(this, Uri.parse("android.resource://" + getPackageName() + "/" + sound(this)));
            player.setOnCompletionListener(m -> stopSelf());
            player.setOnErrorListener((m, w, x) -> { stopSelf(); return true; });
            player.prepare();
            player.start();
        } catch (IOException | RuntimeException e) { stopSelf(); return START_NOT_STICKY; }
        session = new MediaSession(this, "adzan");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPause() { stopSelf(); }
            @Override public void onStop() { stopSelf(); }
        });
        session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP)
                .setState(PlaybackState.STATE_PLAYING, 0, 1).build());
        session.setActive(true);
        playing = p;
        if (listener != null) listener.run();
        return START_NOT_STICKY;
    }

    /** Rekaman adzan bila ada dan dipilih; selain itu nada lembut. */
    private static int sound(Context c) {
        int id = hasAdzan(c);
        return id != 0 && new Store(c).sound() == Store.ADZAN ? id : R.raw.nada;
    }

    static int hasAdzan(Context c) { return c.getResources().getIdentifier("adzan", "raw", c.getPackageName()); }

    private void release() {
        if (player != null) { player.release(); player = null; }
        if (session != null) { session.release(); session = null; }
        if (focus != null) { audio.abandonAudioFocusRequest(focus); focus = null; }
    }

    @Override public void onDestroy() {
        release();
        playing = -1;
        if (listener != null) listener.run();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
