package com.serambi.tv;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Daftar saluran yang sedang siaran, dibaca Beranda Djie TV. Hanya bisa dibaca, isinya nama saluran dan logo. */
public final class Lineup extends ContentProvider {
    static final Uri HERE = Uri.parse("content://com.serambi.tv.saluran");
    private static final String[] COLS = {"nama", "ket", "kategori", "anak", "gambar", "tujuan"};
    /** Urutan bergiliran supaya saluran umum dan anak tercampur. */
    private static final String[] TURN = {"Nasional", "Anak", "Nasional", "Dunia", "Nasional", "Anak", "Islami"};
    private static final int LOOK = 44, SHOW = 28;
    private static final long FRESH = 30 * 60_000L, HOUR = 3600_000L;
    private final AtomicBoolean busy = new AtomicBoolean();

    @Override public boolean onCreate() { return true; }

    private static SharedPreferences notes(Context c) { return c.getSharedPreferences("aktif", Context.MODE_PRIVATE); }

    /** Hasil menonton sungguhan: saluran yang gagal atau terkunci tidak ditawarkan dulu di Beranda. */
    static void result(Context c, Channel ch, long hide) {
        SharedPreferences p = notes(c);
        String k = "tunda " + ch.name;
        if (hide == 0 && !p.contains(k)) return;
        if (hide == 0) p.edit().remove(k).apply(); else p.edit().putLong(k, System.currentTimeMillis() + hide).apply();
        c.getContentResolver().notifyChange(HERE, null);
    }

    private static List<Channel> mixed(Context c) {
        List<Channel> left = Channel.load(c), out = new ArrayList<>();
        for (int i = 0, miss = 0; out.size() < LOOK && miss < TURN.length; i++) {
            Channel hit = null;
            for (Channel x : left) if (x.group.equals(TURN[i % TURN.length])) { hit = x; break; }
            if (hit == null) { miss++; continue; }
            miss = 0;
            left.remove(hit);
            out.add(hit);
        }
        return out;
    }

    @Override public Cursor query(Uri u, String[] a, String s, String[] b, String o) {
        Context c = getContext();
        SharedPreferences p = notes(c);
        long now = System.currentTimeMillis(), age = now - p.getLong("dicek", 0);
        if (age < 0 || age > FRESH) check(c);
        MatrixCursor m = new MatrixCursor(COLS);
        // Hasil yang terlalu lama tidak dipakai: lebih baik kosong sebentar daripada menawarkan siaran mati.
        if (age < 0 || age > 6 * HOUR) return m;
        for (Channel x : mixed(c)) {
            if (m.getCount() >= SHOW) break;
            if (!p.getBoolean("hidup " + x.name, false) || p.getLong("tunda " + x.name, 0) > now) continue;
            Intent i = new Intent(Intent.ACTION_MAIN).setClass(c, Main.class).putExtra("saluran", x.name);
            m.addRow(new Object[]{x.name, x.note, x.group, x.in("Anak") ? 1 : 0, HERE + "/" + x.logo() + ".png", i.toUri(Intent.URI_INTENT_SCHEME)});
        }
        return m;
    }

