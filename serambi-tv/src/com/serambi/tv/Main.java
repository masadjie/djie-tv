package com.serambi.tv;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Djie TV Online: siaran memenuhi layar, panduan saluran dari kaca muncul di bawah. */
public final class Main extends Activity implements SurfaceHolder.Callback, Player.Listener {
    private static final long GUIDE = 15_000, BADGE = 4_500;
    private static final String KIDS = "Anak", FAV = "Favorit", LAST = "Terakhir", NEW = "Pembaruan";
    private static final int COLS = 4;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable hide = () -> guide(false), hideBadge = this::dropBadge, tick = this::clock;
    private SharedPreferences store;
    private float u;
    private FrameLayout root, sheet, badge;
    private SurfaceView video;
    private Wait wait;
    private LinearLayout pills;
    /** Jendela berisi kisi saluran; kisinya bergeser naik turun di dalamnya. */
    private FrameLayout shelf, cards;
    private TextView title, note, kind, clock, badgeName, badgeNote;
    private boolean leaving;
    private String typed = "";
    private final Runnable tune = this::tune, start = this::tuneIn;
    private List<Channel> all;
    private final List<String> groups = new ArrayList<>();
    private String group;
    private Channel now;
    /** Dibuka dari mode anak Djie TV: hanya saluran anak. */
    private boolean kids, away;
    private boolean open, onCards = true, held;

    static String t(String id, String en) {
        String l = Locale.getDefault().getLanguage();
        return l.equals("in") || l.equals("id") || l.equals("ms") || l.equals("jv") || l.equals("su") ? id : en;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        store = getSharedPreferences("tv", MODE_PRIVATE);
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        u = Math.min(m.widthPixels / 960f, m.heightPixels / 540f);
        all = Channel.load(this);
        kids = getIntent().getBooleanExtra("anak", false);
        String last = store.getString("terakhir", "TVRI");
        for (Channel c : all) if (allowed(c) && (now == null || c.name.equals(last))) now = c;
        Channel ask = asked(getIntent());
        if (ask != null) now = ask;
        group = kids ? KIDS : now.group;
        player = new Player(this, this);
        build();
        guide(ask == null);
        if (ask != null) watch(ask); else tuneIn();
    }

    private Player player;
    private Web web;
    /** Versi baru yang ditemukan; null bila tidak ada. */
    private Update.Item fresh;
    private boolean loading;

    private void news() {
        if (kids || fresh != null) return;
        Update.check(this, false, l -> {
            if (isDestroyed() || kids) return;
            fresh = l.get(0);
            Toast.makeText(this, t("Djie TV Online ", "Djie TV Online ") + fresh.version + t(" sudah tersedia. Buka Pembaruan di daftar saluran.", " is available. Open Update in the channel list."), Toast.LENGTH_LONG).show();
            if (open && onCards) { fillGroups(); }
        }, getPackageName());
    }

    private void upgrade() {
        if (loading || fresh == null) return;
        loading = true;
        Runnable sad = () -> { loading = false; if (group.equals(NEW)) kind.setText(t("Belum berhasil. OK untuk mengulang", "Didn't work. OK to retry")); };
        Update.failed = sad;
        kind.setText(t("Mengunduh…", "Downloading…"));
        Update.install(this, fresh, n -> { if (group.equals(NEW)) kind.setText(t("Mengunduh ", "Downloading ") + n + "%"); },
                ok -> { loading = false; if (!ok) sad.run(); else if (group.equals(NEW)) kind.setText(t("Setujui pemasangan di layar", "Approve the install on screen")); });
    }

    /** Saluran yang dipilih dari Beranda Djie TV. */
    private Channel asked(Intent i) {
        String n = i.getStringExtra("saluran");
        for (Channel c : all) if (c.name.equals(n) && allowed(c)) return c;
        return null;
    }

