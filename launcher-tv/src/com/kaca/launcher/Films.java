package com.kaca.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Mengambil daftar film dan sampulnya, lalu menyimpannya di TV supaya hemat internet. */
final class Films {
    static final int POPULAR = 0, FAMILY = 4410, COMEDY = 4404, ACTION = 4401;
    private static final int MAX = 15;
    private static final long HALF_DAY = 12 * 3600_000L, TWO_WEEKS = 14 * 24 * 3600_000L;

    private final File dir;
    private final Context ctx;
    final LruCache<String, Bitmap> memory = new LruCache<String, Bitmap>(12 << 20) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    Films(Context c) {
        ctx = c;
        dir = new File(c.getCacheDir(), "film");
        dir.mkdirs();
    }

    void cleanUp() {
        File[] l = dir.listFiles();
        if (l != null) for (File f : l) if (System.currentTimeMillis() - f.lastModified() > TWO_WEEKS) f.delete();
    }

    List<Film> list(int genre) throws IOException, JSONException {
        String url = "https://itunes.apple.com/id/rss/topmovies/limit=30" + (genre == 0 ? "" : "/genre=" + genre) + "/json";
        JSONArray a = new JSONObject(new String(fetch(url, HALF_DAY), "UTF-8")).getJSONObject("feed").optJSONArray("entry");
        List<Film> out = new ArrayList<>();
        for (int i = 0; a != null && i < a.length() && out.size() < MAX; i++) {
            JSONObject e = a.getJSONObject(i);
            Film f = new Film();
            f.chart = true;
            f.title = e.getJSONObject("im:name").getString("label").replaceAll("\\s*\\((19|20)\\d\\d\\)$", "");
            f.genre = e.getJSONObject("category").getJSONObject("attributes").getString("label");
            // Layar utama dilihat anak-anak juga, jadi film horor tidak ditampilkan.
            if (f.genre.equals("Horror")) continue;
            JSONObject d = e.optJSONObject("im:releaseDate"), s = e.optJSONObject("summary");
            f.year = d == null ? "" : d.optString("label", "    ").substring(0, 4);
            f.summary = s == null ? "" : s.optString("label").replaceAll("\\s+", " ").trim();
            JSONArray im = e.getJSONArray("im:image");
            String u = im.getJSONObject(im.length() - 1).getString("label");
            if (!u.startsWith("https://")) continue;
            f.image = u.substring(0, u.lastIndexOf('/') + 1);
            out.add(f);
        }
        return out;
    }

    /** Gambar diperkecil saat dibaca supaya sisi pendeknya kira-kira sebesar want piksel. */
    Bitmap image(String url, boolean light, int want) throws IOException {
        byte[] d;
        if (url.startsWith("http://") || url.startsWith("https://")) d = fetch(url.replaceFirst("^http:", "https:"), TWO_WEEKS);
        else {
            InputStream in = ctx.getContentResolver().openInputStream(android.net.Uri.parse(url));
            if (in == null) throw new IOException("kosong");
            d = read(in);
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(d, 0, d.length, o);
        int side = Math.min(o.outWidth, o.outHeight);
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (side / (o.inSampleSize * 2) >= want) o.inSampleSize *= 2;
        if (light) o.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap b = BitmapFactory.decodeByteArray(d, 0, d.length, o);
        if (b == null) throw new IOException("bukan gambar");
        return b;
    }

    /** Pakai simpanan bila masih baru; bila internet mati, simpanan lama tetap dipakai. */
    byte[] fetch(String url, long maxAge) throws IOException {
        File f = new File(dir, Integer.toHexString(url.hashCode()) + "_" + url.length());
        boolean has = f.length() > 0;
        if (has && System.currentTimeMillis() - f.lastModified() < maxAge) return read(new FileInputStream(f));
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            try {
                if (c.getResponseCode() != 200) throw new IOException("kode " + c.getResponseCode());
                byte[] d = read(c.getInputStream());
                File t = File.createTempFile("unduh", null, dir);
                try (FileOutputStream o = new FileOutputStream(t)) { o.write(d); }
                if (!t.renameTo(f)) t.delete();
                return d;
            } finally { c.disconnect(); }
        } catch (IOException e) {
            if (has) return read(new FileInputStream(f));
            throw e;
        }
    }

    private static byte[] read(InputStream in) throws IOException {
        try (InputStream i = in) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = i.read(b)) > 0; ) {
                o.write(b, 0, n);
                if (o.size() > 6 << 20) throw new IOException("terlalu besar");
            }
            return o.toByteArray();
        }
    }
}
