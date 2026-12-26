package com.kaca.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Membaca daftar aplikasi di TV beserta gambarnya. Dipanggil dari utas latar belakang. */
final class Loader {
    private static final Map<String, Integer> KNOWN = new HashMap<>();
    static {
        for (String s : new String[]{"com.google.android.youtube.tv", "com.netflix.ninja", "com.amazon.amazonvideo.livingroom",
                "com.tencent.qqlivei18n", "com.rctiplus.atv", "com.vidio.android.tv", "id.visionplus.android.atv",
                "in.startv.hotstar.dplus.tv", "com.google.android.videos", "com.disney.disneyplus", "com.serambi.tv", "com.mediatek.wwtv.tvcenter"})
            KNOWN.put(s, App.TONTONAN);
        KNOWN.put("com.google.android.youtube.tvmusic", App.MUSIK);
        KNOWN.put("com.spotify.tv.android", App.MUSIK);
        KNOWN.put("com.google.android.play.games", App.GAME);
    }

    static List<App> load(Context ctx, Map<String, App> old, float u) {
        PackageManager pm = ctx.getPackageManager();
        Map<String, App> found = new LinkedHashMap<>();
        boolean tv = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK);
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            boolean lean = cat.equals(Intent.CATEGORY_LEANBACK_LAUNCHER);
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                ActivityInfo ai = ri.activityInfo;
                boolean system = (ai.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (ai.packageName.equals(ctx.getPackageName()) || found.containsKey(ai.packageName)) continue;
                if (!lean && tv && system) continue;
                App a = old.get(ai.packageName);
                if (a == null) {
                    try { a = build(pm, ai, lean, u); } catch (RuntimeException e) { continue; }
                }
                found.put(ai.packageName, a);
            }
        }
        if (!found.containsKey(ONLINE)) {
            App a = old.get(ONLINE);
            found.put(ONLINE, a != null && a.missing ? a : online(ctx, u));
        }
        return new ArrayList<>(found.values());
    }

    private static final String ONLINE = "com.serambi.tv";

    /** Ikon Djie TV Online sebelum aplikasinya terpasang. */
    private static App online(Context c, float u) {
        App a = new App();
        a.name = new ComponentName(ONLINE, ONLINE + ".Main");
        a.leanback = a.missing = true;
        a.label = "Djie TV Online";
        a.category = App.TONTONAN;
        cards(a, null, Art.icon(c.getDrawable(R.drawable.logo_online)), u);
        return a;
    }

    private static App build(PackageManager pm, ActivityInfo ai, boolean lean, float u) {
        App a = new App();
        a.name = new ComponentName(ai.packageName, ai.name);
        a.leanback = lean;
        a.label = String.valueOf(ai.loadLabel(pm)).trim();
        a.category = category(ai.applicationInfo);
        cards(a, ai.loadBanner(pm), Art.icon(ai.loadIcon(pm)), u);
        return a;
    }

    private static void cards(App a, Drawable banner, Bitmap icon, float u) {
        int color = Art.dominant(icon);
        a.wideCard = Tile.bake(Art.wide(banner, icon, color), Tile.WIDE, 0, Math.round(146 * u), Math.round(82 * u), u, 0);
        a.iconCard = Tile.bake(icon, Tile.ICON, color, Math.round(78 * u), Math.round(78 * u), u, 0);
    }

    private static int category(ApplicationInfo i) {
        Integer k = KNOWN.get(i.packageName);
        if (k != null) return k;
        if (i.category == ApplicationInfo.CATEGORY_GAME || (i.flags & ApplicationInfo.FLAG_IS_GAME) != 0) return App.GAME;
        if (i.category == ApplicationInfo.CATEGORY_VIDEO) return App.TONTONAN;
        if (i.category == ApplicationInfo.CATEGORY_AUDIO) return App.MUSIK;
        boolean system = (i.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        if (!system && i.metaData == null && looksLikeGame(i)) return App.GAME;
        return App.ALAT;
    }

    private static boolean looksLikeGame(ApplicationInfo i) {
        String p = i.packageName;
        return p.contains("game") || p.contains("vectorunit") || p.contains("yodo1") || p.contains("FDG") || p.contains("bandainamco");
    }
}
