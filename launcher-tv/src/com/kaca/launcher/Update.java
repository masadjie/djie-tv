package com.kaca.launcher;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import org.json.JSONObject;

/**
 * Pembaruan dari halaman rilis resmi di GitHub. Aplikasi hanya memeriksa dan memberi tahu;
 * unduhan dimulai setelah dipilih, dan Android tetap bertanya sebelum memasang.
 */
final class Update {
    private static final String HOME = "https://github.com/masadjie/djie-tv/releases/";
    private static final long EVERY = 6 * 3600_000L, QUIET = 24 * 3600_000L;
    private static final Handler UI = new Handler(Looper.getMainLooper());

    /** Dipanggil bila pemasangan gagal atau dibatalkan. */
    static Runnable failed;
    /** Dipanggil sekali setelah pemasangan yang sedang ditunggu berhasil. */
    static Runnable placed;

    static final class Item {
        String pkg, version, url, sha, news;
        int code;
    }

    private static SharedPreferences store(Context c) { return c.getSharedPreferences("pembaruan", Context.MODE_PRIVATE); }

    /** Pemberitahuan versi ini ditunda sehari. */
    static void later(Context c, List<Item> l) {
        SharedPreferences.Editor e = store(c).edit();
        for (Item i : l) e.putLong("nanti_" + i.pkg + i.code, System.currentTimeMillis());
        e.apply();
    }

    /** now: diminta pengguna, jadi selalu menjawab (null bila tidak tersambung). Selain itu paling sering tiap enam jam dan hanya menjawab bila ada yang baru. */
    static void check(Context x, boolean now, Consumer<List<Item>> done, String... pkgs) {
        Context c = x.getApplicationContext();
        long time = System.currentTimeMillis(), last = store(c).getLong("periksa", 0);
        if (!now && time >= last && time - last < EVERY) return;
        new Thread(() -> {
            List<Item> l = null;
            try {
                JSONObject o = new JSONObject(new String(read(HOME + "latest/download/versi.json"), "UTF-8"));
                store(c).edit().putLong("periksa", time).apply();
                l = new ArrayList<>();
                for (String p : pkgs) {
                    JSONObject j = o.optJSONObject(p);
                    long has = installed(c, p);
                    if (j == null || has < 0 || j.getInt("kode") <= has) continue;
                    Item i = item(p, j);
                    long wait = store(c).getLong("nanti_" + p + i.code, 0);
                    if (now || time < wait || time - wait > QUIET) l.add(i);
                }
            } catch (Exception e) { Log.i("Serambi", "Pembaruan belum bisa diperiksa: " + e); }
            List<Item> r = l;
            if (now || r != null && !r.isEmpty()) UI.post(() -> done.accept(r));
        }, "Pembaruan").start();
    }

    /** Mencari satu aplikasi yang belum terpasang; null bila tidak tersambung. */
    static void find(String pkg, Consumer<Item> done) {
        new Thread(() -> {
            Item i = null;
            try { i = item(pkg, new JSONObject(new String(read(HOME + "latest/download/versi.json"), "UTF-8")).getJSONObject(pkg)); }
            catch (Exception e) { Log.i("Serambi", "Unduhan belum ditemukan: " + e); }
            Item r = i;
            UI.post(() -> done.accept(r));
        }, "Cari unduhan").start();
    }

    /** Unduhan hanya diterima dari halaman rilis resmi. */
    private static Item item(String pkg, JSONObject j) throws org.json.JSONException, IOException {
        if (!j.getString("url").startsWith(HOME + "download/")) throw new IOException("alamat unduhan asing");
        Item i = new Item();
        i.pkg = pkg;
        i.code = j.getInt("kode");
        i.version = j.getString("versi");
        i.url = j.getString("url");
        i.sha = j.getString("sha256");
        i.news = j.optString("baru");
        return i;
    }

    private static long installed(Context c, String p) {
        try { return c.getPackageManager().getPackageInfo(p, 0).getLongVersionCode(); } catch (PackageManager.NameNotFoundException e) { return -1; }
    }

    /** Mengunduh, mencocokkan sidik berkas, lalu menyerahkannya ke pemasang Android. */
    static void install(Context x, Item i, IntConsumer progress, Consumer<Boolean> done) {
        Context c = x.getApplicationContext();
        new Thread(() -> {
            File f = new File(c.getCacheDir(), "pembaruan.apk");
            boolean ok = false;
            try {
                MessageDigest m = MessageDigest.getInstance("SHA-256");
                HttpURLConnection h = open(i.url);
                try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                    byte[] b = new byte[32768];
                    long size = h.getContentLength(), sum = 0;
                    int shown = -1;
                    for (int n; (n = in.read(b)) > 0; ) {
                        out.write(b, 0, n);
                        m.update(b, 0, n);
                        sum += n;
                        if (sum > 80 << 20) throw new IOException("terlalu besar");
                        int q = size > 0 ? (int) (sum * 100 / size) : 0;
                        if (q != shown) { shown = q; UI.post(() -> progress.accept(q)); }
                    }
                } finally { h.disconnect(); }
                StringBuilder s = new StringBuilder();
                for (byte b : m.digest()) s.append(String.format("%02x", b));
                if (!s.toString().equalsIgnoreCase(i.sha)) throw new IOException("sidik berkas tidak cocok");
                PackageInfo p = c.getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
                if (p == null || !p.packageName.equals(i.pkg) || p.getLongVersionCode() != i.code) throw new IOException("isi berkas tidak cocok");
                hand(c, f, i.pkg);
                ok = true;
            } catch (Exception e) { Log.w("Serambi", "Pembaruan gagal", e); } finally { f.delete(); }
            boolean r = ok;
            UI.post(() -> done.accept(r));
        }, "Unduh pembaruan").start();
    }

    private static void hand(Context c, File f, String pkg) throws IOException {
        PackageInstaller q = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(pkg);
        p.setSize(f.length());
        int id = q.createSession(p);
        try (PackageInstaller.Session s = q.openSession(id)) {
            try (OutputStream o = s.openWrite("aplikasi", 0, f.length()); InputStream in = new FileInputStream(f)) {
                byte[] b = new byte[32768];
                for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                s.fsync(o);
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, new Intent(c, Result.class), flags).getIntentSender());
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(15000);
        if (h.getResponseCode() != 200) throw new IOException("kode " + h.getResponseCode());
        return h;
    }

    private static byte[] read(String url) throws IOException {
        HttpURLConnection h = open(url);
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0 && o.size() < 65536; ) o.write(b, 0, n);
            return o.toByteArray();
        } finally { h.disconnect(); }
    }

    /** Jawaban pemasang Android: minta persetujuan di layar, atau kabar gagal. */
    public static final class Result extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (ask != null) c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (s != PackageInstaller.STATUS_SUCCESS) {
                Log.w("Serambi", "Pemasangan: " + s + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
                placed = null;
                if (failed != null) failed.run();
            } else if (placed != null) {
                Runnable r = placed;
                placed = null;
                r.run();
            }
        }
    }
}
