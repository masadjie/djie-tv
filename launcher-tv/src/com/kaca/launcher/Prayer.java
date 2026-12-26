package com.kaca.launcher;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

/**
 * Waktu shalat dihitung dari posisi matahari, tanpa internet.
 * Ukuran Kemenag RI: Subuh 20 derajat, Isya 18 derajat, Ashar Syafi'i, ditambah ihtiyat.
 */
final class Prayer {
    static final int SUBUH = 0, TERBIT = 1, DZUHUR = 2, ASHAR = 3, MAGHRIB = 4, ISYA = 5;
    private static final String[] NAMES = {"Subuh", "Terbit", "Dzuhur", "Ashar", "Maghrib", "Isya"};
    static String name(int i) { return T.s(NAMES[i]); }

    /** Enam waktu dalam milidetik epoch, untuk hari yang memuat saat tertentu di kota itu. */
    static long[] times(City c, long when) {
        Calendar local = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        local.setTimeInMillis(when + c.zone * 3600_000L);
        local.set(Calendar.HOUR_OF_DAY, 0);
        local.set(Calendar.MINUTE, 0);
        local.set(Calendar.SECOND, 0);
        local.set(Calendar.MILLISECOND, 0);
        long midnight = local.getTimeInMillis() - c.zone * 3600_000L;
        double jd = local.getTimeInMillis() / 86400000.0 + 2440587.5 - c.lng / 360;
        double[] h = {
                angle(c, jd, 20, 5, -1), angle(c, jd, .8333, 6, -1), noon(jd, 12),
                asr(c, jd), angle(c, jd, .8333, 18, 1), angle(c, jd, 18, 19, 1)};
        long[] out = new long[6];
        for (int i = 0; i < 6; i++) {
            double min = (h[i] + c.zone - c.lng / 15) * 60;
            // Ihtiyat: terbit dimajukan, waktu shalat dimundurkan, supaya aman.
            min = i == TERBIT ? Math.floor(min) - 3 : Math.ceil(min) + (i == DZUHUR || i == MAGHRIB ? 3 : 2);
            out[i] = midnight + (long) min * 60_000L;
        }
        return out;
    }

    /** Deklinasi matahari (derajat) dan perata waktu (jam). */
    private static double[] sun(double jd) {
        double d = jd - 2451545.0;
        double g = Math.toRadians(357.529 + .98560028 * d), q = 280.459 + .98564736 * d;
        double l = Math.toRadians(q + 1.915 * Math.sin(g) + .020 * Math.sin(2 * g)), e = Math.toRadians(23.439 - .00000036 * d);
        double ra = Math.toDegrees(Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l))) / 15;
        double eq = q / 15 - ra;
        eq -= 24 * Math.round(eq / 24);
        return new double[]{Math.toDegrees(Math.asin(Math.sin(e) * Math.sin(l))), eq};
    }

    private static double noon(double jd, double at) { return 12 - sun(jd + at / 24)[1]; }

    private static double angle(City c, double jd, double angle, double at, int side) {
        for (int i = 0; i < 2; i++) {
            double dec = Math.toRadians(sun(jd + at / 24)[0]), lat = Math.toRadians(c.lat);
            double t = Math.toDegrees(Math.acos((-Math.sin(Math.toRadians(angle)) - Math.sin(dec) * Math.sin(lat)) / (Math.cos(dec) * Math.cos(lat)))) / 15;
            at = noon(jd, at) + side * t;
        }
        return at;
    }

    private static double asr(City c, double jd) {
        double dec = sun(jd + 15.0 / 24)[0];
        double a = -Math.toDegrees(Math.atan(1 / (1 + Math.tan(Math.toRadians(Math.abs(c.lat - dec))))));
        return angle(c, jd, a, 15, 1);
    }
}
