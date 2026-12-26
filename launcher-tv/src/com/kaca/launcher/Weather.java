package com.kaca.launcher;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import java.io.IOException;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Cuaca kota dari Open-Meteo.com. Yang dikirim hanya letak kota pilihan. */
final class Weather {
    static final int CLEAR = 0, PARTLY = 1, CLOUDY = 2, FOG = 3, DRIZZLE = 4, RAIN = 5, STORM = 6;
    private static final String[] NAMES = {"Cerah", "Cerah berawan", "Mendung", "Berkabut", "Gerimis", "Hujan", "Hujan petir"};

    String city;
    int kind, temp, feels, high, low, rain;
    long at;
    final int[] hour = new int[4], hourKind = new int[4], hourTemp = new int[4];

    static Weather load(Films net, City c) throws IOException, JSONException {
        String url = String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                + "&current=temperature_2m,apparent_temperature,weather_code&hourly=temperature_2m,weather_code"
                + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_hours=13&forecast_days=1"
                + "&timeformat=unixtime&timezone=auto", c.lat, c.lng);
        JSONObject o = new JSONObject(new String(net.fetch(url, 25 * 60_000L), "UTF-8"));
        JSONObject n = o.getJSONObject("current"), h = o.getJSONObject("hourly"), d = o.getJSONObject("daily");
        Weather w = new Weather();
        w.city = c.name;
        w.at = n.getLong("time") * 1000;
        w.kind = kind(n.getInt("weather_code"));
        w.temp = (int) Math.round(n.getDouble("temperature_2m"));
        w.feels = (int) Math.round(n.getDouble("apparent_temperature"));
        w.high = (int) Math.round(d.getJSONArray("temperature_2m_max").getDouble(0));
        w.low = (int) Math.round(d.getJSONArray("temperature_2m_min").getDouble(0));
        w.rain = d.getJSONArray("precipitation_probability_max").optInt(0);
        JSONArray t = h.getJSONArray("time"), k = h.getJSONArray("weather_code"), e = h.getJSONArray("temperature_2m");
        for (int i = 0; i < 4; i++) {
            int j = Math.min(t.length() - 1, 3 * (i + 1));
            w.hour[i] = (int) ((t.getLong(j) / 3600 + c.zone) % 24);
            w.hourKind[i] = kind(k.getInt(j));
            w.hourTemp[i] = (int) Math.round(e.getDouble(j));
        }
        return w;
    }

    /** Kabar yang sudah lebih dari tiga jam tidak ditampilkan. */
    boolean fresh() { return System.currentTimeMillis() - at < 3 * 3600_000L; }

    String name() { return T.s(NAMES[kind]); }

    /** 0 cerah, 1 berawan, 2 hujan: menentukan suasana langit. */
    int gloom() { return kind >= DRIZZLE ? 2 : kind >= CLOUDY ? 1 : 0; }

    private static int kind(int code) {
        if (code == 0) return CLEAR;
        if (code <= 2) return PARTLY;
        if (code == 3) return CLOUDY;
        if (code <= 48) return FOG;
        if (code <= 57) return DRIZZLE;
        return code >= 95 ? STORM : RAIN;
    }

    static void icon(Canvas c, float x, float y, float r, int kind, boolean night) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (kind <= PARTLY) {
            float s = kind == CLEAR ? r * .62f : r * .5f, sx = kind == CLEAR ? x : x + r * .36f, sy = kind == CLEAR ? y : y - r * .32f;
            p.setColor(night ? 0xFFF2EFD9 : 0xFFFFC95C);
            if (night) {
                Path a = new Path(), b = new Path();
                a.addCircle(sx, sy, s, Path.Direction.CW);
                b.addCircle(sx + s * .5f, sy - s * .25f, s * .85f, Path.Direction.CW);
                a.op(b, Path.Op.DIFFERENCE);
                c.drawPath(a, p);
            } else {
                c.drawCircle(sx, sy, s * .72f, p);
                p.setStrokeWidth(r * .1f);
                p.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 8; i++) {
                    double t = i * Math.PI / 4;
                    c.drawLine(sx + (float) Math.cos(t) * s, sy + (float) Math.sin(t) * s, sx + (float) Math.cos(t) * s * 1.28f, sy + (float) Math.sin(t) * s * 1.28f, p);
                }
            }
            if (kind == CLEAR) return;
        }
        float cy = kind >= DRIZZLE ? y - r * .14f : y + r * .1f;
        p.setColor(kind >= RAIN ? 0xFFC3CCDC : Color.WHITE);
        c.drawCircle(x - r * .42f, cy + r * .12f, r * .34f, p);
        c.drawCircle(x + r * .02f, cy - r * .12f, r * .46f, p);
        c.drawCircle(x + r * .46f, cy + r * .1f, r * .36f, p);
        c.drawRoundRect(x - r * .74f, cy + r * .06f, x + r * .8f, cy + r * .46f, r * .2f, r * .2f, p);
        p.setStrokeWidth(r * .11f);
        p.setStrokeCap(Paint.Cap.ROUND);
        if (kind == FOG) {
            p.setColor(0xB3FFFFFF);
            c.drawLine(x - r * .6f, cy + r * .72f, x + r * .6f, cy + r * .72f, p);
        } else if (kind >= DRIZZLE) {
            p.setColor(0xFF7CC4FF);
            int n = kind == DRIZZLE ? 2 : 3;
            for (int i = 0; i < n; i++) {
                float dx = x + (i - (n - 1) / 2f) * r * .46f;
                if (kind == STORM && i == 1) continue;
                c.drawLine(dx + r * .06f, cy + r * .64f, dx - r * .06f, cy + r * (kind == DRIZZLE ? .82f : .98f), p);
            }
            if (kind == STORM) {
                p.setColor(0xFFFFD25E);
                Path z = new Path();
                z.moveTo(x + r * .1f, cy + r * .4f); z.lineTo(x - r * .16f, cy + r * .82f); z.lineTo(x + r * .02f, cy + r * .82f);
                z.lineTo(x - r * .08f, cy + r * 1.16f); z.lineTo(x + r * .24f, cy + r * .7f); z.lineTo(x + r * .06f, cy + r * .7f); z.close();
                c.drawPath(z, p);
            }
        }
    }
}
