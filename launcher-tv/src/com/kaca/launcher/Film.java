package com.kaca.launcher;

import org.json.JSONException;
import org.json.JSONObject;

/** Satu tontonan: titipan aplikasi di TV, atau film dari daftar terpopuler. */
final class Film {
    String title = "", year = "", genre = "", summary = "";
    /** Alamat sampul. Untuk daftar terpopuler berupa awalan yang tinggal ditambah ukuran. */
    String image;
    boolean chart;
    /** Saluran Djie TV Online; kid berarti saluran anak. */
    boolean live, kid;
    /** Lebar dibagi tinggi sampul. */
    float ratio = 2 / 3f;
    /** Hanya untuk titipan aplikasi. */
    String app, pkg, intent;
    /** 0..1, seberapa jauh sudah ditonton; 0 bila tidak diketahui. */
    float progress;

    boolean same(Film f) { return title.equals(f.title) && String.valueOf(pkg).equals(String.valueOf(f.pkg)); }

    JSONObject write() {
        try {
            return new JSONObject().put("judul", title).put("tahun", year).put("jenis", genre).put("isi", summary).put("sampul", image)
                    .put("rasio", ratio).put("aplikasi", app).put("pkg", pkg).put("tujuan", intent);
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    static Film read(JSONObject o) throws JSONException {
        Film f = new Film();
        f.title = o.getString("judul"); f.year = o.optString("tahun"); f.genre = o.optString("jenis"); f.summary = o.optString("isi");
        f.image = o.optString("sampul"); f.ratio = (float) o.optDouble("rasio", 1.78); f.app = o.optString("aplikasi");
        f.pkg = o.getString("pkg"); f.intent = o.getString("tujuan");
        return f;
    }

    String small() { return chart ? image + "240x360bb.jpg" : image; }
    String large() { return chart ? image + "600x900bb.jpg" : live ? image + "?besar" : image; }

    String genreName() {
        if (live && !T.id()) return genre.equals("Nasional") ? "Indonesian TV" : genre.equals("Anak") ? "Kids channel" : genre.equals("Islami") ? "Islamic channel" : "World TV";
        if (!T.id()) return genre;
        switch (genre) {
            case "Action & Adventure": return "Aksi & Petualangan";
            case "Kids & Family": return "Anak & Keluarga";
            case "Sci-Fi & Fantasy": return "Fiksi Ilmiah & Fantasi";
            case "Comedy": return "Komedi";
            case "Romance": return "Romantis";
            case "Nasional": return "TV nasional";
            case "Anak": return "Saluran anak";
            case "Dunia": return "TV dunia";
            case "Islami": return "Saluran Islami";
            case "Documentary": return "Dokumenter";
            default: return genre;
        }
    }

    String meta() {
        StringBuilder s = new StringBuilder();
        for (String x : new String[]{app, genreName(), year}) if (x != null && !x.isEmpty()) s.append(s.length() > 0 ? "  ·  " : "").append(x);
        return s.toString();
    }
}
