package com.serambi.tv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/** Pemutar sematan resmi milik stasiun (YouTube atau situsnya sendiri), tampil penuh di dalam aplikasi ini. */
final class Web {
    private static final long PATIENCE = 65_000;
    private static final String HOME = "https://com.serambi.tv";
    /** Seperti menekan tombol layar penuh: pemutar halaman dibesarkan, disuarakan, lalu dilaporkan apakah gambarnya sudah bergerak. */
    private static final String LOOK = "(function(){var k=document.getElementById('limit-viewing-blocked');if(k&&getComputedStyle(k).display!=='none')return 'masuk';var a=[].slice.call(document.querySelectorAll('video')),v=a.filter(function(x){return x.readyState>2&&!x.paused})[0]||a.filter(function(x){return x.src||x.currentSrc})[0];"
            + "var y=v?null:document.querySelector('iframe[src*=\"youtube.com/embed\"]');if(!v&&!y)return 'kosong';var b=y||v.closest('.jwplayer,.video-js,.plyr')||v;"
            + "if(y&&!y.dataset.mulai){y.dataset.mulai=Date.now();y.allow='autoplay; encrypted-media';if(!/autoplay=1/.test(y.src))y.src+=(y.src.indexOf('?')<0?'?':'&')+'autoplay=1'}"
            + "if(!b.dataset.serambi){b.dataset.serambi=1;for(var e=b.parentElement;e&&e!==document.documentElement;e=e.parentElement){e.style.setProperty('transform','none','important');e.style.setProperty('filter','none','important');e.style.setProperty('contain','none','important');e.style.setProperty('z-index','2147483646','important')}"
            + "var c={position:'fixed',left:'0',top:'0',width:'100vw',height:'100vh','max-width':'none','max-height':'none',margin:'0','z-index':'2147483647',background:'#000'};for(var k in c)b.style.setProperty(k,c[k],'important');document.documentElement.style.overflow='hidden'}"
            + "if(y)return Date.now()-y.dataset.mulai>7000?'main':'tunggu';"
            + "try{if(window.jwplayer&&jwplayer().setMute)jwplayer().setMute(false)}catch(x){}try{if(b.player&&b.player.muted)b.player.muted(false)}catch(x){}v.muted=false;if(!v.volume)v.volume=1;"
            + "[].slice.call(document.querySelectorAll('button,div,span,p')).forEach(function(x){if(!x.children.length&&/^\\W*(click|tap) to unmute\\W*$/i.test(x.textContent)){x.click();x.style.display='none'}});if(v.paused)v.play().catch(function(){});"
            + "return v.readyState>2&&!v.paused&&v.currentTime>0?'main':'tunggu'})()";

    private static final String[] EXTRA = {"/livechat/", "interactive-catalogue-static.", "lottie-player", "/recaptcha/"};

    private final FrameLayout box;
    private final Player.Listener l;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WebView w;
    private boolean shown;
    private volatile boolean signing;
    private long since;

    Web(FrameLayout box, Player.Listener l) { this.box = box; this.l = l; }

    static boolean plays(String url) { return !url.startsWith("https://"); }

