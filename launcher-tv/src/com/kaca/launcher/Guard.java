package com.kaca.launcher;

import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.Process;
import java.util.Arrays;
import java.util.List;

/** Penjaga mode anak: aplikasi di luar daftar yang dibuka lewat tombol remote langsung ditutup lagi oleh Serambi. */
public final class Guard extends Service {
    /** Bagian sistem yang dipakai aplikasi lain, misalnya dialog izin. */
    private static final List<String> SYSTEM = Arrays.asList("android", "com.android.systemui", "com.google.android.gms", "com.google.android.permissioncontroller", "com.android.permissioncontroller");
    private HandlerThread thread;
    private Handler work;
    private Store store;
    private long from;
    private String front;

    /** Izin "Akses penggunaan" diberikan orang tua di Setelan TV. */
    static boolean granted(Context c) {
        AppOpsManager m = c.getSystemService(AppOpsManager.class);
        return m.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    static void update(Context c, boolean on) {
        Intent i = new Intent(c, Guard.class);
        if (on && granted(c)) c.startForegroundService(i); else c.stopService(i);
    }

    @Override public void onCreate() {
        store = new Store(this);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("anak", T.s("Mode anak"), NotificationManager.IMPORTANCE_LOW));
        startForeground(8, new Notification.Builder(this, "anak").setSmallIcon(R.drawable.ic_cozy).setContentTitle(T.s("Mode anak")).build());
        from = System.currentTimeMillis() - 30 * 60_000L;
        thread = new HandlerThread("penjaga");
        thread.start();
        work = new Handler(thread.getLooper());
        work.post(this::look);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) { return START_STICKY; }

    private void look() {
        if (!store.kids()) { stopSelf(); return; }
        boolean on = getSystemService(PowerManager.class).isInteractive();
        if (on) {
            long now = System.currentTimeMillis();
            UsageEvents e = getSystemService(UsageStatsManager.class).queryEvents(from, now);
            UsageEvents.Event x = new UsageEvents.Event();
            while (e != null && e.getNextEvent(x)) if (x.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) front = x.getPackageName();
            // Sedikit tumpang tindih, karena catatan sistem kadang datang terlambat.
            from = now - 1500;
            if (front != null && !front.equals(getPackageName()) && !SYSTEM.contains(front) && !store.kidAllows(front)) {
                startActivity(new Intent(this, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("ditolak", true));
            }
        }
        work.postDelayed(this::look, on ? 700 : 4000);
    }

    @Override public void onDestroy() {
        work.removeCallbacksAndMessages(null);
        thread.quitSafely();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