    private void check(Context c) {
        if (!busy.compareAndSet(false, true)) return;
        new Thread(() -> {
            ExecutorService pool = Executors.newFixedThreadPool(4);
            try {
                List<Channel> l = mixed(c);
                boolean[] ok = new boolean[l.size()];
                CountDownLatch done = new CountDownLatch(l.size());
                for (int i = 0; i < ok.length; i++) {
                    int n = i;
                    pool.execute(() -> { try { ok[n] = alive(l.get(n).url); } finally { done.countDown(); } });
                }
                done.await();
                SharedPreferences.Editor e = notes(c).edit();
                int n = 0;
                for (int i = 0; i < ok.length; i++) { e.putBoolean("hidup " + l.get(i).name, ok[i]); if (ok[i]) n++; }
                e.putLong("dicek", System.currentTimeMillis()).commit();
                android.util.Log.i("SerambiTV", "sedang siaran " + n + " dari " + ok.length);
                c.getContentResolver().notifyChange(HERE, null);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally { pool.shutdown(); busy.set(false); }
        }, "cek saluran").start();
    }

    /** Siaran langsung: daftar putarnya terbuka. YouTube: kanalnya sedang siaran. Situs stasiun: halamannya terbuka. */
    private static boolean alive(String url) {
        try {
            if (url.startsWith("youtube:")) return find("https://www.youtube.com/channel/" + url.substring(8) + "/live", "rel=\"canonical\" href=\"https://www.youtube.com/watch?v=", 1500 << 10);
            if (url.startsWith("web:")) return find(url.substring(4), "<", 1 << 10);
            return find(url, "#EXTM3U", 1 << 10);
        } catch (IOException | RuntimeException e) { return false; }
    }

    private static boolean find(String url, String word, int max) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(6000);
        h.setReadTimeout(8000);
        try {
            if (h.getResponseCode() != 200) return false;
            byte[] b = new byte[16384];
            String tail = "";
            try (InputStream in = h.getInputStream()) {
                for (int n, all = 0; all < max && (n = in.read(b)) > 0; all += n) {
                    String s = tail + new String(b, 0, n, "ISO-8859-1");
                    if (s.contains(word)) return true;
                    tail = s.substring(Math.max(0, s.length() - word.length()));
                }
            }
            return false;
        } finally { h.disconnect(); }
    }

    // ---------------------------------------------------------------- sampul

    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        String n = u.getLastPathSegment();
        if (!"r".equals(mode) || n == null) throw new FileNotFoundException();
        // Hanya nama logo dari daftar yang dilayani, jadi tidak ada jalan ke berkas lain.
        for (Channel x : Channel.load(getContext())) if (n.equals(x.logo() + ".png")) {
            // "besar" untuk sampul satu layar: logonya di kanan supaya tidak tertutup judul.
            boolean big = "besar".equals(u.getQuery());
            File f = new File(getContext().getCacheDir(), (big ? "b2_" : "s2_") + n);
            synchronized (this) {
                if (f.length() == 0) try (FileOutputStream o = new FileOutputStream(f)) { o.write(cover(x, big)); } catch (IOException e) { f.delete(); throw new FileNotFoundException(e.getMessage()); }
            }
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        throw new FileNotFoundException();
    }

    /** Warna khas stasiun dengan logonya di atas pelat terang, bersudut 16:9 seperti sampul film. */
    private byte[] cover(Channel x, boolean big) {
        int w = big ? 960 : 640, h = big ? 540 : 360;
        float cx = big ? 664 : 320, cy = big ? 246 : 180, z = big ? .74f : 1;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new LinearGradient(0, 0, w, h, Card.shade(x.color, .95f), Card.shade(x.color, .28f), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        p.setColor(0x14FFFFFF);
        c.drawCircle(w * .9f, h * .06f, 210, p);
        c.drawCircle(w * .06f, h * 1.04f, 150, p);
        int id = getContext().getResources().getIdentifier(x.logo(), "drawable", getContext().getPackageName());
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        Bitmap logo = id == 0 ? null : BitmapFactory.decodeResource(getContext().getResources(), id, o);
        if (logo != null) {
            if (!Card.DARK.contains(x.logo())) {
                p.setColor(0xFFF7F7FA);
                c.drawRoundRect(new RectF(cx - 190 * z, cy - 106 * z, cx + 190 * z, cy + 106 * z), 44 * z, 44 * z, p);
            }
            float k = Math.min(300f / logo.getWidth(), 150f / logo.getHeight()) * z, a = logo.getWidth() * k / 2, v = logo.getHeight() * k / 2;
            c.drawBitmap(logo, null, new RectF(cx - a, cy - v, cx + a, cy + v), p);
        } else {
            p.setColor(0xFFFFFFFF);
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(76);
            p.setTextSize(Math.min(76, 76 * 520 / p.measureText(x.name)) * z);
            c.drawText(x.name, cx, cy + p.getTextSize() * .35f, p);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        return out.toByteArray();
    }

    @Override public String getType(Uri u) { return u.getLastPathSegment() == null ? "vnd.android.cursor.dir/vnd.serambi.saluran" : "image/png"; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
}
