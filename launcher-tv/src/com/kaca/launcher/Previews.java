package com.kaca.launcher;

import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Membaca rekomendasi yang dititipkan aplikasi lain di TV (jalur resmi Android TV). */
final class Previews {
    static final String PERMISSION = "android.permission.READ_TV_LISTINGS";
    static final Uri ROOT = Uri.parse("content://android.media.tv");
    private static final Uri CHANNELS = Uri.withAppendedPath(ROOT, "channel");
    private static final Uri PROGRAMS = Uri.withAppendedPath(ROOT, "preview_program");
    private static final Uri NEXT = Uri.withAppendedPath(ROOT, "watch_next_program");
    private static final int MAX = 15;

    static List<Shelf> load(Context c) {
        List<Shelf> out = new ArrayList<>();
        if (c.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) return out;
        Shelf next = new Shelf(T.s("Lanjutkan menonton"));
        try (Cursor q = c.getContentResolver().query(NEXT, null, null, null, null)) {
            while (q != null && q.moveToNext() && next.films.size() < MAX) add(c, next, q);
        } catch (RuntimeException ignored) { }
        if (!next.films.isEmpty()) out.add(next);

        Map<Long, Shelf> shelves = new LinkedHashMap<>();
        try (Cursor q = c.getContentResolver().query(CHANNELS, null, null, null, null)) {
            while (q != null && q.moveToNext()) {
                if (!"TYPE_PREVIEW".equals(text(q, "type"))) continue;
                // Rak titipan pabrikan TV isinya promosi, bukan tontonan.
                if (text(q, "package_name").startsWith("com.tcl.")) continue;
                String app = label(c, text(q, "package_name")), name = text(q, "display_name");
                shelves.put(number(q, "_id"), new Shelf(name.isEmpty() || name.equalsIgnoreCase(app) ? app : app + "  ·  " + name));
            }
        } catch (RuntimeException ignored) { }
        try (Cursor q = c.getContentResolver().query(PROGRAMS, null, null, null, null)) {
            while (q != null && q.moveToNext()) {
                Shelf s = shelves.get(number(q, "channel_id"));
                if (s != null && s.films.size() < MAX) add(c, s, q);
            }
        } catch (RuntimeException ignored) { }
        for (Shelf s : shelves.values()) if (!s.films.isEmpty()) out.add(s);
        return out;
    }

    static final Uri LIVE = Uri.parse("content://com.serambi.tv.saluran");

    /** Saluran Djie TV Online yang sedang siaran; kosong bila aplikasinya tidak terpasang. */
    static List<Film> live(Context c) {
        List<Film> out = new ArrayList<>();
        try (Cursor q = c.getContentResolver().query(LIVE, null, null, null, null)) {
            while (q != null && q.moveToNext()) {
                Film f = new Film();
                f.live = true;
                f.title = text(q, "nama");
                f.summary = text(q, "ket");
                f.genre = text(q, "kategori");
                f.kid = number(q, "anak") == 1;
                f.image = text(q, "gambar");
                f.ratio = 16 / 9f;
                f.pkg = LIVE.getAuthority().replace(".saluran", "");
                f.app = label(c, f.pkg);
                f.intent = text(q, "tujuan");
                out.add(f);
            }
        } catch (RuntimeException ignored) { }
        return out;
    }

    private static void add(Context c, Shelf s, Cursor q) {
        Film f = new Film();
        f.title = text(q, "title");
        String episode = text(q, "episode_title");
        f.image = text(q, "poster_art_uri");
        long shape = number(q, "poster_art_aspect_ratio");
        if (f.image.isEmpty()) { f.image = text(q, "thumbnail_uri"); shape = number(q, "poster_thumbnail_aspect_ratio"); }
        if (f.title.isEmpty() || f.image.isEmpty()) return;
        f.ratio = shape == 4 || shape == 5 ? 2 / 3f : shape == 3 ? 1f : shape == 2 ? 4 / 3f : shape == 1 ? 1.5f : 16 / 9f;
        f.pkg = text(q, "package_name");
        f.app = label(c, f.pkg);
        f.intent = text(q, "intent_uri");
        f.genre = text(q, "genre");
        String date = text(q, "release_date");
        f.year = date.length() >= 4 ? date.substring(0, 4) : "";
        f.summary = (episode.isEmpty() ? "" : episode + ". ") + text(q, "short_description");
        long total = number(q, "duration_millis"), at = number(q, "last_playback_position_millis");
        if (total > 0 && at > 0) f.progress = Math.min(1, at / (float) total);
        s.films.add(f);
    }

    private static String text(Cursor q, String col) {
        int i = q.getColumnIndex(col);
        String s = i < 0 ? null : q.getString(i);
        return s == null ? "" : s.trim();
    }

    private static long number(Cursor q, String col) {
        int i = q.getColumnIndex(col);
        return i < 0 || q.isNull(i) ? 0 : q.getLong(i);
    }

    private static String label(Context c, String pkg) {
        try { return String.valueOf(c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0))); }
        catch (PackageManager.NameNotFoundException e) { return pkg; }
    }
}
