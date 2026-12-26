package com.kaca.launcher;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

/** Menjadwalkan adzan berikutnya. Setiap kali satu adzan lewat, yang berikutnya dipasang. */
public final class Adzan extends BroadcastReceiver {
    private static final String RING = "com.kaca.launcher.ADZAN";

    @Override public void onReceive(Context c, Intent i) {
        if (RING.equals(i.getAction())) {
            int p = i.getIntExtra("shalat", -1);
            long at = i.getLongExtra("jam", 0);
            // TV yang sedang mati atau alarm yang terlambat jauh tidak membunyikan adzan.
            boolean on = c.getSystemService(PowerManager.class).isInteractive();
            if (p >= 0 && on && Math.abs(System.currentTimeMillis() - at) < 5 * 60_000L) {
                Store s = new Store(c);
                if (s.sound() != Store.MUTE && s.rings(p)) AdzanService.play(c, p);
            }
        }
        schedule(c);
    }

    static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        Intent i = new Intent(RING).setClass(c, Adzan.class);
        City city = new Store(c).place();
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        if (city == null) { am.cancel(PendingIntent.getBroadcast(c, 1, i, flags)); return; }
        long[] n = next(city, System.currentTimeMillis() + 1000);
        i.putExtra("shalat", (int) n[0]).putExtra("jam", n[1]);
        PendingIntent p = PendingIntent.getBroadcast(c, 1, i, flags);
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n[1], p); }
        catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n[1], p); }
    }

    /** {shalat, waktu} berikutnya setelah saat tertentu; Terbit dilewati. */
    static long[] next(City c, long now) {
        for (int d = 0; d < 2; d++) {
            long[] t = Prayer.times(c, now + d * 86400_000L);
            for (int i = 0; i < 6; i++) if (i != Prayer.TERBIT && t[i] > now) return new long[]{i, t[i]};
        }
        throw new IllegalStateException();
    }
}
