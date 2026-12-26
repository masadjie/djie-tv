package com.kaca.launcher;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final Locale ID = new Locale("id", "ID");
    private static final int WHO = -1, SIDE = 0, TABS = 1, HERO = 2, ROWS = 3;
    /** Tepi kiri dan lebar isi layar. */
    private static final float L = 44, W = 872;
    /** Tanpa tombol selama ini, layar masuk mode cozy; setelah berjam-jam TV boleh tidur sendiri. */
    private static final long CALM_AFTER = 4 * 60_000L, CALM_MAX = 4 * 3600_000L;
    private static final String[] TAB_NAMES = {"Beranda", "Tontonan", "Game", "Musik", "Semua"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Map<String, App> cache = new HashMap<>();
    private List<App> apps = new ArrayList<>();
    private Store store;

    private float u;
    private FrameLayout root;
    private Backdrop backdrop;
    private FrameLayout hero;
    private TextView clock, date, chip, title, sub, empty;
    private static final Object PRAYER = new Object();
    private LinearLayout side, tabs, buttons, heroText;
    private FrameLayout content, stack;
    private View menu, tabsPill;
    private FrameLayout panel;
    private final List<View> choices = new ArrayList<>();

    /** Satu baris di layar: judul dan deretan kartu. */
    private static final class Line {
        boolean icons;
        FrameLayout block;
        TextView head;
        String name;
        Row row;
        float y, height;
        int index;
        /** Baris yang tetap menampilkan waktu shalat walau isinya film. */
        boolean calm;
    }
    private final List<Line> lines = new ArrayList<>();

    private Films films;
    private final ExecutorService net = Executors.newFixedThreadPool(3);
    private final ExecutorService heroNet = Executors.newSingleThreadExecutor();
    private final Map<Integer, List<Film>> charts = new LinkedHashMap<>();
    private List<Shelf> shelves = new ArrayList<>();
    /** Saluran Djie TV Online yang sedang siaran. */
    private List<Film> live = new ArrayList<>();
    private long liveAt;
    private final Runnable readLive = this::loadLive;
    private final android.database.ContentObserver liveWatch = new android.database.ContentObserver(ui) {
        @Override public void onChange(boolean self) { ui.removeCallbacks(readLive); ui.postDelayed(readLive, 800); }
    };

    private int tab = 0, section = ROWS, back = ROWS;
    private int sideIndex, heroIndex;
    /** App atau Film yang sedang disorot. */
    private Object current;
    private volatile Object wanted;
    private boolean busy, resumed;
    private PrayerPane prayer;
    private LinearLayout prayerButtons;
    private FrameLayout prayerBox;
    private Countdown count;
    private Stage stage;
    private Intro intro;
    private boolean top = true;
    private Calm calm;
    /** Mode anak sedang menyala. */
    private boolean kids;
    private List<Film> kidList = new ArrayList<>();
    private TextView kidLabel;
    /** Penerima angka saat papan PIN terbuka; null bila tidak. */
    private java.util.function.IntConsumer pad;
    private int columns, misses;
    private long locked;
    private Face face;
    private LinearLayout who;
    private View shade, handle;
    private boolean touched, across;
    /** Benar bila sampul film sedang memenuhi layar; salah bila panel shalat yang tampil. */
    private boolean cinema;
    private float drift;
    private int beats;
    private long pressed;
    private FrameLayout ring;
    private long ringSince;
    private final Runnable ringEnd = this::closeRing;
    private Weather weather;
    private long weatherTry;
    private int mood = -1;
    private final Runnable showCurrent = () -> renderHero(shown());
    private final Runnable rest = () -> { if (resumed && !busy && ring == null) openCalm(); };
    private final Runnable wake = () -> { if (calm != null) getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); };
    private final Runnable floating = this::floatIcons;
    private final Runnable idle = () -> { if (resumed && !busy && menu.getVisibility() != View.VISIBLE) { cinema = false; renderHero(null); } };
    private final Runnable readShelves = this::loadShelves;

    private final ContentObserver observer = new ContentObserver(ui) {
        @Override public void onChange(boolean self) {
            ui.removeCallbacks(readShelves);
            ui.postDelayed(readShelves, 3000);
        }
    };

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            Uri d = i.getData();
            if (d != null) cache.remove(d.getSchemeSpecificPart());
            reload();
        }
    };
    private final BroadcastReceiver ticks = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { renderClock(); }
    };

    // ---------------------------------------------------------------- daur hidup

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        films = new Films(getApplicationContext());
        DisplayMetrics m = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        u = Math.min(m.widthPixels / 960f, m.heightPixels / 540f);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        buildScreen();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);
        reload();
        net.execute(films::cleanUp);
        try { getContentResolver().registerContentObserver(Previews.LIVE, true, liveWatch); } catch (RuntimeException ignored) { }
        for (int g : new int[]{Films.POPULAR, Films.FAMILY, Films.ACTION, Films.COMEDY}) loadChart(g, 0);
        if (checkSelfPermission(Previews.PERMISSION) == PackageManager.PERMISSION_GRANTED) watchShelves();
        else if (!store.asked()) { store.setAsked(); requestPermissions(new String[]{Previews.PERMISSION}, 1); }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        boolean yes = r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED;
        if (code == 1 && yes) watchShelves();
        if (code == 2) { if (yes) locate(); else noLocation(); }
    }

    private void watchShelves() {
        try { getContentResolver().registerContentObserver(Previews.ROOT, true, observer); } catch (RuntimeException ignored) { }
        loadShelves();
    }

    private void loadShelves() {
        if (net.isShutdown()) return;
        net.execute(() -> {
            List<Shelf> l = Previews.load(getApplicationContext());
            ui.post(() -> { if (!isDestroyed()) { shelves = l; renderRows(); } });
        });
    }

    private void loadLive() {
        if (net.isShutdown()) return;
        liveAt = android.os.SystemClock.elapsedRealtime();
        net.execute(() -> {
            List<Film> l = Previews.live(getApplicationContext());
            ui.post(() -> {
                if (isDestroyed()) return;
                boolean same = l.size() == live.size();
                for (int i = 0; same && i < l.size(); i++) same = l.get(i).same(live.get(i));
                if (same) return;
                // Kartu yang sama dipakai lagi supaya pilihan di layar tidak meloncat.
                for (int i = 0; i < l.size(); i++) for (Film f : live) if (f.same(l.get(i))) l.set(i, f);
                live = l;
                renderRows();
            });
        });
    }

    private void loadChart(int genre, int attempt) {
        if (net.isShutdown()) return;
        net.execute(() -> {
            try {
                List<Film> l = films.list(genre);
                ui.post(() -> { if (!isDestroyed()) { charts.put(genre, l); renderRows(); } });
            } catch (Exception e) {
                // WiFi sering belum siap saat TV baru menyala; coba lagi beberapa kali.
                if (attempt < 6) ui.postDelayed(() -> loadChart(genre, attempt + 1), 5000L << attempt);
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        busy = false;
        store.forgetPin(Settings.Global.getString(getContentResolver(), "serambi_lupa_pin"));
        if (kids != store.kids()) applyKids();
        Guard.update(this, kids);
        Shield.update(this, store.shield());
        enter();
        waitIdle();
        backdrop.setAwake(true);
        count.setAwake(big());
        stage.setAwake(big());
        ui.removeCallbacks(floating);
        ui.post(floating);
        if (AdzanService.playing >= 0) openRing(AdzanService.playing);
        ui.removeCallbacks(news);
        ui.postDelayed(news, 8000);
        ui.removeCallbacks(readLive);
        if (liveAt == 0 || android.os.SystemClock.elapsedRealtime() - liveAt > 10 * 60_000) ui.postDelayed(readLive, 2500);
    }

    @Override protected void onPause() {
        resumed = false;
        ui.removeCallbacks(idle);
        backdrop.setAwake(false);
        sleepPanel();
        if (ring != null) { root.removeView(ring); ring = null; content.setVisibility(View.VISIBLE); backdrop.setVisibility(View.VISIBLE); }
        ui.removeCallbacks(ringEnd);
        ui.removeCallbacks(rest);
        ui.removeCallbacks(floating);
        closeCalm();
        super.onPause();
    }

    @Override protected void onStart() {
        super.onStart();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(ticks, f);
        renderClock();
        Adzan.schedule(this);
        AdzanService.listener = this::ringChanged;
        if (section == SIDE && !go(back, indexOf(back))) go(TABS, tab);
        if (!apps.isEmpty()) renderRows();
    }

    @Override protected void onStop() {
        unregisterReceiver(ticks);
        AdzanService.listener = null;
        super.onStop();
    }

    /** Saat aplikasi lain dibuka, lepaskan gambar supaya RAM TV yang kecil bisa dipakai aplikasi itu. */
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level < TRIM_MEMORY_UI_HIDDEN || resumed) return;
        films.memory.evictAll();
        stack.removeAllViews();
        lines.clear();
        hero.setTag(null);
    }

    @Override protected void onDestroy() {
        unregisterReceiver(packages);
        getContentResolver().unregisterContentObserver(observer);
        getContentResolver().unregisterContentObserver(liveWatch);
        ui.removeCallbacksAndMessages(null);
        bg.shutdownNow();
        net.shutdownNow();
        heroNet.shutdownNow();
        super.onDestroy();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        closeMenu();
        closeCalm();
        touched = false;
        if (tab != 0) selectTab(0);
        for (Line l : lines) l.index = 0;
        cinema = false;
        go(ROWS, 0);
        if (kids && i.getBooleanExtra("ditolak", false)) Toast.makeText(this, T.s("Aplikasi itu tidak ada di mode anak"), Toast.LENGTH_LONG).show();
    }

    private void reload() {
        if (bg.isShutdown()) return;
        Map<String, App> old = new HashMap<>(cache);
        bg.execute(() -> {
            List<App> l = Loader.load(getApplicationContext(), old, u);
            ui.post(() -> {
                if (isDestroyed()) return;
                apps = l;
                cache.clear();
                for (App a : l) cache.put(a.pkg(), a);
                renderRows();
            });
        });
    }

    // ---------------------------------------------------------------- menyusun layar

    private void buildScreen() {
        root = new FrameLayout(this);
        root.setClipChildren(false);
        backdrop = new Backdrop(this);
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        content = new FrameLayout(this);
        content.setClipChildren(false);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        // Rak kartu berada di bawah panel besar dan bergeser naik turun.
        stack = new FrameLayout(this);
        stack.setClipChildren(false);
        put(content, stack, L - 12, 374, 960 - L + 12, 166);

        // Hero
        hero = new FrameLayout(this);
        hero.setClipChildren(false);
        put(content, hero, L, 74, W, 288);
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setGravity(Gravity.BOTTOM);
        text.setPadding(0, 0, 0, d(16));
        text.setClipChildren(false);
        put(hero, text, 4, 0, 500, 288);
        heroText = text;
        chip = label(11, 0xE6FFFFFF, true);
        chip.setPadding(d(11), d(4), d(11), d(4));
        chip.setBackground(new Glass(d(20), Math.max(1, u), 0x2EFFFFFF, 0x1FFFFFFF));
        text.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        title = label(38, Color.WHITE, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLetterSpacing(-.015f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = d(6);
        text.addView(title, tp);
        sub = label(14, 0xE0FFFFFF, false);
        sub.setMaxLines(3);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setLineSpacing(0, 1.12f);
        text.addView(sub, new LinearLayout.LayoutParams(-1, -2));
        buttons = new LinearLayout(this);
        buttons.setClipChildren(false);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.topMargin = d(13);
        text.addView(buttons, bp);
        addPill(buttons, T.s("Buka"), 14, 26, 9, v -> open(current));
        addPill(buttons, T.s("Opsi"), 14, 22, 9, v -> {
            if (current instanceof Film && ((Film) current).chart) { Film f = (Film) current; leave(() -> trailer(f)); } else openMenu(current);
        });
        // Panel shalat lebih tinggi daripada panel film; rak di bawahnya ikut turun.
        prayerBox = new FrameLayout(this);
        prayerBox.setClipChildren(false);
        put(content, prayerBox, L, 70, W, 294);
        stage = new Stage(this, false, 32 * u, ok -> { if (ok) prayer.setLive(); });
        prayerBox.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        prayer = new PrayerPane(this, u);
        prayerBox.addView(prayer, new FrameLayout.LayoutParams(-1, -1));
        count = new Countdown(this, u);
        count.onZero = this::renderPrayer;
        put(prayerBox, count, 32, 82, 262, 100);
        prayerButtons = new LinearLayout(this);
        prayerButtons.setClipChildren(false);
        addPill(prayerButtons, T.s("Atur"), 13, 18, 8, v -> gate(() -> { if (store.place() == null) openCities(); else openPrayer(0); }));
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        ap.setMargins(0, d(16), d(26), 0);
        prayerBox.addView(prayerButtons, ap);

        empty = label(15, 0xBFFFFFFF, false);
        empty.setText(T.s("Belum ada aplikasi di kategori ini."));
        put(content, empty, L + 4, 400, 600, 30);
        empty.setVisibility(View.GONE);

        // Bilah atas
        LinearLayout pill = glassLine(LinearLayout.HORIZONTAL);
        tabs = pill;
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int n = i;
            addPill(tabs, T.s(TAB_NAMES[i]), 13, 16, 7, v -> selectTab(n));
        }
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        p.topMargin = d(20);
        content.addView(pill, p);
        tabsPill = pill;
        kidLabel = label(14, Color.WHITE, true);
        kidLabel.setText(T.s("Mode anak"));
        kidLabel.setPadding(d(20), d(10), d(20), d(10));
        kidLabel.setBackground(new Glass(d(40), Math.max(1, u), 0x59FF9F5A, 0x59E0588A));
        kidLabel.setVisibility(View.GONE);
        content.addView(kidLabel, new FrameLayout.LayoutParams(p));
        date = label(13, 0xCCFFFFFF, false);
        put(content, date, L + 4, 28, 240, 22);
        clock = label(22, Color.WHITE, true);
        clock.setGravity(Gravity.END);
        put(content, clock, L + W - 42 - 200, 23, 192, 32);
        who = new LinearLayout(this);
        who.setClipChildren(false);
        face = new Face(this, u);
        face.setOnClickListener(v -> { if (kids) gate(() -> setKids(false)); else openProfiles(); });
        who.addView(face, new LinearLayout.LayoutParams(d(38), d(38)));
        put(content, who, L + W - 38, 17, 38, 38);
        renderFace();

        // Bilah samping bersembunyi di tepi kiri dan meluncur masuk saat dibutuhkan.
        handle = new View(this);
        handle.setBackground(new Glass(d(4), 0, 0x73FFFFFF, 0x73FFFFFF));
        put(content, handle, 12, 246, 3.5f, 48);
        shade = new View(this);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xE6060810, 0x80060810, 0x00060810}));
        shade.setAlpha(0);
        put(content, shade, -40, -30, 520, 600);
        side = glassLine(LinearLayout.VERTICAL);
        side.setBackground(new Glass(d(28), Math.max(1, u), 0xD93A4152, 0xD9262B38));
        side.setPadding(d(8), d(8), d(8), d(8));
        addTool(R.drawable.ic_cozy, T.s("Mode cozy"), () -> { if (!go(back, indexOf(back))) go(TABS, tab); pickCalm(); });
        addTool(R.drawable.ic_sumber, T.s("Sumber TV"), this::openTv);
        addTool(R.drawable.ic_perisai, T.s("Blokir iklan"), this::openShield);
        addTool(R.drawable.ic_media, T.s("Pemutar media"), component("com.mediatek.wwtv.mediaplayer", ".mmp.MediaMainActivity"));
        addTool(R.drawable.ic_toko, "Play Store", component("com.android.vending", "com.google.android.finsky.tvmainactivity.TvMainActivity"));
        addTool(R.drawable.ic_setelan, T.s("Setelan"), new Intent(Settings.ACTION_SETTINGS));
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.LEFT);
        sp.leftMargin = d(22);
        content.addView(side, sp);
        side.setTranslationX(-d(300));
        side.setAlpha(0);

        buildMenu();
        applyKids();
        // Memudar tanpa lapisan tambahan: jauh lebih ringan untuk GPU TV.
        for (View v : new View[]{content, stack, prayerBox, hero, heroText, buttons, tabs, side, chip, title, sub}) v.forceHasOverlappingRendering(false);
        setContentView(root);
        root.addOnLayoutChangeListener((v, a, b, c, e, f, g, h, i) -> { if (c - a != h - f) v.post(this::renderPrayer); });
        highlightTab();
        int boot = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        if (store.newBoot(boot)) openIntro();
    }

    /** TV offline lewat antena atau HDMI, TV online lewat Djie TV Online. */
    private void openTv() {
        if (!go(back, indexOf(back))) go(TABS, tab);
        LinearLayout col = openPanel(T.s("Sumber TV"), T.s("Mau nonton lewat mana?"), 360);
        choice(col, T.s("TV online  ·  saluran lewat internet"), this::openOnline);
        choice(col, T.s("TV offline  ·  antena dan HDMI"), () -> leave(() -> launch(component("com.mediatek.wwtv.tvcenter", ".nav.TurnkeyUiMainActivity"))));
        showPanel(0, true);
    }

    private void openOnline() {
        try { getPackageManager().getPackageInfo(TV, 0); } catch (PackageManager.NameNotFoundException e) { fetchOnline(); return; }
        leave(() -> { if (launch(component(TV, ".Main").putExtra("anak", kids))) store.opened(TV); });
    }

    /** Djie TV Online diunduh dari sini, jadi cukup satu APK yang dipasang sendiri. */
    private void fetchOnline() {
        if (kids) { Toast.makeText(this, T.s("Minta orang tua memasang Djie TV Online dulu"), Toast.LENGTH_LONG).show(); return; }
        LinearLayout col = openPanel("Djie TV Online", T.s("98 saluran TV lewat internet. Unduhannya kurang dari 1 MB dan cukup sekali.")
                + (getPackageManager().canRequestPackageInstalls() ? "" : "\n" + T.s("Android akan meminta izin memasang aplikasi: nyalakan untuk Djie TV, lalu pilih Instal.")), 400);
        choice(col, T.s("Unduh dan pasang"), () -> {
            Toast.makeText(this, T.s("Menyiapkan unduhan…"), Toast.LENGTH_SHORT).show();
            Update.find(TV, i -> {
                if (isDestroyed()) return;
                if (i == null) { Toast.makeText(this, T.s("Belum bisa mengunduh. Periksa internet TV, lalu coba lagi."), Toast.LENGTH_LONG).show(); return; }
                Update.placed = () -> { if (!isDestroyed() && !kids) ui.postDelayed(this::openOnline, 400); };
                download(i, T.s("Mengunduh Djie TV Online"), T.s("Djie TV Online belum terpasang. Coba lagi dari Sumber TV."));
            });
        });
        choice(col, T.s("Nanti saja"), () -> { });
        showPanel(0, true);
    }

    private static final int ASK_VPN = 7;

    /** Pemblokir iklan lewat DNS. Status dibaca dari keadaan yang sebenarnya, bukan dari pilihan yang tersimpan. */
    private void openShield() {
        if (!go(back, indexOf(back))) go(TABS, tab);
        String own = Shield.system(this);
        boolean on = Shield.running;
        String note;
        if (own != null) note = own.contains("adguard") ? T.s("Sudah menyala lewat setelan DNS di TV ini.") : T.s("TV ini memakai DNS pribadi lain, jadi pemblokir ini tidak bisa dipakai: ") + own;
        else if (on) note = T.s("Menyala. Iklan dan pelacak yang diblokir: ") + Shield.blocked.get();
        else note = T.s("Memblokir iklan dan pelacak di aplikasi dan situs lewat AdGuard DNS. Android akan meminta izin VPN; yang lewat hanya alamat situs, bukan isi tontonan.");
        LinearLayout col = openPanel(T.s("Blokir iklan"), note + "\n" + T.s("Iklan di dalam video YouTube tetap tampil."), 400);
        if (own == null) choice(col, T.s(on ? "Matikan" : "Nyalakan"), () -> { if (on) shield(false); else askShield(); });
        choice(col, T.s("Tutup"), () -> { });
        showPanel(0, true);
    }

    private void askShield() {
        Intent i;
        try { i = android.net.VpnService.prepare(this); } catch (RuntimeException e) { i = null; }
        if (i == null) { shield(true); return; }
        try { startActivityForResult(i, ASK_VPN); } catch (RuntimeException e) { Toast.makeText(this, T.s("TV ini tidak mendukung pemblokir iklan"), Toast.LENGTH_LONG).show(); }
    }

    private void shield(boolean on) {
        store.setShield(on);
        Shield.update(this, on);
        Toast.makeText(this, T.s(on ? "Pemblokir iklan menyala" : "Pemblokir iklan mati"), Toast.LENGTH_SHORT).show();
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == ASK_VPN && result == RESULT_OK) shield(true);
    }

    /** Pembuka hanya tampil sekali setiap TV dinyalakan. */
    private void openIntro() {
        if (intro != null) return;
        content.setVisibility(View.INVISIBLE);
        intro = new Intro(this, u, getString(R.string.app_name), T.s("Layar rumah yang teduh"),
                () -> { content.setVisibility(View.VISIBLE); enter(); if (section >= ROWS) go(section, indexOf(section)); },
                () -> { root.removeView(intro); intro = null; });
        root.addView(intro, new FrameLayout.LayoutParams(-1, -1));
    }

    private Intent component(String pkg, String cls) {
        return new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(pkg, cls.startsWith(".") ? pkg + cls : cls));
    }

    private LinearLayout glassLine(int o) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(o);
        l.setPadding(d(4), d(4), d(4), d(4));
        l.setClipChildren(false);
        l.setClipToPadding(false);
        l.setBackground(new Glass(d(40), Math.max(1, u), 0x38FFFFFF, 0x1FFFFFFF));
        return l;
    }

    private void addPill(LinearLayout parent, String s, int size, int px, int py, View.OnClickListener click) {
        TextView v = label(size, Color.WHITE, true);
        v.setText(s);
        v.setPadding(d(px), d(py), d(px), d(py));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        if (parent == buttons && parent.getChildCount() > 0) p.leftMargin = d(12);
        focusable(v, click, parent == tabs ? 0 : 0x40FFFFFF);
        parent.addView(v, p);
    }

    private void addTool(int icon, String name, Intent i) {
        if (getPackageManager().resolveActivity(i, 0) != null) addTool(icon, name, () -> leave(() -> launch(i)));
    }

    private void addTool(int icon, String name, Runnable r) {
        TextView v = label(15, Color.WHITE, true);
        v.setText(name);
        v.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.Drawable pic = getDrawable(icon);
        pic.setBounds(0, 0, d(20), d(20));
        v.setCompoundDrawables(pic, null, null, null);
        v.setCompoundDrawablePadding(d(13));
        v.setPadding(d(14), d(11), d(22), d(11));
        focusable(v, x -> r.run(), 0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(186), -2);
        if (side.getChildCount() > 0) p.topMargin = d(4);
        side.addView(v, p);
    }

    private void showSide(boolean on) {
        Spring.to(side, Spring.X, on ? 0 : -d(300), .5f, .84f);
        Spring.to(side, Spring.ALPHA, on ? 1 : 0, .35f, 1);
        Spring.to(shade, Spring.ALPHA, on ? 1 : 0, .45f, 1);
        Spring.to(handle, Spring.ALPHA, on ? 0 : 1, .3f, 1);
    }

    /** Tombol kaca yang berubah putih penuh saat dipilih, seperti di Apple TV. */
    private void focusable(View v, View.OnClickListener click, int rest) {
        v.setFocusable(true);
        v.setClickable(true);
        v.setDefaultFocusHighlightEnabled(false);
        v.setOnClickListener(click);
        v.setTag(rest);
        v.setOnFocusChangeListener((x, f) -> paint(x));
        paint(v);
    }

    private void paint(View v) {
        boolean f = v.isFocused();
        int rest = (int) v.getTag();
        v.setBackground(f ? new Glass(d(40), 0, 0xFFFFFFFF, 0xFFE9EBF0) : rest == 0 ? null : new Glass(d(40), Math.max(1, u), rest, rest));
        int ink = f ? 0xFF14161C : Color.WHITE;
        if (v instanceof TextView) { ((TextView) v).setTextColor(ink); ((TextView) v).setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(ink)); }
        float s = f && !choices.contains(v) ? 1.06f : 1;
        Spring.to(v, Spring.SCALE, s, .35f, .7f);
    }

    // ---------------------------------------------------------------- isi layar

    private void renderClock() {
        Date now = new Date();
        clock.setText(T.hour(now.getTime()));
        renderPrayer();
        if (calm != null) calm.update(store.place(), weather);
        date.setText(T.day(now.getTime()));
    }

    private void highlightTab() {
        for (int i = 0; i < tabs.getChildCount(); i++) {
            View v = tabs.getChildAt(i);
            v.setTag(i == tab ? 0x40FFFFFF : 0);
            paint(v);
        }
    }

    private void selectTab(int n) {
        int dir = Integer.signum(n - tab);
        tab = n;
        current = null;
        for (Line l : lines) l.index = 0;
        highlightTab();
        renderRows();
        // Rak baru meluncur masuk berurutan dari arah tab yang dipilih.
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            Spring.from(l.block, Spring.X, dir * d(90 + 50 * i), 0, .6f + .08f * i, .85f);
        }
    }

    private static final String TV = "com.serambi.tv";

    private void renderRows() {
        if (apps.isEmpty()) return;
        Set<String> hidden = store.hidden();
        List<String> pins = store.pins();
        List<App> list = new ArrayList<>();
        Set<String> kidApps = store.kidApps();
        for (App a : apps) {
            a.lastOpened = store.lastOpened(a.pkg());
            boolean in = kids ? kidApps.contains(a.pkg()) : tab == 4 || !hidden.contains(a.pkg())
                    && (tab == 0 || tab == 1 && a.category == App.TONTONAN || tab == 2 && a.category == App.GAME || tab == 3 && a.category == App.MUSIK);
            if (in) list.add(a);
        }
        Collections.sort(list, (a, b) -> {
            int pa = pins.indexOf(a.pkg()), pb = pins.indexOf(b.pkg());
            if (pa != pb) return pa < 0 ? 1 : pb < 0 ? -1 : pa - pb;
            if (a.category != b.category) return a.category - b.category;
            return a.label.compareToIgnoreCase(b.label);
        });
        // Di Beranda urutannya: yang disematkan, Djie TV Online, lalu yang paling sering terakhir dibuka.
        if (tab == 0) Collections.sort(list, (a, b) -> {
            int pa = pins.indexOf(a.pkg()), pb = pins.indexOf(b.pkg());
            if (pa != pb) return pa < 0 ? 1 : pb < 0 ? -1 : pa - pb;
            boolean ta = a.pkg().equals(TV), tb = b.pkg().equals(TV);
            if (ta != tb) return ta ? -1 : 1;
            return Long.compare(b.lastOpened, a.lastOpened);
        });
        // Baris atas tab lain: yang terakhir dibuka dulu, sisanya tontonan, musik, dan game.
        List<App> top = new ArrayList<>(list);
        top.removeIf(a -> a.category == App.ALAT && a.lastOpened == 0 && !pins.contains(a.pkg()));
        Collections.sort(top, (a, b) -> Long.compare(b.lastOpened, a.lastOpened));
        if (top.size() > 8) top = top.subList(0, 8);

        List<Integer> kept = new ArrayList<>();
        for (Line l : lines) kept.add(l.index);
        int keptRow = section - ROWS;
        // Selama belum ada tombol ditekan, pilihan tetap di awal walau isinya baru datang.
        Object keep = touched ? current : null;
        if (!touched) { kept.clear(); keptRow = 0; }
        stack.removeAllViews();
        lines.clear();
        if (tab == 0) {
            List<Film> mine = kids ? kidList : forYou();
            if (!mine.isEmpty()) { addFilms(T.s(kids ? "Pilihan untukmu" : "Untukmu"), mine, false); lines.get(0).calm = true; }
            if (!list.isEmpty() || !kids) addApps(T.s("Aplikasi"), list, false);
        } else if (tab != 4) addApps(T.s(TAB_NAMES[tab]), top, true);
        if (tab <= 1 && !kids) {
            addFilms(T.s("TV online  ·  sedang siaran"), live);
            for (int i = 0; i < shelves.size() && i < (tab == 0 ? 4 : 10); i++) addFilms(shelves.get(i).title, shelves.get(i).films);
            addFilms(T.s("Film populer"), charts.get(Films.POPULAR));
            addFilms(T.s("Film anak & keluarga"), charts.get(Films.FAMILY));
            if (tab == 1) {
                addFilms(T.s("Film aksi"), charts.get(Films.ACTION));
                addFilms(T.s("Film komedi"), charts.get(Films.COMEDY));
            }
        }
        if (tab > 1 || tab == 1 && top.size() < list.size()) addApps(tab == 4 ? T.s("Aplikasi") : T.s("Semua ") + T.s(TAB_NAMES[tab]).toLowerCase(ID), list, false);
        empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < lines.size() && i < kept.size(); i++) lines.get(i).index = kept.get(i);

        // Isi baru bisa datang kapan saja; pilihan pengguna harus tetap di tempatnya.
        current = null;
        int at = Math.max(0, Math.min(lines.size() - 1, keptRow));
        for (int i = 0; i < lines.size() && keep != null; i++) {
            int j = find(lines.get(i), keep);
            if (j >= 0 && (current == null || i == keptRow)) { at = i; lines.get(i).index = j; current = keep; }
        }
        if (current == null && !lines.isEmpty()) current = tile(lines.get(at), lines.get(at).index).item;
        renderHero(shown());
        if (menu.getVisibility() != View.VISIBLE) {
            if (section >= ROWS) { if (!go(ROWS + at, lines.isEmpty() ? 0 : lines.get(at).index)) go(TABS, tab); }
            else place(0);
        } else place(at);
    }

    /** Campuran tontonan dari semua aplikasi, bergiliran, supaya tidak dikuasai satu aplikasi. */
    private List<Film> forYou() {
        List<List<Film>> from = new ArrayList<>(), later = new ArrayList<>();
        for (Shelf x : shelves) (x.films.isEmpty() || !"com.google.android.youtube.tv".equals(x.films.get(0).pkg) ? from : later).add(x.films);
        List<Film> out = new ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        if (from.isEmpty()) from = later;
        for (int i = 0; i < 15 && out.size() < 16; i++) for (List<Film> l : from) if (i < l.size() && out.size() < 16 && seen.add(l.get(i).title.toLowerCase(ID))) out.add(l.get(i));
        List<Film> chart = charts.get(Films.POPULAR);
        for (int i = 0; chart != null && i < chart.size() && out.size() < 12; i++) if (seen.add(chart.get(i).title.toLowerCase(ID))) out.add(chart.get(i));
        // Setiap dua film diselingi satu saluran TV online.
        for (int i = 0, at = 2; i < live.size() && i < 8 && at <= out.size(); i++, at += 3) out.add(at, live.get(i));
        return out;
    }

    /** Yang ditampilkan panel besar untuk pilihan sekarang; null berarti waktu shalat. */
    private Object shown() {
        return cinema ? current : null;
    }

    /** Satu irama, 25 kali per detik, untuk langit, masjid, dan ikon yang mengambang. Hanya baris yang terlihat yang digerakkan. */
    private void floatIcons() {
        ui.removeCallbacks(floating);
        if (!resumed || ring != null || calm != null) return;
        if (intro != null) { ui.postDelayed(floating, 200); return; }
        drift += .04f;
        // Saat remote ditekan, tenaga GPU diutamakan untuk gerakan menu.
        if (android.os.SystemClock.uptimeMillis() - pressed > 450) {
            backdrop.beat(.04f);
            if ((beats++ & 1) == 0) stage.beat();
        }
        for (Line l : lines) {
            float y = l.block.getTranslationY();
            if (l.block.getAlpha() < .1f || y > d(top ? 170 : 216) || !(l.row.line.getChildAt(0) instanceof Tile) || !(((Tile) l.row.line.getChildAt(0)).item instanceof App) || !l.icons) continue;
            for (int i = 0; i < l.row.line.getChildCount(); i++) {
                View v = l.row.line.getChildAt(i);
                int x = v.getLeft() - l.row.getScrollX();
                if (x > -v.getWidth() && x < l.row.getWidth()) ((Tile) v).drift(drift, i);
            }
        }
        ui.postDelayed(floating, 40);
    }

    private static Tile tile(Line l, int i) { return (Tile) l.row.line.getChildAt(Math.max(0, Math.min(l.row.line.getChildCount() - 1, i))); }

    private static int find(Line l, Object o) {
        for (int i = 0; i < l.row.line.getChildCount(); i++) if (((Tile) l.row.line.getChildAt(i)).item == o) return i;
        return -1;
    }

    private Line addLine(String name, float h) {
        Line l = new Line();
        l.block = new FrameLayout(this);
        l.block.setClipChildren(false);
        l.block.forceHasOverlappingRendering(false);
        TextView t = label(14, 0xE6FFFFFF, true);
        t.setText(name);
        t.setSingleLine();
        l.head = t;
        l.name = name;
        put(l.block, t, 12, 0, 700, 20);
        l.row = new Row(this, d(12), d(14));
        l.row.forceHasOverlappingRendering(false);
        l.row.line.forceHasOverlappingRendering(false);
        put(l.block, l.row, 0, 9, 960 - L + 12, h + 28);
        l.height = h + 35;
        l.y = lines.isEmpty() ? 0 : lines.get(lines.size() - 1).y + lines.get(lines.size() - 1).height;
        put(stack, l.block, 0, 0, 960 - L + 12, h + 40);
        Spring.set(l.block, Spring.Y, d(l.y));
        lines.add(l);
        return l;
    }

    private void addTile(Line l, Tile t, float w, float h) {
        t.setOnClickListener(v -> open(t.item));
        t.setOnLongClickListener(v -> { openMenu(t.item); return true; });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(w), d(h));
        p.rightMargin = d(w == h ? 24 : 14);
        l.row.line.addView(t, p);
    }

    private void addApps(String name, List<App> list, boolean wide) {
        if (list.isEmpty()) return;
        Line l = addLine(name, wide ? 82 : 78);
        // Ruang untuk nama di bawah ikon.
        if (!wide) {
            l.icons = true;
            l.height += 22;
            l.row.line.setPadding(d(12), d(14), d(12), d(14 + 24));
            l.row.getLayoutParams().height += d(24);
            l.block.getLayoutParams().height += d(24);
        }
        for (App a : list) addTile(l, new Tile(this, a, a.label, wide ? Tile.WIDE : Tile.ICON, wide ? a.wideCard : a.iconCard, u), wide ? 146 : 78, wide ? 82 : 78);
    }

    private void addFilms(String name, List<Film> list) { if (list != null && !list.isEmpty()) addFilms(name, list, list.get(0).ratio < 1.2f); }

    private void addFilms(String name, List<Film> list, boolean tall) {
        float h = tall ? 120 : 104;
        Line l = addLine(name, h);
        for (Film f : list) {
            float w = Math.max(80, Math.min(196, h * f.ratio));
            Bitmap ready = films.memory.get(f.small());
            Tile t = new Tile(this, f, f.title, Tile.POSTER, ready, u);
            addTile(l, t, w, h);
            if (ready == null) net.execute(() -> {
                try {
                    if (!t.isAttachedToWindow() && films.memory.get(f.small()) != null) return;
                    Bitmap b = Tile.bake(films.image(f.small(), true, d(Math.min(w, h))), Tile.POSTER, 0, d(w), d(h), u, f.progress);
                    films.memory.put(f.small(), b);
                    ui.post(() -> t.setCard(b));
                } catch (Exception | OutOfMemoryError ignored) { }
            });
        }
    }

    /** Bilah atas menghilang saat rak digulir ke bawah, dan semua isi naik mengisi tempatnya. */
    private void showTop(boolean on) {
        if (on == top) return;
        top = on;
        for (View v : new View[]{tabsPill, kidLabel, date, clock, who}) {
            Spring.to(v, Spring.Y, on ? 0 : -d(76), .55f, .86f);
            Spring.to(v, Spring.ALPHA, on ? 1 : 0, .4f, 1);
        }
        for (View v : new View[]{prayerBox, hero, stack}) Spring.to(v, Spring.Y, lift(), .6f, .86f);
    }

    private float lift() { return top ? 0 : -d(46); }

    /** Menggeser rak supaya baris terpilih di atas; baris yang lewat memudar ke belakang. */
    private void place(int at) {
        showTop(section < ROWS || at <= 0);
        if (lines.isEmpty()) return;
        Line last = lines.get(lines.size() - 1);
        float shift = Math.min(lines.get(Math.max(0, at)).y, Math.max(0, last.y + last.height - (top ? 160 : 206)));
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            float y = l.y - shift;
            boolean gone = y < -1;
            Spring.to(l.block, Spring.Y, d(gone ? Math.max(y, -60) : y), .55f, .86f);
            Spring.to(l.block, Spring.ALPHA, gone ? 0 : 1, .35f, 1);
            Spring.to(l.block, Spring.SCALE, gone ? .94f : 1, .5f, .9f);
        }
    }

    private void renderPrayer() {
        City c = store.place();
        long now = System.currentTimeMillis();
        if (weather != null && (c == null || !c.name.equals(weather.city))) weather = null;
        prayer.set(c, weather);
        boolean ringing = AdzanService.playing >= 0;
        count.setVisibility(c == null || ringing ? View.INVISIBLE : View.VISIBLE);
        int period = Sky.MALAM, gloom = weather != null && weather.fresh() ? weather.gloom() : 0;
        if (c != null) {
            long[] n = Adzan.next(c, now), t = Prayer.times(c, now);
            long from = Prayer.times(c, now - 86400_000L)[Prayer.ISYA];
            for (int i = 0; i < 6; i++) if (i != Prayer.TERBIT && t[i] <= now) from = t[i];
            count.set(from, n[1]);
            period = Sky.period(t, now);
            loadWeather(c);
            int sky = weather != null && weather.fresh() ? weather.kind : Weather.PARTLY;
            stage.setMood(view(now, from, n[1], sky, period), sky, period, gloom);
        }
        paintSky(period, gloom);
    }

    /** Masjid tampil menjelang dan sesudah adzan; selebihnya berganti tiap sepuluh menit, dipilih yang cocok dengan cuaca. */
    private int view(long now, long last, long next, int sky, int period) {
        if (store.view() > 0) return store.view() - 1;
        if (next - now < 30 * 60_000L || now - last < 15 * 60_000L) return Diorama.MASJID;
        int[] list = sky >= Weather.DRIZZLE ? new int[]{Diorama.RUMAH, Diorama.PANTAI, Diorama.MASJID}
                : period == Sky.MALAM ? new int[]{Diorama.KEMAH, Diorama.DANAU, Diorama.RUMAH, Diorama.PANTAI, Diorama.MASJID}
                : new int[]{Diorama.DANAU, Diorama.RUMAH, Diorama.PANTAI, Diorama.KEMAH, Diorama.MASJID};
        return list[(int) (now / 600_000L % list.length)];
    }

    /** Pemandangan dan kaca dilukis di latar belakang, hanya saat suasananya berganti. */
    private void paintSky(int period, int gloom) {
        int want = period * 10 + gloom, w = prayer.getWidth(), h = prayer.getHeight(), sw = root.getWidth(), sh = root.getHeight();
        if (want == mood || w == 0 || bg.isShutdown()) return;
        mood = want;
        heroNet.execute(() -> {
            Bitmap scene = Sky.scene(period, gloom), clouds = Sky.clouds(period, gloom);
            Bitmap plate = PrayerPane.plate(scene, d(L), d(70), w, h, sw, sh, u);
            ui.post(() -> {
                prayer.setPlate(plate, period == Sky.MALAM || period == Sky.FAJAR);
                backdrop.setSky(scene, clouds, gloom, gloom == 0 && (period == Sky.MALAM || period == Sky.FAJAR));
                if (hero.getTag() == PRAYER) backdrop.showSky();
            });
        });
    }

    private void loadWeather(City c) {
        long now = System.currentTimeMillis();
        if (now - weatherTry < (weather == null ? 60_000L : 25 * 60_000L) || net.isShutdown()) return;
        weatherTry = now;
        net.execute(() -> {
            try {
                Weather w = Weather.load(films, c);
                ui.post(() -> { if (!isDestroyed()) { weather = w; renderPrayer(); } });
            } catch (Exception ignored) { }
        });
    }

    private boolean big() { return hero.getTag() == PRAYER || hero.getTag() == null; }

    /** Film menampilkan keterangannya; selain itu panel besar berisi waktu shalat. */
    private void renderHero(Object o) {
        boolean film = o instanceof Film;
        Object want = film ? o : PRAYER;
        if (hero.getTag() == want) return;
        boolean flip = !film || hero.getTag() == PRAYER || hero.getTag() == null;
        hero.setTag(want);
        wanted = want;
        if (flip) {
            if (!film && section == HERO) go(HERO, 0);
            hero.setVisibility(film ? View.VISIBLE : View.INVISIBLE);
            prayerBox.setVisibility(film ? View.INVISIBLE : View.VISIBLE);
            View in = film ? hero : prayerBox;
            Spring.from(in, Spring.ALPHA, 0, 1, .45f, 1);
            Spring.from(in, Spring.SCALE, film ? 1.04f : .95f, 1, .6f, .8f);
            count.setAwake(resumed && !film);
            stage.setAwake(resumed && !film);
        }
        if (!film) {
            backdrop.showSky();
            return;
        }
        Film f = (Film) o;
        ((TextView) buttons.getChildAt(0)).setText(f.chart ? T.s("Lihat film") : T.s("Tonton"));
        ((TextView) buttons.getChildAt(1)).setText(f.chart ? "Trailer" : "Info");
        chip.setText(f.meta());
        title.setText(f.title);
        sub.setText(f.summary);
        heroNet.execute(() -> {
            if (wanted != f) return;
            try {
                Bitmap b = Art.cinema(films.image(f.large(), false, 420));
                ui.post(() -> {
                    if (wanted != f) return;
                    // Film pertama membesar dari kartunya; berikutnya cukup saling melebur.
                    android.graphics.RectF start = null;
                    View card = getCurrentFocus();
                    if (flip && card instanceof Tile) {
                        int[] at = new int[2];
                        card.getLocationInWindow(at);
                        start = new android.graphics.RectF(at[0], at[1], at[0] + card.getWidth() * card.getScaleX(), at[1] + card.getHeight() * card.getScaleY());
                    }
                    backdrop.show(b, start);
                });
            } catch (Exception | OutOfMemoryError ignored) { }
        });
        View[] v = {chip, title, sub};
        for (int i = 0; i < v.length; i++) {
            Spring.from(v[i], Spring.ALPHA, 0, 1, .45f + .1f * i, 1);
            Spring.from(v[i], Spring.Y, d(10 + 5 * i), 0, .5f + .07f * i, .85f);
        }
    }

    /** Semua bagian muncul dari kejauhan secara berurutan, seperti jendela di Vision Pro. */
    private void enter() {
        Spring.from(content, Spring.SCALE, .93f, 1, .7f, .82f);
        Spring.from(content, Spring.ALPHA, 0, 1, .5f, 1);
        if (top) Spring.from(tabsPill, Spring.Y, -d(26), 0, .75f, .75f);
        Spring.from(stack, Spring.Y, d(46) + lift(), lift(), .85f, .82f);
    }

    /** Kartu yang dibuka mendekat ke penonton, sisanya mundur, lalu aplikasinya tampil. */
    private void leave(Runnable then) {
        if (busy) return;
        busy = true;
        Spring.to(content, Spring.SCALE, 1.1f, .5f, 1);
        Spring.to(content, Spring.ALPHA, 0, .32f, 1);
        ui.postDelayed(then, 190);
        // Bila layar lain ternyata tidak muncul, kembalikan tampilan.
        ui.postDelayed(() -> { if (busy && resumed) { busy = false; enter(); } }, 2600);
    }

    /** Setelah lama dibiarkan di sebuah film, panel besar kembali menampilkan waktu shalat. */
    private void waitIdle() {
        ui.removeCallbacks(idle);
        ui.postDelayed(idle, 60000);
        ui.removeCallbacks(rest);
        ui.postDelayed(rest, CALM_AFTER);
    }

    // ---------------------------------------------------------------- membuka aplikasi

    private void open(Object o) {
        if (o instanceof App) {
            App a = (App) o;
            if (a.missing) { openOnline(); return; }
            leave(() -> {
                Intent i = new Intent(Intent.ACTION_MAIN)
                        .addCategory(a.leanback ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER)
                        .setComponent(a.name);
                // Djie TV Online hanya menampilkan saluran anak bila dibuka dari mode anak.
                if (a.pkg().equals(TV)) i.putExtra("anak", kids);
                if (launch(i)) store.opened(a.pkg());
            });
        } else if (o instanceof Film) {
            Film f = (Film) o;
            if (f.chart) openMenu(f); else leave(() -> watch(f));
        }
    }

    /** Membuka tontonan titipan aplikasi, hanya bila tujuannya memang aplikasi pemiliknya. */
    private void watch(Film f) {
        try {
            Intent i = Intent.parseUri(f.intent, Intent.URI_INTENT_SCHEME);
            i.setSelector(null);
            if (i.getComponent() == null || !f.pkg.equals(i.getComponent().getPackageName())) { i.setComponent(null); i.setPackage(f.pkg); }
            i.setFlags(0);
            if (f.pkg.equals(TV)) i.putExtra("anak", kids);
            if (launch(i)) store.opened(f.pkg);
        } catch (java.net.URISyntaxException e) { search(f); }
    }

    /** Pencarian Google TV menolak launcher lain, jadi dipakai JustWatch: daftar layanan yang menayangkan film. */
    private void search(Film f) {
        Uri q = Uri.parse("https://www.justwatch.com/id/search").buildUpon().appendQueryParameter("q", f.title).build();
        launch(new Intent(Intent.ACTION_VIEW, q).setPackage("com.tcl.browser"));
    }

    private void trailer(Film f) {
        Uri q = Uri.parse("https://www.youtube.com/results").buildUpon().appendQueryParameter("search_query", f.title + " " + f.year + " trailer").build();
        launch(new Intent(Intent.ACTION_VIEW, q).setPackage("com.google.android.youtube.tv"));
    }

    private boolean launch(Intent i) {
        try {
            startActivity(new Intent(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            return true;
        } catch (RuntimeException e) {
            busy = false;
            enter();
            Toast.makeText(this, T.s("Aplikasi ini tidak bisa dibuka"), Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    // ---------------------------------------------------------------- menu opsi

    private void buildMenu() {
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(0x99000000);
        f.setClickable(true);
        f.setOnClickListener(v -> closeMenu());
        panel = new FrameLayout(this);
        panel.setClickable(true);
        panel.setClipChildren(false);
        panel.setBackground(new Glass(d(30), Math.max(1, u), 0xF2343945, 0xF2262A34));
        f.addView(panel, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        f.setVisibility(View.GONE);
        menu = f;
        root.addView(f, new FrameLayout.LayoutParams(-1, -1));
    }

    private void openMenu(Object o) {
        if (o == null || busy || kids && !(o instanceof Film)) return;
        pad = null;
        columns = 0;
        panel.removeAllViews();
        panel.setLayoutParams(new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        choices.clear();
        across = false;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        if (o instanceof App) {
            App a = (App) o;
            TextView h = label(18, Color.WHITE, true);
            h.setText(a.label);
            h.setPadding(d(14), 0, d(14), d(10));
            col.addView(h);
            choice(col, T.s("Buka"), () -> open(a));
            choice(col, store.pins().contains(a.pkg()) ? T.s("Lepas dari depan") : T.s("Taruh di depan"), () -> { store.togglePin(a.pkg()); renderRows(); });
            choice(col, store.hidden().contains(a.pkg()) ? T.s("Tampilkan lagi") : T.s("Sembunyikan dari Beranda"), () -> { store.toggleHidden(a.pkg()); renderRows(); });
            if (!a.missing) choice(col, T.s("Info aplikasi"), () -> launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg()))));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(d(300), -2);
            p.setMargins(d(14), d(18), d(14), d(14));
            panel.addView(col, p);
        } else {
            Film f = (Film) o;
            boolean tall = f.ratio < 1.2f;
            ImageView pic = new ImageView(this);
            pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Bitmap b = films.memory.get(f.small());
            if (b != null) pic.setBackground(new RoundArt(b, d(16)));
            put(panel, pic, 22, 22, tall ? 176 : 280, tall ? 264 : 158);
            TextView h = label(24, Color.WHITE, true);
            h.setText(f.title);
            h.setMaxLines(2);
            h.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(h);
            TextView m = label(12, 0xB3FFFFFF, false);
            m.setText(f.meta());
            m.setPadding(0, d(6), 0, d(8));
            col.addView(m);
            TextView s = label(13, 0xD9FFFFFF, false);
            s.setText(f.summary);
            s.setMaxLines(6);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setLineSpacing(0, 1.15f);
            s.setPadding(0, 0, 0, d(12));
            col.addView(s);
            if (!f.chart) choice(col, T.s("Tonton di ") + f.app, () -> leave(() -> watch(f)));
            boolean clip = "com.google.android.youtube.tv".equals(f.pkg);
            if (!f.chart && !kids && (!f.live || f.kid)) choice(col, store.kidFilm(f) ? T.s("Hapus dari mode anak") : T.s("Boleh di mode anak"), () -> store.toggleKidFilm(f));
            if (!clip && !kids && !f.live) choice(col, T.s("Cari tempat nonton"), () -> leave(() -> search(f)));
            if (!clip && !kids && !f.live) choice(col, T.s("Lihat trailer di YouTube"), () -> leave(() -> trailer(f)));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(d(360), -2, Gravity.CENTER_VERTICAL);
            p.setMargins(d(tall ? 220 : 324), d(22), d(24), d(22));
            panel.addView(col, p);
        }
        menu.setVisibility(View.VISIBLE);
        Spring.from(menu, Spring.ALPHA, 0, 1, .3f, 1);
        Spring.from(panel, Spring.SCALE, .86f, 1, .45f, .72f);
        Spring.to(content, Spring.SCALE, .95f, .5f, .9f);
        choices.get(0).requestFocus();
    }

    private LinearLayout openPanel(String head, String note, float width) {
        pad = null;
        columns = 0;
        panel.removeAllViews();
        panel.setLayoutParams(new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        choices.clear();
        across = false;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        TextView h = label(18, Color.WHITE, true);
        h.setText(head);
        h.setPadding(d(14), 0, d(14), d(note == null ? 10 : 4));
        col.addView(h);
        if (note != null) {
            TextView n = label(12, 0xB3FFFFFF, false);
            n.setText(note);
            n.setPadding(d(14), 0, d(14), d(10));
            col.addView(n);
        }
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(d(width), -2);
        p.setMargins(d(14), d(18), d(14), d(14));
        panel.addView(col, p);
        return col;
    }

    private void showPanel(int focus, boolean animate) {
        menu.setVisibility(View.VISIBLE);
        if (animate) {
            Spring.from(menu, Spring.ALPHA, 0, 1, .3f, 1);
            Spring.from(panel, Spring.SCALE, .86f, 1, .45f, .72f);
            Spring.to(content, Spring.SCALE, .95f, .5f, .9f);
        }
        choices.get(focus).requestFocus();
    }

    private void openPrayer(int focus) {
        boolean open = menu.getVisibility() == View.VISIBLE;
        LinearLayout col = openPanel(T.s("Waktu shalat"), T.s("Ukuran Kemenag  ·  Cuaca dari Open-Meteo.com"), 320);
        choice(col, T.s("Lokasi: ") + store.city(), this::openCities);
        String[] sounds = {T.s("Adzan"), T.s("Nada lembut"), T.s("Mati")};
        // Pilihan "Adzan" hanya ada bila rekamannya sudah ditanam di aplikasi.
        boolean voice = AdzanService.hasAdzan(this) != 0;
        int now = voice ? store.sound() : Math.max(Store.TONE, store.sound());
        choice(col, T.s("Suara: ") + sounds[now], () -> { store.setSound(now == Store.MUTE && !voice ? Store.TONE : (now + 1) % 3); openPrayer(1); });
        int[] five = {Prayer.SUBUH, Prayer.DZUHUR, Prayer.ASHAR, Prayer.MAGHRIB, Prayer.ISYA};
        for (int i = 0; i < 5; i++) {
            int p = five[i], at = 2 + i;
            choice(col, Prayer.name(p) + (store.rings(p) ? T.s(": berbunyi") : T.s(": diam")), () -> { store.toggleRing(p); openPrayer(at); });
        }
        String[] views = {T.s("Bergantian"), T.s("Masjid"), T.s("Rumah hangat"), T.s("Perahu di danau"), T.s("Mercusuar"), T.s("Kemah")};
        choice(col, T.s("Pemandangan: ") + views[store.view()], () -> { store.setView((store.view() + 1) % views.length); renderPrayer(); openPrayer(7); });
        choice(col, T.s("Coba suaranya"), () -> { AdzanService.play(this, (int) Adzan.next(store.place(), System.currentTimeMillis())[0]); });
        showPanel(focus, !open);
    }

    private void openCities() {
        LinearLayout col = openPanel(T.s("Lokasi waktu shalat"), T.s("Kanan dan kiri untuk melompat lebih cepat di daftar"), 340);
        choice(col, T.s("Pakai lokasi saat ini"), this::askLocation);
        choice(col, T.s("Ketik nama tempat"), this::openSearch);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        scroll.setClipBounds(new android.graphics.Rect(0, 0, d(340), d(264)));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, d(264)));
        for (City c : City.ALL) choice(list, c.name, () -> usePlace(c));
        showPanel(0, true);
    }

    private void usePlace(City c) {
        store.setPlace(c);
        Adzan.schedule(this);
        weather = null;
        weatherTry = 0;
        renderPrayer();
        openPrayer(0);
    }

    // Lokasi saat ini: perkiraan dari jaringan WiFi, hanya dibaca saat tombolnya ditekan.

    private void askLocation() {
        if (checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate();
        else requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION}, 2);
    }

    private void locate() {
        android.location.LocationManager lm = getSystemService(android.location.LocationManager.class);
        String provider = lm.isProviderEnabled("network") ? "network" : lm.isProviderEnabled("fused") ? "fused" : null;
        if (provider == null || android.os.Build.VERSION.SDK_INT < 30) { noLocation(); return; }
        android.os.CancellationSignal stop = new android.os.CancellationSignal();
        boolean[] done = {false};
        LinearLayout col = openPanel(T.s("Mencari lokasi..."), T.s("Biasanya beberapa detik"), 320);
        choice(col, T.s("Batal"), () -> { done[0] = true; stop.cancel(); });
        showPanel(0, true);
        java.util.function.Consumer<android.location.Location> found = l -> {
            if (done[0]) return;
            done[0] = true;
            if (l == null) noLocation(); else confirmPlace(l.getLatitude(), l.getLongitude());
        };
        try {
            lm.getCurrentLocation(provider, stop, getMainExecutor(), found);
            ui.postDelayed(() -> { if (!done[0]) { stop.cancel(); found.accept(lm.getLastKnownLocation(provider)); } }, 20000);
        } catch (SecurityException e) { found.accept(null); }
    }

    private void confirmPlace(double lat, double lng) {
        City near = City.nearest(lat, lng);
        double km = near.km(lat, lng);
        int zone = Math.max(7, Math.min(9, java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 3600_000));
        City here = new City(km < 12 ? near.name : T.s("Dekat ") + near.name, Math.round(lat * 100) / 100.0, Math.round(lng * 100) / 100.0, zone);
        LinearLayout col = openPanel(here.name, km < 12 ? T.s("Lokasi TV diperkirakan di sini. Benar?") : T.s("Sekitar ") + Math.round(km) + T.s(" km dari ") + near.name + T.s(". Benar?"), 340);
        choice(col, T.s("Benar, pakai lokasi ini"), () -> usePlace(here));
        choice(col, T.s("Bukan, ketik nama tempat"), this::openSearch);
        showPanel(0, true);
    }

    private void noLocation() {
        LinearLayout col = openPanel(T.s("Lokasi belum ketemu"), T.s("Ketik nama tempatnya saja, hasilnya sama tepat"), 340);
        choice(col, T.s("Ketik nama tempat"), this::openSearch);
        choice(col, T.s("Pilih dari daftar"), this::openCities);
        showPanel(0, true);
    }

    private void openSearch() {
        LinearLayout col = openPanel(T.s("Ketik nama tempat"), T.s("Kota, kecamatan, atau desa, lalu tekan Cari di papan ketik"), 460);
        android.widget.EditText box = field(col, T.s("Contoh: Rantau"), "");
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        col.addView(results);
        typed(box, typed -> {
            net.execute(() -> {
                Map<String, City> found = Places.search(films, typed);
                ui.post(() -> {
                    if (!box.isAttachedToWindow()) return;
                    results.removeAllViews();
                    choices.subList(1, choices.size()).clear();
                    for (Map.Entry<String, City> x : found.entrySet()) choice(results, x.getKey(), () -> usePlace(x.getValue()));
                    if (found.isEmpty()) {
                        TextView none = label(13, 0xCCFFFFFF, false);
                        none.setText(T.s("Tidak ketemu. Coba nama lain, atau cek internet TV."));
                        none.setPadding(d(14), d(6), d(14), d(6));
                        results.addView(none);
                    } else choices.get(1).requestFocus();
                });
            });
        });
    }

    private android.widget.EditText field(LinearLayout col, String hint, String value) {
        // Panel di atas supaya tidak tertutup papan ketik.
        panel.setLayoutParams(new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        ((FrameLayout.LayoutParams) panel.getLayoutParams()).topMargin = d(16);
        android.widget.EditText box = new android.widget.EditText(this);
        box.setSingleLine();
        box.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        box.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 17 * u);
        box.setTextColor(Color.WHITE);
        box.setHint(hint);
        box.setText(value);
        box.setSelection(value.length());
        box.setHintTextColor(0x80FFFFFF);
        box.setPadding(d(16), d(11), d(16), d(11));
        box.setBackground(new Glass(d(40), Math.max(1, u), 0x40FFFFFF, 0x2EFFFFFF));
        choices.add(box);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = d(8);
        col.addView(box, p);
        return box;
    }

    private void typed(android.widget.EditText box, java.util.function.Consumer<String> done) {
        android.view.inputmethod.InputMethodManager im = getSystemService(android.view.inputmethod.InputMethodManager.class);
        box.setOnClickListener(v -> im.showSoftInput(box, 0));
        box.setOnEditorActionListener((v, action, e) -> {
            if (e != null && e.getAction() != KeyEvent.ACTION_DOWN) return true;
            im.hideSoftInputFromWindow(box.getWindowToken(), 0);
            done.accept(box.getText().toString().trim());
            return true;
        });
        showPanel(0, true);
        box.postDelayed(() -> { if (box.isAttachedToWindow()) im.showSoftInput(box, 0); }, 350);
    }

    // ---------------------------------------------------------------- profil

    private void renderFace() { face.set(kids ? 5 : store.profileColor(store.profile())); }

    private String nameOf(int n) { String s = store.profileName(n); return s.isEmpty() ? T.s("Profil ") + (n + 1) : s; }

    // ---------------------------------------------------------------- pembaruan

    private static final String[] OURS = {"com.kaca.launcher", TV};
    private final Runnable news = () -> { if (!kids) Update.check(this, false, l -> offer(l, false), OURS); };

    /** Pemberitahuan versi baru; tidak pernah memotong adzan, mode cozy, atau menu yang sedang dibuka. */
    private void offer(List<Update.Item> l, boolean asked) {
        if (!resumed || kids || busy || ring != null || calm != null || intro != null) return;
        if (!asked && menu.getVisibility() == View.VISIBLE) return;
        if (l == null || l.isEmpty()) {
            LinearLayout col = openPanel(T.s(l == null ? "Belum bisa memeriksa" : "Sudah versi terbaru"), T.s(l == null ? "Periksa internet TV, lalu coba lagi." : "Kamu akan diberi tahu di sini bila ada yang baru."), 340);
            choice(col, T.s("Tutup"), () -> { });
            showPanel(0, true);
            return;
        }
        StringBuilder s = new StringBuilder();
        for (Update.Item i : l) s.append(s.length() > 0 ? "\n" : "").append(i.pkg.equals(TV) ? "Djie TV Online " : "Djie TV ").append(i.version).append(i.news.isEmpty() ? "" : "  ·  " + i.news);
        LinearLayout col = openPanel(T.s("Versi baru tersedia"), s.toString(), 400);
        // Djie TV Online didahulukan: memasang Djie TV sendiri akan memuat ulang layar ini.
        choice(col, T.s("Perbarui sekarang"), () -> upgrade(l.get(l.size() - 1)));
        choice(col, T.s("Nanti saja"), () -> Update.later(this, l));
        showPanel(0, true);
    }

    private void upgrade(Update.Item i) {
        Update.placed = null;
        download(i, T.s("Mengunduh pembaruan"), T.s("Pembaruan belum terpasang. Coba lagi dari menu profil."));
    }

    private void download(Update.Item i, String head, String bad) {
        LinearLayout col = openPanel(head, T.s("Android akan bertanya sebelum memasang."), 340);
        TextView p = label(22, Color.WHITE, true);
        p.setPadding(d(14), 0, d(14), d(10));
        p.setText("0%");
        col.addView(p);
        choice(col, T.s("Sembunyikan"), () -> { });
        showPanel(0, true);
        Runnable sad = () -> Toast.makeText(this, bad, Toast.LENGTH_LONG).show();
        Update.failed = sad;
        Update.install(this, i, n -> p.setText(n + "%"), ok -> { if (p.isAttachedToWindow()) closeMenu(); if (!ok) sad.run(); });
    }

    private void openProfiles() {
        int me = store.profile();
        List<Integer> all = store.profiles();
        LinearLayout col = openPanel(store.profileName(me).isEmpty() ? T.s("Profil") : T.s("Halo, ") + nameOf(me), T.s("Tiap profil punya urutan aplikasi sendiri"), 320);
        Face pic = new Face(this, u);
        pic.set(store.profileColor(me));
        pic.setFocusable(false);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(d(72), d(72));
        fp.leftMargin = d(10);
        fp.bottomMargin = d(8);
        col.addView(pic, 0, fp);
        for (int n : all) if (n != me) choice(col, T.s("Ganti ke ") + nameOf(n), () -> useProfile(n));
        choice(col, store.profileName(me).isEmpty() ? T.s("Beri nama profil ini") : T.s("Ubah nama"), () -> askName(T.s("Nama profil"), store.profileName(me), s -> store.setProfileName(me, s)));
        choice(col, T.s("Ganti foto"), this::openPhotos);
        if (all.size() < Store.MAX) choice(col, T.s("Tambah profil"), () -> askName(T.s("Nama profil baru"), "", s -> useProfile(store.addProfile(s))));
        choice(col, T.s("Mode anak"), () -> openKids(0));
        choice(col, T.s("Putar animasi pembuka"), this::openIntro);
        choice(col, T.s("Periksa pembaruan"), () -> { Toast.makeText(this, T.s("Memeriksa…"), Toast.LENGTH_SHORT).show(); Update.check(this, true, l -> offer(l, true), OURS); });
        if (all.size() > 1) choice(col, T.s("Hapus profil ini"), () -> {
            LinearLayout sure = openPanel(T.s("Hapus ") + nameOf(me) + "?", T.s("Urutan aplikasi di profil ini ikut terhapus"), 320);
            choice(sure, T.s("Batal"), () -> { });
            choice(sure, T.s("Hapus"), () -> { store.removeProfile(me); useProfile(store.profile()); });
            showPanel(0, true);
        });
        showPanel(0, true);
    }

    private void openPhotos() {
        LinearLayout col = openPanel(T.s("Pilih foto profil"), null, 560);
        LinearLayout line = new LinearLayout(this);
        line.setClipChildren(false);
        line.setClipToPadding(false);
        line.setPadding(d(6), d(6), d(6), d(8));
        for (int i = 0; i < Face.COUNT; i++) {
            int n = i;
            Face f = new Face(this, u);
            f.set(i);
            f.setOnClickListener(v -> { closeMenu(); store.setProfileColor(store.profile(), n); renderFace(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(80), d(80));
            p.rightMargin = d(12);
            line.addView(f, p);
            choices.add(f);
        }
        col.addView(line);
        across = true;
        showPanel(Math.floorMod(store.profileColor(store.profile()), Face.COUNT), true);
    }

    private void askName(String head, String value, java.util.function.Consumer<String> done) {
        LinearLayout col = openPanel(head, T.s("Ketik namanya, lalu tekan Cari di papan ketik"), 400);
        typed(field(col, T.s("Contoh: Ayah"), value), s -> { closeMenu(); if (!s.isEmpty()) { done.accept(s.length() > 20 ? s.substring(0, 20) : s); renderFace(); } });
    }

    private void useProfile(int n) {
        store.setProfile(n);
        renderFace();
        renderRows();
    }

    // ---------------------------------------------------------------- mode anak

    private void setKids(boolean on) {
        store.setKids(on);
        applyKids();
        Guard.update(this, on);
        tab = 0;
        current = null;
        cinema = false;
        for (Line l : lines) l.index = 0;
        highlightTab();
        renderRows();
        if (!go(ROWS, 0)) go(WHO, 0);
        enter();
    }

    private void applyKids() {
        kids = store.kids();
        kidList = store.kidFilms();
        tabsPill.setVisibility(kids ? View.GONE : View.VISIBLE);
        kidLabel.setVisibility(kids ? View.VISIBLE : View.GONE);
        handle.setVisibility(kids ? View.GONE : View.VISIBLE);
        renderFace();
    }

    /** Menjalankan sesuatu; saat mode anak menyala, PIN orang tua diminta dulu. */
    private void gate(Runnable r) {
        if (!kids) { r.run(); return; }
        askPin(r);
    }

    private void askPin(Runnable r) {
        openPin(T.s("PIN orang tua"), T.s("Masukkan 4 angka"), s -> {
            long now = android.os.SystemClock.elapsedRealtime();
            if (now < locked) return T.s("Terlalu banyak salah. Tunggu sebentar.");
            if (!store.checkPin(s)) {
                if (++misses >= 5) { misses = 0; locked = now + 30_000; }
                return T.s("PIN salah, coba lagi");
            }
            misses = 0;
            closeMenu();
            r.run();
            return null;
        });
    }

    private void newPin(Runnable then) {
        openPin(T.s("Buat PIN orang tua"), T.s("4 angka, untuk keluar dari mode anak"), a -> {
            openPin(T.s("Ulangi PIN"), T.s("Masukkan 4 angka yang sama"), b -> {
                if (!a.equals(b)) { newPin(then); return null; }
                store.setPin(a);
                closeMenu();
                then.run();
                return null;
            });
            return null;
        });
    }

    /** Papan angka untuk remote. Hasil null berarti selesai; selain itu pesan kesalahan. */
    private void openPin(String head, String note, java.util.function.Function<String, String> done) {
        LinearLayout col = openPanel(head, note, 250);
        TextView say = (TextView) col.getChildAt(1);
        TextView dots = label(26, Color.WHITE, true);
        dots.setGravity(Gravity.CENTER);
        dots.setText("○ ○ ○ ○");
        dots.setPadding(0, d(2), 0, d(12));
        col.addView(dots, new LinearLayout.LayoutParams(-1, -2));
        StringBuilder in = new StringBuilder();
        java.util.function.IntConsumer key = n -> {
            if (n < 0) { if (in.length() > 0) in.setLength(in.length() - 1); }
            else if (in.length() < 4) in.append(n);
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 4; i++) s.append(i > 0 ? " " : "").append(i < in.length() ? "●" : "○");
            dots.setText(s);
            if (in.length() < 4) return;
            String wrong = done.apply(in.toString());
            if (wrong == null) return;
            in.setLength(0);
            dots.setText("○ ○ ○ ○");
            say.setText(wrong);
        };
        String[] names = {"1", "2", "3", "4", "5", "6", "7", "8", "9", T.s("Hapus"), "0", T.s("Batal")};
        LinearLayout line = null;
        for (int i = 0; i < 12; i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(this);
                line.setClipChildren(false);
                col.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            int n = i < 9 ? i + 1 : i == 10 ? 0 : -1;
            boolean cancel = i == 11;
            TextView v = label(i == 9 || cancel ? 13 : 19, Color.WHITE, true);
            v.setText(names[i]);
            v.setGravity(Gravity.CENTER);
            choices.add(v);
            focusable(v, x -> { if (cancel) closeMenu(); else key.accept(n); }, 0x26FFFFFF);
            LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, d(42), 1);
            q.setMargins(d(4), d(4), d(4), d(4));
            line.addView(v, q);
        }
        columns = 3;
        pad = key;
        showPanel(4, true);
    }

    private void openKids(int focus) {
        if (!store.hasPin()) { newPin(() -> openKids(0)); return; }
        int apps = store.kidApps().size(), list = store.kidFilms().size();
        boolean guard = Guard.granted(this);
        LinearLayout col = openPanel(T.s("Mode anak"), T.s("Anak hanya melihat yang kamu pilih. Keluarnya memakai PIN."), 380);
        choice(col, T.s("Nyalakan mode anak"), () -> {
            if (apps + list > 0) { setKids(true); return; }
            Toast.makeText(this, T.s("Pilih dulu aplikasi untuk anak"), Toast.LENGTH_LONG).show();
            openKidApps(0);
        });
        choice(col, T.s("Aplikasi yang boleh: ") + apps, () -> openKidApps(0));
        choice(col, T.s("Film yang boleh: ") + list, this::openKidFilms);
        choice(col, T.s("Penjaga tombol remote: ") + (guard ? T.s("aktif") : T.s("belum diizinkan")), () -> launch(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        choice(col, T.s("Ganti PIN"), () -> askPin(() -> newPin(() -> openKids(0))));
        showPanel(focus, true);
    }

    private LinearLayout scrolling(LinearLayout col, float w, float h) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        scroll.setClipBounds(new android.graphics.Rect(0, 0, d(w), d(h)));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, d(h)));
        return list;
    }

    private void openKidApps(int focus) {
        LinearLayout col = openPanel(T.s("Aplikasi untuk anak"), T.s("Tekan OK untuk memberi atau mencabut. Kembali bila selesai."), 380);
        choice(col, T.s("Selesai"), () -> openKids(0));
        List<App> all = new ArrayList<>(apps);
        // Toko, setelan, dan peramban tidak pernah ditawarkan.
        all.removeIf(a -> a.category == App.ALAT || a.pkg().equals("com.tcl.browser"));
        Collections.sort(all, (a, b) -> a.label.compareToIgnoreCase(b.label));
        Set<String> ok = store.kidApps();
        LinearLayout list = scrolling(col, 380, 290);
        for (App a : all) {
            int at = choices.size();
            choice(list, (ok.contains(a.pkg()) ? "●   " : "○   ") + a.label, () -> { store.toggleKidApp(a.pkg()); openKidApps(at); });
        }
        showPanel(Math.min(focus, choices.size() - 1), focus == 0);
    }

    private void openKidFilms() {
        List<Film> all = store.kidFilms();
        LinearLayout col = openPanel(T.s("Film untuk anak"), all.isEmpty() ? T.s("Sorot film di Beranda, tekan Info, lalu pilih Boleh di mode anak.") : T.s("Tekan OK untuk mencabut film dari mode anak."), 420);
        choice(col, T.s("Selesai"), () -> openKids(0));
        if (!all.isEmpty()) {
            LinearLayout list = scrolling(col, 420, Math.min(290, 40 * all.size()));
            for (Film f : all) choice(list, "●   " + f.title + "  ·  " + f.app, () -> { store.toggleKidFilm(f); openKidFilms(); });
        }
        showPanel(0, true);
    }

    // ---------------------------------------------------------------- mode cozy

    /** Memilih suasana mode cozy dari gambar kecilnya. */
    private void pickCalm() {
        LinearLayout col = openPanel(T.s("Mode cozy"), T.s("Pilih suasana. Tampil juga sendiri saat TV didiamkan."), 720);
        columns = 4;
        android.widget.GridLayout grid = new android.widget.GridLayout(this);
        grid.setColumnCount(columns);
        grid.setClipChildren(false);
        int[] art = {R.drawable.cozy_0, R.drawable.cozy_1, R.drawable.cozy_2, R.drawable.cozy_3, R.drawable.cozy_4, R.drawable.cozy_5, R.drawable.cozy_6, R.drawable.cozy_7};
        for (int i = 0; i < Calm.STYLES; i++) {
            int n = i;
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setClipChildren(false);
            box.setFocusable(true);
            box.setClickable(true);
            box.setDefaultFocusHighlightEnabled(false);
            box.setId(View.generateViewId());
            ImageView pic = new ImageView(this);
            pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
            pic.setPadding(d(3), d(3), d(3), d(3));
            pic.setImageResource(art[i]);
            pic.setClipToOutline(true);
            pic.setBackground(new Glass(d(14), 0, 0x33FFFFFF, 0x26FFFFFF));
            box.addView(pic, new LinearLayout.LayoutParams(d(158), d(89)));
            TextView t = label(13, 0xCCFFFFFF, true);
            t.setText(T.s(Calm.NAMES[i]));
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, d(7), 0, 0);
            box.addView(t, new LinearLayout.LayoutParams(d(158), -2));
            box.setOnFocusChangeListener((v, f) -> {
                pic.setBackground(new Glass(d(14), 0, f ? 0xFFFFFFFF : 0x33FFFFFF, f ? 0xFFFFFFFF : 0x26FFFFFF));
                t.setTextColor(f ? Color.WHITE : 0xCCFFFFFF);
                Spring.to(v, Spring.SCALE, f ? 1.07f : 1, .35f, .7f);
            });
            box.setOnClickListener(v -> { store.setCalmStyle(n); openCalm(); });
            choices.add(box);
            android.widget.GridLayout.LayoutParams p = new android.widget.GridLayout.LayoutParams();
            p.setMargins(d(10), d(6), d(10), d(8));
            grid.addView(box, p);
        }
        col.addView(grid);
        showPanel(store.calmStyle(), true);
    }

    private void openCalm() {
        if (calm != null || ring != null) return;
        closeMenu();
        calm = new Calm(this, u, store.calmStyle());
        calm.update(store.place(), weather);
        calm.setAlpha(0);
        root.addView(calm, new FrameLayout.LayoutParams(-1, -1));
        Calm mine = calm;
        Spring.to(mine, Spring.ALPHA, 1, 1.4f, 1);
        ui.postDelayed(() -> { if (calm == mine) { content.setVisibility(View.INVISIBLE); backdrop.setVisibility(View.INVISIBLE); } }, 1600);
        backdrop.setAwake(false);
        sleepPanel();
        dimScreen(.12f);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ui.removeCallbacks(wake);
        ui.postDelayed(wake, CALM_MAX);
        int period = Math.max(0, mood / 10), gloom = Math.max(0, mood % 10);
        heroNet.execute(() -> { Bitmap b = Calm.paint(period, gloom); ui.post(() -> mine.setBack(b)); });
    }

    private void closeCalm() {
        if (calm == null) return;
        Calm old = calm;
        calm = null;
        old.stop();
        ui.removeCallbacks(wake);
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        dimScreen(-1);
        content.setVisibility(View.VISIBLE);
        backdrop.setVisibility(View.VISIBLE);
        Spring.to(old, Spring.ALPHA, 0, .5f, 1);
        ui.postDelayed(() -> root.removeView(old), 600);
        if (!resumed) return;
        backdrop.setAwake(true);
        count.setAwake(big());
        stage.setAwake(big());
        ui.post(floating);
        waitIdle();
        go(section, indexOf(section));
    }

    private void dimScreen(float v) {
        android.view.WindowManager.LayoutParams p = getWindow().getAttributes();
        p.screenBrightness = v;
        getWindow().setAttributes(p);
    }

    /** Adzan mulai atau selesai. Suasana hangat tampil penuh bila launcher sedang terlihat. */
    private void ringChanged() {
        renderPrayer();
        if (AdzanService.playing >= 0) { if (resumed) openRing(AdzanService.playing); }
        // Nada pendek tetap memberi waktu menikmati layarnya.
        else if (ring != null) ui.postDelayed(ringEnd, Math.max(0, 24000 - (System.currentTimeMillis() - ringSince)));
    }

    private void openRing(int p) {
        City c = store.place();
        if (c == null || ring != null) { ui.removeCallbacks(ringEnd); return; }
        closeMenu();
        closeCalm();
        ringSince = System.currentTimeMillis();
        int now = Sky.period(Prayer.times(c, ringSince), ringSince), period = now == Sky.SIANG ? Sky.SORE : now;
        FrameLayout mine = ring = new FrameLayout(this);
        mine.setClipChildren(false);
        // Tirai gelap menutup Beranda dulu, lalu terbuka saat panggung 3D siap.
        View curtain = new View(this);
        curtain.setBackgroundColor(0xFF0B0714);
        curtain.setAlpha(0);
        mine.addView(curtain, new FrameLayout.LayoutParams(-1, -1));
        root.addView(mine, new FrameLayout.LayoutParams(-1, -1));
        Spring.to(curtain, Spring.ALPHA, 1, .7f, 1);
        ui.postDelayed(() -> {
            if (ring != mine) return;
            content.setVisibility(View.INVISIBLE);
            backdrop.setAwake(false);
            backdrop.setVisibility(View.INVISIBLE);
            sleepPanel();
            mine.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{Sky.tone(period, 0, 0), Sky.tone(period, 1, 0), Sky.tone(period, 2, 0)}));
            Stage big = new Stage(this, true, 0, ok -> Spring.to(curtain, Spring.ALPHA, 0, 2.2f, 1));
            big.setMood(Diorama.MASJID, Weather.CLEAR, period, 0);
            big.setAwake(true);
            mine.addView(big, 0, new FrameLayout.LayoutParams(-1, -1));
            String[] say = {c.name, T.s("Waktunya ") + Prayer.name(p), T.s("Mari menunaikan shalat")};
            float[] size = {15, 46, 17}, y = {36, 58, 116};
            for (int i = 0; i < 3; i++) {
                TextView v = label(size[i], i == 1 ? Color.WHITE : 0xF2FFE9CC, i == 1);
                v.setText(say[i]);
                v.setGravity(Gravity.CENTER_HORIZONTAL);
                v.setShadowLayer(9 * u, 0, u, 0xA6000000);
                v.setAlpha(0);
                put(mine, v, 0, y[i], 960, size[i] * 1.5f);
                float from = 16 + 6 * i;
                ui.postDelayed(() -> { Spring.to(v, Spring.ALPHA, 1, 1.5f, 1); Spring.from(v, Spring.Y, d(from), 0, 1.6f, .9f); }, 900 + 450 * i);
            }
            LinearLayout stop = new LinearLayout(this);
            stop.setClipChildren(false);
            addPill(stop, T.s("Tutup"), 14, 22, 9, v -> closeRing());
            FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT);
            at.setMargins(0, 0, d(40), d(30));
            mine.addView(stop, at);
            stop.getChildAt(0).requestFocus();
        }, 700);
    }

    private void closeRing() {
        ui.removeCallbacks(ringEnd);
        if (ring == null) return;
        FrameLayout old = ring;
        ring = null;
        AdzanService.stop(this);
        View curtain = new View(this);
        curtain.setBackgroundColor(0xFF0B0714);
        curtain.setAlpha(0);
        old.addView(curtain, new FrameLayout.LayoutParams(-1, -1));
        Spring.to(curtain, Spring.ALPHA, 1, .6f, 1);
        ui.postDelayed(() -> {
            old.setBackground(null);
            while (old.getChildCount() > 1) old.removeViewAt(0);
            content.setVisibility(View.VISIBLE);
            backdrop.setVisibility(View.VISIBLE);
            if (resumed && ring == null) {
                backdrop.setAwake(true);
                count.setAwake(big());
                stage.setAwake(big());
                ui.post(floating);
                enter();
                go(section, indexOf(section));
            }
            Spring.to(curtain, Spring.ALPHA, 0, .8f, 1);
            ui.postDelayed(() -> root.removeView(old), 900);
        }, 600);
    }

    private void sleepPanel() { count.setAwake(false); stage.setAwake(false); }

    private void choice(LinearLayout col, String s, Runnable r) {
        TextView v = label(15, Color.WHITE, false);
        v.setText(s);
        v.setPadding(d(14), d(10), d(14), d(10));
        v.setId(View.generateViewId());
        choices.add(v);
        focusable(v, x -> { closeMenu(); r.run(); }, 0);
        col.addView(v, new LinearLayout.LayoutParams(-1, -2));
    }

    private void closeMenu() {
        if (menu.getVisibility() != View.VISIBLE) return;
        menu.setVisibility(View.GONE);
        pad = null;
        columns = 0;
        Spring.to(content, Spring.SCALE, 1, .5f, .85f);
        go(section, indexOf(section));
    }

    // ---------------------------------------------------------------- navigasi remote

    private ViewGroup group(int s) {
        return s == WHO ? who : s == SIDE ? side : s == TABS ? tabs : s == HERO ? hero.getTag() instanceof Film ? buttons : prayerButtons : s - ROWS < lines.size() ? lines.get(s - ROWS).row.line : null;
    }

    private int indexOf(int s) { return s == WHO ? 0 : s == SIDE ? sideIndex : s == TABS ? tab : s == HERO ? heroIndex : s - ROWS < lines.size() ? lines.get(s - ROWS).index : 0; }

    private boolean go(int s, int i) { return go(s, i, 0, 0); }

    private boolean go(int s, int i, int dx, int dy) {
        // Mode anak tidak punya tab dan bilah samping.
        if (kids && s == SIDE) return true;
        if (kids && s == TABS) s = WHO;
        ViewGroup g = group(s);
        int n = g == null ? 0 : g.getChildCount();
        if (n == 0) return false;
        i = Math.max(0, Math.min(n - 1, i));
        boolean moved = s != section || i != indexOf(s) || !g.getChildAt(i).isFocused();
        if (section >= ROWS && section != s && section - ROWS < lines.size()) {
            lines.get(section - ROWS).row.relax();
            lines.get(section - ROWS).head.setText(lines.get(section - ROWS).name);
        }
        if ((s == SIDE) != (section == SIDE)) showSide(s == SIDE);
        section = s;
        View v = g.getChildAt(i);
        v.requestFocus();
        if (s == SIDE) sideIndex = i;
        if (s == HERO) heroIndex = i;
        if (s == TABS || s == WHO) { cinema = false; ui.removeCallbacks(showCurrent); renderHero(null); }
        if (s < ROWS) { if (s != SIDE) place(0); return true; }
        Line l = lines.get(s - ROWS);
        l.index = i;
        l.row.post(() -> { if (section - ROWS < lines.size() && section >= ROWS && lines.get(section - ROWS) == l) l.row.reveal(v); });
        if (moved) ((Tile) v).arrive(dx, dy);
        Object o = ((Tile) v).item;
        l.head.setText(l.icons ? l.name : o instanceof App ? l.name + "  ·  " + ((App) o).label : l.calm ? l.name + "  ·  " + ((Film) o).title + (((Film) o).app == null ? "" : "  ·  " + ((Film) o).app) : l.name);
        current = o;
        // Di "Untukmu" waktu shalat bertahan sampai pengguna mulai memilih film.
        if (!(o instanceof Film)) cinema = false; else if (!l.calm || dx != 0 || dy < 0) cinema = true;
        Object want = shown() instanceof Film ? o : PRAYER;
        ui.removeCallbacks(showCurrent);
        // Berganti jenis panel harus seketika supaya rak dan panel bergerak bersama.
        if (hero.getTag() != want) { if (want instanceof Film == big()) renderHero(shown()); else ui.postDelayed(showCurrent, 170); }
        place(s - ROWS);
        return true;
    }

    private boolean vertical(int step) {
        int s = section + step;
        if (s < TABS || s >= ROWS + lines.size()) return true;
        go(s, s == HERO ? 0 : indexOf(s), 0, step);
        return true;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean menuOpen = menu.getVisibility() == View.VISIBLE;
        if (intro != null && k != KeyEvent.KEYCODE_VOLUME_UP && k != KeyEvent.KEYCODE_VOLUME_DOWN && k != KeyEvent.KEYCODE_VOLUME_MUTE) { if (down) intro.hurry(); return true; }
        if (ring != null) {
            if (k == KeyEvent.KEYCODE_BACK) { if (!down) closeRing(); return true; }
            return k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT || super.dispatchKeyEvent(e);
        }
        if (calm != null && k != KeyEvent.KEYCODE_VOLUME_UP && k != KeyEvent.KEYCODE_VOLUME_DOWN && k != KeyEvent.KEYCODE_VOLUME_MUTE) {
            // Kiri dan kanan mengganti suasana; tombol lain membangunkan.
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (down && e.getRepeatCount() == 0) { calm.setStyle(Math.floorMod(calm.style() + (k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1), Calm.STYLES)); store.setCalmStyle(calm.style()); }
            } else if (!down) closeCalm();
            return true;
        }
        if (down) {
            touched = true;
            pressed = android.os.SystemClock.uptimeMillis();
            waitIdle();
        }
        if (busy && k != KeyEvent.KEYCODE_VOLUME_UP && k != KeyEvent.KEYCODE_VOLUME_DOWN && k != KeyEvent.KEYCODE_VOLUME_MUTE) return true;
        if (k == KeyEvent.KEYCODE_BACK) {
            if (menuOpen) { if (!down) closeMenu(); return true; }
            if (section != ROWS || indexOf(ROWS) != 0) { if (!down) go(ROWS, 0); return true; }
            return isHome() || super.dispatchKeyEvent(e);
        }
        if (k == KeyEvent.KEYCODE_MENU && !menuOpen) { if (!down) openMenu(current); return true; }
        boolean arrow = k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT;
        if (menuOpen && pad != null && k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) { if (down) pad.accept(k - KeyEvent.KEYCODE_0); return true; }
        if (!arrow) return super.dispatchKeyEvent(e);
        if (!down) return true;
        if (menuOpen) {
            if (columns > 0) {
                int c = choices.indexOf(getCurrentFocus()), m = c + (k == KeyEvent.KEYCODE_DPAD_DOWN ? columns : k == KeyEvent.KEYCODE_DPAD_UP ? -columns : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                boolean side = k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
                if (m >= 0 && m < choices.size() && (!side || m / columns == c / columns)) choices.get(m).requestFocus();
                return true;
            }
            int n = choices.indexOf(getCurrentFocus()) + (k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : k == KeyEvent.KEYCODE_DPAD_UP ? -1 : (k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1) * (across ? 1 : choices.size() < 20 ? 0 : 8));
            choices.get(Math.max(0, Math.min(choices.size() - 1, n))).requestFocus();
            return true;
        }
        // Rak belum dimuat (TV baru menyala): hanya bilah atas dan samping yang bisa dituju.
        if (group(section) == null) return go(k == KeyEvent.KEYCODE_DPAD_LEFT ? SIDE : TABS, k == KeyEvent.KEYCODE_DPAD_LEFT ? sideIndex : tab);
        int i = indexOfFocused();
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: return section == WHO || (section == SIDE ? go(SIDE, i - 1) : vertical(-1));
            case KeyEvent.KEYCODE_DPAD_DOWN: return section == WHO ? go(HERO, 0) : section == SIDE ? go(SIDE, i + 1) : vertical(1);
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (section == SIDE) return true;
                if (section == WHO) return go(TABS, TAB_NAMES.length - 1);
                if (i > 0) return go(section, i - 1, -1, 0);
                back = section;
                go(SIDE, sideIndex);
                return true;
            default:
                if (section == TABS && i == TAB_NAMES.length - 1) return go(WHO, 0);
                if (section != SIDE) { if (i < group(section).getChildCount() - 1) go(section, i + 1, 1, 0); return true; }
                if (!go(back, indexOf(back))) go(TABS, tab);
                return true;
        }
    }

    private int indexOfFocused() {
        ViewGroup g = group(section);
        int i = g == null ? -1 : g.indexOfChild(getCurrentFocus());
        return i < 0 ? indexOf(section) : i;
    }

    /** Benar bila launcher ini sedang dipakai sebagai layar utama TV. */
    private boolean isHome() {
        android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && getPackageName().equals(r.activityInfo.packageName);
    }

    // ---------------------------------------------------------------- alat bantu

    private int d(float v) { return Math.round(v * u); }

    private TextView label(float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * u);
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        v.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return v;
    }

    private void put(FrameLayout parent, View v, float x, float y, float w, float h) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(d(w), d(h), Gravity.TOP | Gravity.LEFT);
        p.leftMargin = d(x);
        p.topMargin = d(y);
        parent.addView(v, p);
    }
}
