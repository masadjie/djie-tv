package com.kaca.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Catatan kecil di TV: kapan dibuka, yang disematkan, yang disembunyikan. */
final class Store {
    /** Urutan depan bawaan, sampai pengguna mengaturnya sendiri lewat menu Opsi. */
    private static final String AWAL = "com.google.android.youtube.tv,com.netflix.ninja,com.spotify.tv.android";
    private final SharedPreferences p;

    Store(Context c) { p = c.getSharedPreferences("kaca", Context.MODE_PRIVATE); }

    static final int ADZAN = 0, TONE = 1, MUTE = 2;
    String city() { return p.getString("kota", ""); }

    /** Tempat pilihan; tanpa koordinat tersimpan berarti berasal dari daftar kota. */
    City place() {
        String at = p.getString("titik", "");
        if (at.isEmpty()) return City.find(city());
        String[] s = at.split(",");
        return new City(city(), Double.parseDouble(s[0]), Double.parseDouble(s[1]), Integer.parseInt(s[2]));
    }

    void setPlace(City c) { p.edit().putString("kota", c.name).putString("titik", c.lat + "," + c.lng + "," + c.zone).apply(); }

    int sound() { return p.getInt("suara", ADZAN); }
    void setSound(int s) { p.edit().putInt("suara", s).apply(); }
    boolean rings(int prayer) { return p.getBoolean("bunyi" + prayer, true); }
    void toggleRing(int prayer) { p.edit().putBoolean("bunyi" + prayer, !rings(prayer)).apply(); }

    boolean asked() { return p.getBoolean("izin", false); }
    void setAsked() { p.edit().putBoolean("izin", true).apply(); }

    long lastOpened(String pkg) { return p.getLong(k("buka:" + pkg), 0); }
    void opened(String pkg) { p.edit().putLong(k("buka:" + pkg), System.currentTimeMillis()).apply(); }