    @SuppressLint("SetJavaScriptEnabled")
    void play(String url) {
        stop();
        l.opening();
        Context c = box.getContext();
        WebView v = new WebView(c);
        w = v;
        shown = signing = false;
        since = android.os.SystemClock.uptimeMillis();
        v.setBackgroundColor(Color.BLACK);
        // Remote tetap milik Djie TV Online: halaman tidak pernah menerima tombol.
        v.setFocusable(false);
        v.setFocusableInTouchMode(false);
        v.setDescendantFocusability(FrameLayout.FOCUS_BLOCK_DESCENDANTS);
        WebSettings s = v.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        s.setSupportMultipleWindows(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        boolean tube = url.startsWith("youtube:");
        // Gambar di sekeliling pemutar tertutup siaran, jadi tidak diunduh.
        s.setLoadsImagesAutomatically(tube);
        String start = url.startsWith("web:") ? url.substring(4) : HOME;
        String site = site(Uri.parse(start));
        v.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView x, WebResourceRequest r) {
                // Tidak ada jalan keluar ke aplikasi atau situs lain.
                Uri to = r.getUrl();
                if (!"https".equals(to.getScheme())) return true;
                return r.isForMainFrame() && !site(to).equals(site);
            }
            @Override public void onPageFinished(WebView x, String u) { if (x == w && signing) x.evaluateJavascript(STEP + "0)", null); }
            /** Obrolan dan katalog belanja di sekitar pemutar tidak terlihat di layar penuh; tanpa itu halaman jauh lebih ringan bagi TV. */
            @Override public WebResourceResponse shouldInterceptRequest(WebView x, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (!signing) for (String e : EXTRA) if (u.contains(e)) return new WebResourceResponse("text/plain", "UTF-8", new java.io.ByteArrayInputStream(new byte[0]));
                return null;
            }
            @Override public boolean onRenderProcessGone(WebView x, RenderProcessGoneDetail d) {
                if (x == w) { stop(); l.failed(); }
                return true;
            }
        });
        v.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView x, String t) {
                if (x != w || !tube || t == null) return;
                if (t.equals("s1")) up(); else if (t.startsWith("e")) down("youtube " + t);
            }
            @Override public void onPermissionRequest(PermissionRequest r) {
                // Hanya izin memutar siaran terlindung; kamera, mikrofon, dan lainnya ditolak.
                for (String p : r.getResources()) if (p.equals(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) { r.grant(new String[]{p}); return; }
                r.deny();
            }
            @Override public boolean onJsAlert(WebView x, String u, String m, JsResult r) { r.cancel(); return true; }
            @Override public boolean onJsConfirm(WebView x, String u, String m, JsResult r) { r.cancel(); return true; }
            @Override public boolean onJsBeforeUnload(WebView x, String u, String m, JsResult r) { r.confirm(); return true; }
        });
        box.addView(v, new FrameLayout.LayoutParams(-1, -1));
        if (tube) v.loadDataWithBaseURL(HOME, tube(url.substring(8)), "text/html", "UTF-8", null);
        else v.loadUrl(start);
        ui.postDelayed(this::look, 1500);
    }

    private static String site(Uri u) {
        String h = u.getHost() == null ? "" : u.getHost();
        String[] p = h.split("\\.");
        return p.length < 2 ? h : p[p.length - 2] + "." + p[p.length - 1];
    }

    /** Pemutar sematan YouTube untuk siaran langsung sebuah kanal; keadaannya dikabarkan lewat judul halaman. */
    private static String tube(String channel) {
        return "<!doctype html><meta name=viewport content='width=device-width'><style>html,body,iframe{margin:0;width:100%;height:100%;border:0;background:#000;overflow:hidden}</style>"
                + "<iframe id=p allow='autoplay; encrypted-media' src='https://www.youtube.com/embed/live_stream?channel=" + channel + "&autoplay=1&playsinline=1&controls=0&rel=0&enablejsapi=1&origin=" + HOME + "'></iframe>"
                + "<script>function onYouTubeIframeAPIReady(){new YT.Player('p',{events:{onReady:function(e){e.target.playVideo()},onStateChange:function(e){document.title='s'+e.data},onError:function(e){document.title='e'+e.data}}})}</script>"
                + "<script src='https://www.youtube.com/iframe_api'></script>";
    }

    private void look() {
        WebView v = w;
        if (v == null) return;
        if (!shown && !signing && android.os.SystemClock.uptimeMillis() - since > PATIENCE) { down("terlalu lama"); return; }
        v.evaluateJavascript(LOOK, r -> {
            if (v != w) return;
            if ("\"masuk\"".equals(r)) { if (!signing) { ui.removeCallbacksAndMessages(null); shown = false; mute(); l.locked(); } }
            else if ("\"main\"".equals(r)) { signing = false; up(); }
 });
        ui.postDelayed(this::look, shown ? 5000 : 1000);
    }

    boolean signing() { return signing; }

    private void mute() { w.evaluateJavascript("[].slice.call(document.querySelectorAll('video')).forEach(function(v){v.pause()})", null); }

    /** Halaman masuk milik stasiun dibuka di sini juga; remote dipinjamkan ke halaman sampai selesai. Isian tidak dibaca atau disimpan aplikasi ini. */
    void signIn() {
        WebView v = w;
        if (v == null) return;
        signing = true;
        v.getSettings().setLoadsImagesAutomatically(true);
        v.setDescendantFocusability(FrameLayout.FOCUS_AFTER_DESCENDANTS);
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.requestFocus();
        v.evaluateJavascript("var b=document.getElementById('limit-viewing-blocked-action');if(typeof login==='function')login();else if(b)b.click()", null);
        ui.postDelayed(this::look, 3000);
    }

    /** Sorotan untuk remote di halaman masuk: berpindah antar kolom dan tombol yang terlihat. Isi kolom tidak pernah dibaca. */
    private static final String STEP = "(function(d){var q=[].slice.call(document.querySelectorAll('input,button,select,a[href]')).filter(function(e){var r=e.getBoundingClientRect(),s=getComputedStyle(e);return r.width>8&&r.height>8&&s.visibility!=='hidden'&&!e.disabled&&e.type!=='hidden'});"
            + "if(!q.length)return '';var i=q.indexOf(window.__serambi);if(i<0&&!d)i=q.findIndex(function(e){return e.tagName==='INPUT'});i=Math.max(0,Math.min(q.length-1,i+d));if(window.__serambi)window.__serambi.style.outline='';"
            + "var e=window.__serambi=q[i];e.style.outline='4px solid #ffc27a';e.style.outlineOffset='3px';e.scrollIntoView({block:'center'});return e.tagName})(";
    private static final String PRESS = "(function(){var e=window.__serambi;if(!e||!e.isConnected)return '';var k=e.tagName==='INPUT'&&!/^(checkbox|radio|submit|button)$/.test(e.type);if(k)e.focus();else e.click();return k?'ketik':''})()";

    /** Tombol remote selama masuk akun. */
    void key(int k) {
        WebView v = w;
        if (v == null) return;
        if (k == android.view.KeyEvent.KEYCODE_DPAD_DOWN || k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) v.evaluateJavascript(STEP + "1)", null);
        else if (k == android.view.KeyEvent.KEYCODE_DPAD_UP || k == android.view.KeyEvent.KEYCODE_DPAD_LEFT) v.evaluateJavascript(STEP + "-1)", null);
        else if (k == android.view.KeyEvent.KEYCODE_DPAD_CENTER || k == android.view.KeyEvent.KEYCODE_ENTER) {
            // Halaman harus memegang fokus lebih dulu; bila tidak, fokus kolomnya direbut tautan pertama.
            if (!v.hasFocus()) v.requestFocus();
            ui.postDelayed(() -> { if (v == w) v.evaluateJavascript(PRESS, r -> {
                if (v == w && "\"ketik\"".equals(r)) ui.postDelayed(() -> { if (v == w) ((android.view.inputmethod.InputMethodManager) v.getContext().getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(v, 0); }, 150);
            }); }, 120);
        }
    }

    private void up() { if (!shown) { shown = true; l.showing(); } }

    private void down(String why) {
        android.util.Log.w("SerambiTV", "galat web " + why);
        stop();
        l.failed();
    }

    /** Halaman langsung dibuang supaya memori TV kembali lega. */
    void stop() {
        ui.removeCallbacksAndMessages(null);
        WebView v = w;
        w = null;
        signing = false;
        if (v == null) return;
        box.removeView(v);
        v.stopLoading();
        v.destroy();
    }
}
