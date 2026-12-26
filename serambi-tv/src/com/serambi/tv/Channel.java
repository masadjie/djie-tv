package com.serambi.tv;

import android.content.Context;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** Satu saluran dalam daftar. */
final class Channel {
    final String group, name, note, url;
    private final List<String> groups;
    final int color;
    /** Nomor saluran tetap, bisa diketik di remote. */
    int number;

    private Channel(String[] s) { groups = java.util.Arrays.asList(s[0].split(",")); group = groups.get(0); name = s[1]; note = s[2]; color = 0xFF000000 | Integer.parseInt(s[3], 16); url = s[4]; }

    /** Berkas logonya; siaran daerah TVRI memakai logo TVRI. */
    String logo() {
        String n = group.equals("Daerah") && name.startsWith("TVRI ") ? "TVRI" : name;
        return "l_" + n.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("_$", "");
    }

    boolean in(String g) { return groups.contains(g); }

    static List<Channel> load(Context c) {
        List<Channel> l = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getResources().openRawResource(R.raw.saluran), "UTF-8"))) {
            for (String s; (s = r.readLine()) != null; ) if (!s.startsWith("#") && !s.isEmpty()) {
                l.add(new Channel(s.split("\\|", 5)));
                l.get(l.size() - 1).number = l.size();
            }
        } catch (IOException e) { throw new IllegalStateException(e); }
        return l;
    }
}