    List<String> pins() {
        String s = p.getString(k("sematan"), AWAL);
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split(",")));
    }

    void togglePin(String pkg) {
        List<String> l = pins();
        if (!l.remove(pkg)) l.add(0, pkg);
        p.edit().putString(k("sematan"), String.join(",", l)).apply();
    }

    Set<String> hidden() { return new HashSet<>(p.getStringSet(k("sembunyi"), new HashSet<>())); }

    void toggleHidden(String pkg) {
        Set<String> s = hidden();
        if (!s.remove(pkg)) s.add(pkg);
        p.edit().putStringSet(k("sembunyi"), s).apply();
    }

    /** 0 bergantian; selebihnya nomor pemandangan ditambah satu. */
    int view() { return p.getInt("pemandangan", 0); }
    void setView(int v) { p.edit().putInt("pemandangan", v).apply(); }

    /** Benar sekali saja untuk tiap kali TV dinyalakan. */
    boolean newBoot(int n) {
        if (p.getInt("nyala", -1) == n) return false;
        p.edit().putInt("nyala", n).apply();
        return true;
    }

    boolean shield() { return p.getBoolean("iklan", false); }
    void setShield(boolean on) { p.edit().putBoolean("iklan", on).commit(); }

    /** Pilihan lama hanya lentera (0) dan layar gelap (1). */
    int calmStyle() { return p.getInt("cozy_gaya", p.getInt("cozy", 0) == 1 ? Calm.DARK : Calm.LANTERN); }
    void setCalmStyle(int s) { p.edit().putInt("cozy_gaya", s).apply(); }

    // Mode anak: hanya aplikasi dan film yang dipilih orang tua, dan keluarnya memakai PIN.

    boolean kids() { return p.getBoolean("anak", false); }
    void setKids(boolean on) { p.edit().putBoolean("anak", on).commit(); }
    Set<String> kidApps() { return new HashSet<>(p.getStringSet("anakaplikasi", new HashSet<>())); }

    void toggleKidApp(String pkg) {
        Set<String> s = kidApps();
        if (!s.remove(pkg)) s.add(pkg);
        p.edit().putStringSet("anakaplikasi", s).apply();
    }

    List<Film> kidFilms() {
        List<Film> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString("anakfilm", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(Film.read(a.getJSONObject(i)));
        } catch (JSONException e) { /* catatan rusak dianggap kosong */ }
        return l;
    }

    void toggleKidFilm(Film f) {
        List<Film> l = kidFilms();
        if (!l.removeIf(x -> x.same(f))) l.add(0, f);
        JSONArray a = new JSONArray();
        for (Film x : l) a.put(x.write());
        p.edit().putString("anakfilm", a.toString()).apply();
    }

    boolean kidFilm(Film f) { for (Film x : kidFilms()) if (x.same(f)) return true; return false; }

    boolean kidAllows(String pkg) {
        if (kidApps().contains(pkg)) return true;
        for (Film f : kidFilms()) if (pkg.equals(f.pkg)) return true;
        return false;
    }

    boolean hasPin() { return p.contains("pin"); }

    /** PIN tidak pernah disimpan apa adanya, hanya sidiknya. */
    void setPin(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String s = Base64.encodeToString(salt, Base64.NO_WRAP);
        p.edit().putString("pin", s + ":" + print(s, pin)).commit();
    }

    boolean checkPin(String pin) {
        String[] s = p.getString("pin", ":").split(":");
        return s.length == 2 && s[1].equals(print(s[0], pin));
    }

    private static String print(String salt, String pin) {
        try {
            byte[] h = (salt + pin).getBytes("UTF-8");
            for (int i = 0; i < 5000; i++) h = MessageDigest.getInstance("SHA-256").digest(h);
            return Base64.encodeToString(h, Base64.NO_WRAP);
        } catch (java.security.GeneralSecurityException | java.io.UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    /** Tanda dari lupa-pin-anak.sh; hanya bisa ditulis dari komputer yang diizinkan TV. */
    void forgetPin(String mark) {
        if (mark == null || mark.equals(p.getString("lupapin", ""))) return;
        p.edit().putString("lupapin", mark).remove("pin").putBoolean("anak", false).commit();
    }

    // Profil: masing-masing punya sematan, urutan, dan daftar sembunyi sendiri. Profil 0 memakai catatan lama.

    static final int MAX = 5;
    private String k(String key) { int n = profile(); return n == 0 ? key : "profil" + n + ":" + key; }

    int profile() { return p.getInt("profil", 0); }
    void setProfile(int n) { p.edit().putInt("profil", n).apply(); }
    String profileName(int n) { return p.getString("nama:" + n, ""); }
    void setProfileName(int n, String s) { p.edit().putString("nama:" + n, s).apply(); }
    int profileColor(int n) { return p.getInt("warna:" + n, n); }
    void setProfileColor(int n, int c) { p.edit().putInt("warna:" + n, c).apply(); }

    List<Integer> profiles() {
        List<Integer> l = new ArrayList<>();
        for (String s : p.getString("daftarprofil", "0").split(",")) l.add(Integer.parseInt(s));
        return l;
    }

    int addProfile(String name) {
        List<Integer> l = profiles();
        int n = 0;
        while (l.contains(n)) n++;
        l.add(n);
        save(l);
        setProfileName(n, name);
        return n;
    }

    void removeProfile(int n) {
        List<Integer> l = profiles();
        l.remove((Integer) n);
        if (l.isEmpty()) return;
        SharedPreferences.Editor e = p.edit().remove("nama:" + n).remove("warna:" + n);
        for (String key : p.getAll().keySet()) if (n == 0 ? key.startsWith("buka:") || key.equals("sematan") || key.equals("sembunyi") : key.startsWith("profil" + n + ":")) e.remove(key);
        e.apply();
        save(l);
        setProfile(l.get(0));
    }

    private void save(List<Integer> l) {
        StringBuilder s = new StringBuilder();
        for (int i : l) s.append(s.length() > 0 ? "," : "").append(i);
        p.edit().putString("daftarprofil", s.toString()).apply();
    }
}