    private boolean allowed(Channel c) { return !kids || c.in(KIDS); }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        boolean on = i.getBooleanExtra("anak", false), same = on == kids;
        kids = on;
        Channel ask = asked(i);
        if (ask != null) {
            away = false;
            group = kids ? KIDS : ask.group;
            if (web.signing()) web.stop();
            guide(false);
            if (ask == now && !Web.plays(now.url)) player.clear();
            watch(ask);
            return;
        }
        if (same) return;
        if (!allowed(now)) for (Channel c : all) if (allowed(c)) { now = c; tuneIn(); break; }
        group = kids ? KIDS : now.group;
        guide(true);
    }

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        video = new SurfaceView(this);
        video.getHolder().addCallback(this);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        FrameLayout pages = new FrameLayout(this);
        root.addView(pages, new FrameLayout.LayoutParams(-1, -1));
        web = new Web(pages, this);
        wait = new Wait(this, u);
        root.addView(wait, new FrameLayout.LayoutParams(-1, -1));

        badge = new FrameLayout(this);
        badge.setBackground(new Glass(d(22), Math.max(1, u), 0xD92A3040, 0xD91B1F2A));
        badgeName = label(20, Color.WHITE, true);
        badgeNote = label(12.5f, 0xCCFFFFFF, false);
        put(badge, badgeName, 20, 13, 300, 26);
        put(badge, badgeNote, 20, 40, 300, 18);
        put(root, badge, 40, 440, 340, 68);
        badge.setAlpha(0);

        // Panduan: kategori di kiri, semua salurannya di kanan.
        sheet = new FrameLayout(this);
        sheet.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xF2070914, 0xD9070914, 0xB3070914}));
        TextView brand = label(22, Color.WHITE, true);
        brand.setText(R.string.app_name);
        put(sheet, brand, 58, 36, 200, 30);
        pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.VERTICAL);
        pills.setClipChildren(false);
        put(sheet, pills, 40, 92, 178, 330);
        TextView hint = label(11.5f, 0x99FFFFFF, false);
        hint.setLineSpacing(0, 1.35f);
        hint.setText(t("OK  putar\nTahan OK  favorit\nKembali  keluar\n\nSaat menonton:\natas/bawah ganti saluran\nKembali buka daftar ini", "OK  play\nHold OK  favorite\nBack  exit\n\nWhile watching:\nup/down changes channel\nBack opens this list"));
        put(sheet, hint, 58, 408, 180, 110);
        title = label(30, Color.WHITE, true);
        title.setSingleLine();
        put(sheet, title, 262, 32, 520, 38);
        kind = label(11.5f, Color.WHITE, true);
        kind.setGravity(Gravity.CENTER);
        kind.setPadding(d(10), d(4), d(10), d(4));
        LinearLayout info = new LinearLayout(this);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.addView(kind);
        note = label(14, 0xD9FFFFFF, false);
        note.setPadding(d(10), 0, 0, 0);
        info.addView(note);
        put(sheet, info, 262, 72, 640, 24);
        clock = label(22, Color.WHITE, true);
        clock.setGravity(Gravity.END);
        put(sheet, clock, 712, 36, 192, 32);
        shelf = new FrameLayout(this);
        shelf.setClipChildren(true);
        cards = new FrameLayout(this);
        cards.setClipChildren(false);
        shelf.addView(cards, new FrameLayout.LayoutParams(-1, d(4000)));
        put(sheet, shelf, 246, 104, 690, 436);
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -1));
        for (View v : new View[]{sheet, badge, title, note, pills, shelf, cards}) v.forceHasOverlappingRendering(false);
        setContentView(root);
        fillGroups();
        fillCards();
        clock();
    }

    // ---------------------------------------------------------------- isi panduan

    private Set<String> liked() { return new LinkedHashSet<>(java.util.Arrays.asList(store.getString("favorit", "").split("\\|"))); }

    private List<String> recent() { return new ArrayList<>(java.util.Arrays.asList(store.getString("riwayat", "").split("\\|"))); }

    private void remember(Channel c) {
        List<String> l = recent();
        l.remove("");
        l.remove(c.name);
        l.add(0, c.name);
        store.edit().putString("riwayat", String.join("|", l.subList(0, Math.min(12, l.size())))).apply();
    }

    private List<Channel> in(String g) {
        List<Channel> l = new ArrayList<>();
        Set<String> f = liked();
        if (g.equals(LAST)) {
            for (String n : recent()) for (Channel c : all) if (c.name.equals(n)) l.add(c);
            return l;
        }
        for (Channel c : all) if (g.equals(FAV) ? f.contains(c.name) : c.in(g) && allowed(c)) l.add(c);
        return l;
    }

    private void fillGroups() {
        groups.clear();
        if (kids) groups.add(KIDS);
        else {
        if (!in(FAV).isEmpty()) groups.add(FAV);
        if (in(LAST).size() > 1) groups.add(LAST);
        for (Channel c : all) if (!groups.contains(c.group)) groups.add(c.group);
        if (fresh != null) groups.add(NEW);
        }
        if (!groups.contains(group)) group = groups.get(0);
        pills.removeAllViews();
        for (String g : groups) {
            TextView v = label(14, Color.WHITE, true);
            v.setText(g.equals(NEW) ? name(g) + "  ●" : name(g) + "  ·  " + in(g).size());
            v.setPadding(d(18), d(10), d(14), d(10));
            v.setFocusable(true);
            v.setClickable(true);
            v.setDefaultFocusHighlightEnabled(false);
            v.setOnFocusChangeListener((x, f) -> paint());
            v.setOnClickListener(x -> { if (g.equals(NEW)) upgrade(); else focusCards(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.bottomMargin = d(6);
            pills.addView(v, p);
        }
        paint();
    }

    private static String name(String g) {
        switch (g) {
            case LAST: return t("Terakhir", "Recent");
            case NEW: return t("Pembaruan", "Update");
            case FAV: return t("Favorit", "Favorites");
            case "Nasional": return t("Nasional", "Indonesia");
            case KIDS: return t("Anak", "Kids");
            case "Dunia": return t("Dunia", "World");
            case "Islami": return t("Islami", "Islamic");
            default: return t("Daerah", "Regional");
        }
    }

    private void paint() {
        for (int i = 0; i < pills.getChildCount(); i++) {
            TextView v = (TextView) pills.getChildAt(i);
            boolean f = v.isFocused(), on = groups.get(i).equals(group);
            v.setBackground(new Glass(d(40), f || !on ? 0 : Math.max(1, u), f ? 0xFFFFFFFF : on ? 0x59FFFFFF : 0, f ? 0xFFE9EBF0 : on ? 0x40FFFFFF : 0));
            v.setTextColor(f ? 0xFF14161C : Color.WHITE);
        }
    }

    private void fillCards() {
        cards.removeAllViews();
        Set<String> f = liked();
        for (Channel c : in(group)) {
            Card v = new Card(this, u, c);
            v.mark(c == now, f.contains(c.name));
            v.setOnClickListener(x -> choose(c));
            int n = cards.getChildCount();
            put(cards, v, 16 + n % COLS * 166, 16 + n / COLS * 100, 152, 83);
        }
        Spring.set(cards, Spring.Y, 0);
    }

    private void marks() {
        Set<String> f = liked();
        for (int i = 0; i < cards.getChildCount(); i++) { Card v = (Card) cards.getChildAt(i); v.mark(v.channel == now, f.contains(v.channel.name)); }
    }

    private int focusedCard() { return cards.indexOfChild(getCurrentFocus()); }

    private void card(int i) {
        if (cards.getChildCount() == 0) return;
        i = Math.max(0, Math.min(cards.getChildCount() - 1, i));
        Card v = (Card) cards.getChildAt(i);
        onCards = true;
        v.requestFocus();
        // Baris terpilih dijaga di tengah; baris atas dan bawahnya selalu tampak.
        int rows = (cards.getChildCount() + COLS - 1) / COLS, row = i / COLS;
        Spring.to(cards, Spring.Y, -d(100) * Math.max(0, Math.min(rows - 4, row - 1)), .45f, 1);
        Channel c = v.channel;
        title.setText(c.number + "   " + c.name);
        note.setText(c.note);
        kind.setText(c == now ? t("Sedang diputar", "Now playing") : t("Siaran langsung", "Live"));
        kind.setBackground(new Glass(d(20), 0, c == now ? 0xE6FF5A4F : 0x40FFFFFF, c == now ? 0xE6E0433A : 0x33FFFFFF));
        Spring.from(title, Spring.X, d(14), 0, .4f, .85f);
    }

    private void focusCards() {
        for (int i = 0; i < cards.getChildCount(); i++) if (((Card) cards.getChildAt(i)).channel == now) { card(i); return; }
        card(0);
    }

    private void focusPill(int i) {
        if (i < 0 || i >= groups.size()) return;
        onCards = false;
        boolean change = !groups.get(i).equals(group);
        group = groups.get(i);
        pills.getChildAt(i).requestFocus();
        paint();
        if (change) { fillCards(); Spring.from(cards, Spring.X, d(40), 0, .45f, .9f); }
        if (group.equals(NEW)) {
            title.setText("Djie TV Online " + fresh.version);
            note.setText(fresh.news);
            kind.setText(t("OK untuk memperbarui", "OK to update"));
            kind.setBackground(new Glass(d(20), 0, 0xE6FF5A4F, 0xE6E0433A));
            return;
        }
        List<Channel> l = in(group);
        title.setText(name(group));
        note.setText(l.size() + t(" saluran", " channels"));
        kind.setText(t("Kanan untuk memilih", "Right to choose"));
        kind.setBackground(new Glass(d(20), 0, 0x33FFFFFF, 0x26FFFFFF));
    }

    private void like(Channel c) {
        if (kids) return;
        Set<String> f = liked();
        f.remove("");
        boolean add = f.add(c.name);
        if (!add) f.remove(c.name);
        store.edit().putString("favorit", String.join("|", f)).apply();
        Toast.makeText(this, add ? c.name + t(" masuk Favorit", " added to Favorites") : c.name + t(" keluar dari Favorit", " removed from Favorites"), Toast.LENGTH_SHORT).show();
        int at = focusedCard();
        String g = group;
        fillGroups();
        if (g.equals(FAV) || !g.equals(group)) fillCards(); else marks();
        card(Math.max(0, at));
    }

    // ---------------------------------------------------------------- memutar

    private void choose(Channel c) {
        if (c == now && wait.getVisibility() != View.VISIBLE) { guide(false); return; }
        if (c == now && wait.locked() && !kids) { signIn(); return; }
        watch(c);
        guide(false);
    }

    private void watch(Channel c) {
        now = c;
        store.edit().putString("terakhir", c.name).apply();
        remember(c);
        marks();
        showBadge();
        // Saat saluran diganti cepat berturut-turut, hanya yang terakhir yang disambungkan.
        wait.show(c, false);
        ui.removeCallbacks(start);
        ui.postDelayed(start, 320);
    }

    /** Siaran milik stasiun diputar langsung; sisanya lewat pemutar sematan resminya, tetap di layar ini. */
    private void tuneIn() {
        if (Web.plays(now.url)) { player.clear(); web.play(now.url); }
        else { web.stop(); player.play(now.url); }
    }

    private void zap(int step) {
        List<Channel> l = new ArrayList<>();
        // Anak-anak tidak tersesat ke saluran dewasa, juga dari tombol atas dan bawah.
        boolean stay = kids || group.equals(KIDS) && now.in(KIDS);
        for (Channel c : all) if (!stay || c.in(KIDS)) l.add(c);
        watch(l.get(Math.floorMod(l.indexOf(now) + step, l.size())));
    }

    @Override public void opening() { wait.show(now, false); }
    @Override public void locked() { android.util.Log.i("SerambiTV", "minta masuk " + now.name); Lineup.result(this, now, 24 * 3600_000L); wait.lock(now, kids); }

    private boolean typing() {
        android.view.WindowInsets i = root.getRootWindowInsets();
        return android.os.Build.VERSION.SDK_INT >= 30 && i != null && i.isVisible(android.view.WindowInsets.Type.ime());
    }

    /** Masuk akun di halaman stasiun, tetap di layar ini. */
    private void signIn() {
        guide(false);
        dropBadge();
        sheet.setVisibility(View.GONE);
        wait.hide();
        Toast.makeText(this, t("Kembali untuk batal", "Back to cancel"), Toast.LENGTH_LONG).show();
        web.signIn();
    }

    @Override public void showing() { sheet.setVisibility(View.VISIBLE); android.util.Log.i("SerambiTV", "tampil " + now.name); Lineup.result(this, now, 0); wait.hide(); }
    @Override public void failed() { android.util.Log.i("SerambiTV", "gagal " + now.name); Lineup.result(this, now, 2 * 3600_000L); wait.show(now, true); }

    @Override public void size(int w, int h) {
        float k = Math.min(root.getWidth() / (float) w, root.getHeight() / (float) h);
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) video.getLayoutParams();
        // Beda tipis dari 16:9 dipenuhkan supaya tidak ada garis hitam.
        boolean near = Math.abs(w / (float) h - 16 / 9f) < .04f;
        p.width = near ? -1 : Math.round(w * k);
        p.height = near ? -1 : Math.round(h * k);
        video.setLayoutParams(p);
    }

    @Override public void surfaceCreated(SurfaceHolder h) { player.surface(h); }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int e) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { player.surface(null); }

    @Override protected void onStart() { super.onStart(); if (away) { away = false; if (Web.plays(now.url)) tuneIn(); } clock(); if (open) rest(); ui.postDelayed(this::news, 6000); }
    @Override protected void onStop() { super.onStop(); ui.removeCallbacksAndMessages(null); player.stop(); web.stop(); away = true; }

    // ---------------------------------------------------------------- panduan dan remote

    private void guide(boolean on) {
        ui.removeCallbacks(hide);
        open = on;
        if (on) {
            dropBadge();
            fillGroups();
            if (!in(group).contains(now)) group = kids ? KIDS : now.group;
            paint();
            fillCards();
            root.post(this::focusCards);
            rest();
        } else root.post(() -> { View f = getCurrentFocus(); if (f != null) f.clearFocus(); });
        sheet.setVisibility(View.VISIBLE);
        Spring.to(sheet, Spring.ALPHA, on ? 1 : 0, .35f, 1);
        Spring.to(shelf, Spring.X, on ? 0 : d(50), .5f, .85f);
        Spring.to(pills, Spring.X, on ? 0 : -d(50), .5f, .85f);
    }

    private void rest() { ui.removeCallbacks(hide); ui.postDelayed(hide, GUIDE); }

    private void showBadge() {
        badgeName.setText(now.number + "   " + now.name);
        badgeNote.setText(now.note);
        Spring.to(badge, Spring.ALPHA, 1, .3f, 1);
        Spring.from(badge, Spring.Y, d(24), 0, .45f, .8f);
        ui.removeCallbacks(hideBadge);
        ui.postDelayed(hideBadge, BADGE);
    }

    /** Nomor saluran yang diketik di remote, seperti TV biasa. */
    private void digit(int n) {
        typed = typed.length() >= 3 ? String.valueOf(n) : typed + n;
        Channel c = numbered();
        badgeName.setText(typed + (c == null ? "" : "   " + c.name));
        badgeNote.setText(c == null ? t("Nomor saluran", "Channel number") : c.note);
        Spring.to(badge, Spring.ALPHA, 1, .2f, 1);
        ui.removeCallbacks(hideBadge);
        ui.postDelayed(hideBadge, BADGE);
        ui.removeCallbacks(tune);
        ui.postDelayed(tune, 1400);
    }

    private Channel numbered() {
        int n = typed.isEmpty() ? 0 : Integer.parseInt(typed);
        return n > 0 && n <= all.size() && allowed(all.get(n - 1)) ? all.get(n - 1) : null;
    }

    private void tune() {
        Channel c = numbered();
        typed = "";
        if (c != null) choose(c);
    }

    private void dropBadge() { ui.removeCallbacks(hideBadge); Spring.to(badge, Spring.ALPHA, 0, .3f, 1); }

    private void clock() {
        clock.setText(new SimpleDateFormat(t("HH.mm", "HH:mm"), Locale.US).format(new Date()));
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, 60_000 - System.currentTimeMillis() % 60_000 + 50);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER;
        if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_CHANNEL_DOWN) { if (down) zap(k == KeyEvent.KEYCODE_CHANNEL_UP ? 1 : -1); return true; }
        if (web.signing()) {
            boolean move = ok || k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT;
            if (move) { if (down) web.key(k); return true; }
            if (k != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
            // Saat papan ketik terbuka, Kembali hanya menutup papan ketik.
            if (down) { if (e.getRepeatCount() == 0) leaving = !typing(); return leaving || super.dispatchKeyEvent(e); }
            if (!leaving) return super.dispatchKeyEvent(e);
            leaving = false;
            sheet.setVisibility(View.VISIBLE);
            tuneIn();
            return true;
        }
        if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) { if (down && e.getRepeatCount() == 0) digit(k - KeyEvent.KEYCODE_0); return true; }
        if (!open) {
            if (ok && wait.locked()) { if (!down && !kids) signIn(); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) { if (down && e.getRepeatCount() == 0) zap(k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1); return true; }
            if (ok || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_BACK) { if (!down) guide(true); return true; }
            return super.dispatchKeyEvent(e);
        }
        if (down) rest();
        if (k == KeyEvent.KEYCODE_BACK) {
            // Kembali dari daftar berarti selesai menonton; saat menonton, Kembali membuka daftar ini dulu.
            if (!down) finish();
            return true;
        }
        if (ok && onCards) {
            int i = focusedCard();
            if (i < 0) return true;
            Channel c = ((Card) cards.getChildAt(i)).channel;
            if (down && e.getRepeatCount() == 0) held = false;
            if (down && e.isLongPress()) { held = true; like(c); }
            if (down && e.getRepeatCount() == 0) e.startTracking();
            if (!down && !held) choose(c);
            return true;
        }
        if (k < KeyEvent.KEYCODE_DPAD_UP || k > KeyEvent.KEYCODE_DPAD_RIGHT) return super.dispatchKeyEvent(e);
        if (!down) return true;
        int at = onCards ? focusedCard() : pills.indexOfChild(getCurrentFocus());
        if (!onCards) {
            if (k == KeyEvent.KEYCODE_DPAD_UP) focusPill(at - 1);
            else if (k == KeyEvent.KEYCODE_DPAD_DOWN) focusPill(at + 1);
            else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) focusCards();
            return true;
        }
        int n = cards.getChildCount();
        if (k == KeyEvent.KEYCODE_DPAD_LEFT) { if (at % COLS == 0 || at < 0) focusPill(groups.indexOf(group)); else card(at - 1); }
        else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) { if (at + 1 < n) card(at + 1); }
        else if (k == KeyEvent.KEYCODE_DPAD_UP) { if (at >= COLS) card(at - COLS); }
        else if (at / COLS < (n - 1) / COLS) card(Math.min(n - 1, at + COLS));
        return true;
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

    /** Layar tunggu: cahaya senja dengan warna saluran, selama siaran disambungkan. */
    private static final class Wait extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final float u;
        private Channel c;
        private boolean bad, lock, child;

        Wait(Context x, float u) { super(x); this.u = u; p.setTextAlign(Paint.Align.CENTER); }

        boolean locked() { return lock && getVisibility() == VISIBLE; }
        void lock(Channel c, boolean child) { show(c, true); lock = true; this.child = child; }
        void show(Channel c, boolean bad) { this.c = c; this.bad = bad; lock = false; setVisibility(VISIBLE); setAlpha(1); invalidate(); }
        void hide() { if (getVisibility() == VISIBLE) animate().alpha(0).setDuration(260).withEndAction(() -> { if (getAlpha() == 0) setVisibility(GONE); }); }

        @Override protected void onDraw(Canvas g) {
            if (c == null) return;
            float w = getWidth(), h = getHeight(), x = w / 2, y = h * .3f;
            p.setColor(0xFFFFFFFF);
            p.setShader(new LinearGradient(0, 0, 0, h, 0xFF141228, 0xFF070914, Shader.TileMode.CLAMP));
            g.drawRect(0, 0, w, h, p);
            p.setShader(new RadialGradient(x, y, h * .75f, c.color & 0xFFFFFF | 0x80000000, c.color & 0xFFFFFF, Shader.TileMode.CLAMP));
            g.drawRect(0, 0, w, h, p);
            p.setShader(null);
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            p.setTextSize(19 * u);
            p.setColor(0xFFFFFFFF);
            g.drawText(lock ? c.name + t(" meminta masuk akun", " asks you to sign in") : bad ? c.name + t(" sedang tidak bisa diputar", " can't be played right now") : t("Menyambungkan ke ", "Connecting to ") + c.name, x, y, p);
            if (bad) {
                p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                p.setTextSize(14 * u);
                p.setColor(0xCCFFFFFF);
                if (lock) {
                    g.drawText(t("Stasiunnya membatasi menonton tanpa akun.", "The station limits viewing without an account."), x, y + 26 * u, p);
                    g.drawText(child ? t("Minta tolong orang tua, atau pilih saluran lain.", "Ask a parent, or pick another channel.") : t("OK untuk masuk di sini  ·  Kembali untuk pilih saluran lain", "OK to sign in here  ·  Back for other channels"), x, y + 48 * u, p);
                    return;
                }
                g.drawText(t("Coba saluran lain, atau ulangi beberapa saat lagi.", "Try another channel, or come back in a moment."), x, y + 26 * u, p);
                return;
            }
            float s = android.os.SystemClock.uptimeMillis() / 1000f;
            for (int i = 0; i < 3; i++) {
                float a = .5f + .5f * (float) Math.sin(s * 4.4f - i * .9f);
                p.setColor((int) (70 + 185 * a) << 24 | 0xFFFFFF);
                g.drawCircle(x + (i - 1) * 20 * u, y + 30 * u, (3.4f + 1.8f * a) * u, p);
            }
            postInvalidateDelayed(40);
        }
    }
}
