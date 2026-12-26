package com.kaca.launcher;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Mencari tempat di Indonesia dari nama yang diketik: daftar bawaan dulu, lalu Open-Meteo.com. */
final class Places {
    static Map<String, City> search(Films net, String typed) {
        Map<String, City> out = new LinkedHashMap<>();
        String q = typed.trim().toLowerCase(Locale.ROOT);
        if (q.length() < 2) return out;
        for (City c : City.ALL) if (c.name.toLowerCase(Locale.ROOT).contains(q) && out.size() < 3) out.put(c.name, c);
        try {
            String url = "https://geocoding-api.open-meteo.com/v1/search?count=8&language=id&countryCode=ID&format=json&name=" + URLEncoder.encode(q, "UTF-8");
            JSONArray a = new JSONObject(new String(net.fetch(url, 7 * 86400_000L), "UTF-8")).optJSONArray("results");
            for (int i = 0; a != null && i < a.length() && out.size() < 7; i++) {
                JSONObject o = a.getJSONObject(i);
                String zone = o.optString("timezone"), name = o.getString("name");
                int z = zone.endsWith("Makassar") ? 8 : zone.endsWith("Jayapura") ? 9 : 7;
                List<String> area = new ArrayList<>();
                for (String k : new String[]{"admin2", "admin1"}) {
                    String s = o.optString(k).replace("Daerah Tingkat I ", "").replace("Kabupaten ", "Kab. ");
                    if (!s.isEmpty() && !area.contains(s)) area.add(s);
                }
                String full = name + (area.isEmpty() ? "" : ", " + String.join(", ", area));
                if (!out.containsKey(full)) out.put(full, new City(name, o.getDouble("latitude"), o.getDouble("longitude"), z));
            }
        } catch (IOException | JSONException ignored) { }
        return out;
    }
}
