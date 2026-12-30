package com.chaiapps.chasima;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Locale;

/**
 * 🎵 "השירים של אבא" – מעטפת אישית שמנגנת רק את השירים מהערוץ של אבא ביוטיוב.
 * אין חיפוש, אין דף בית, אין יציאה לסרטונים/ערוצים אחרים.
 * אבא מתחבר פעם אחת (עם הקוד שלו) לחשבון יוטיוב – כך אין פרסומות.
 */
public class SongsActivity extends Activity {

    private WebView web;
    /** ▶ נגן: דף הצפייה הרגיל של יוטיוב (לא הטמעה) – נעול רק לסרטונים מאושרים */
    private WebView pv;
    private final java.util.Set<String> okIds = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private String curId = null;
    private FrameLayout root, fullHolder;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullCb;
    private boolean loginMode = false;
    private String page;
    private android.speech.tts.TextToSpeech tts;
    private boolean ttsOk = false;
    private boolean voiceWanted = false;

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        page = BuildConfig.SITE + "songs.html";
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0b1020"));
        web = new WebView(this);
        // 🔒 אסור שהסיסמה של אבא תישמר בחשבון של הילד ("לשמור סיסמה ב-Google?")
        if (android.os.Build.VERSION.SDK_INT >= 26) web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        android.widget.LinearLayout col = new android.widget.LinearLayout(this);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        pv = new WebView(this);
        pv.setBackgroundColor(Color.BLACK);
        pv.setVisibility(View.GONE);
        int pw = getResources().getDisplayMetrics().widthPixels;
        col.addView(pv, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, pw * 9 / 16));
        col.addView(web, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        fullHolder = new FrameLayout(this);
        fullHolder.setBackgroundColor(Color.BLACK);
        fullHolder.setVisibility(View.GONE);
        root.addView(fullHolder, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(true);           // חלונות חדשים (לוגו יוטיוב, "צפה ביוטיוב") – נחסמים ב-onCreateWindow
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        // 🔑 כמו כרום רגיל – כדי שגוגל תאפשר להתחבר
        String ua = s.getUserAgentString().replace("; wv)", ")").replaceAll("Version/[0-9.]+ ", "");
        s.setUserAgentString(ua);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);  // החשבון בתשלום עובד גם בנגן המוטמע

        web.addJavascriptInterface(new Bridge(), "YTB");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;          // בתוך נגן יוטיוב – מותר (רק השירים שלנו, נבדק בדף)
                return !allowTop(r.getUrl().toString());
            }
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith(page.replace("songs.html", "__local/"))) return serveLocal(Uri.decode(u.substring(u.indexOf("__local/") + 8)), r);
                return null;
            }
            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) {
                if (r.isForMainFrame() && r.getUrl().toString().startsWith(page)) loadOffline();   // 📡 אין אינטרנט – העותק שבתוך האפליקציה
            }
            @Override
            public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) { recreate(); return true; }
            @Override
            public void onPageFinished(WebView v, String url) {
                CookieManager.getInstance().flush();
                // סיום התחברות: הגענו ליוטיוב → חוזרים למעטפת
                if (loginMode && isYoutubeHome(url)) { loginMode = false; v.loadUrl(page); }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView v, boolean dialog, boolean user, Message m) { return false; } // ❌ אין חלונות חדשים
            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                fullView = view; fullCb = cb;
                fullHolder.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullHolder.setVisibility(View.VISIBLE);
            }
            @Override
            public void onHideCustomView() { exitFull(); }
        });
        setupPlayer(ua);
        String q = getIntent().getStringExtra("q");
        web.loadUrl(page + "?t=" + System.currentTimeMillis() + (q != null && !q.isEmpty() ? "&q=" + Uri.encode(q) : ""));
        tts = new android.speech.tts.TextToSpeech(getApplicationContext(), st -> {
            if (st != android.speech.tts.TextToSpeech.SUCCESS) return;
            int r = tts.setLanguage(new Locale("he", "IL"));
            if (r < 0) r = tts.setLanguage(new Locale("iw", "IL"));
            ttsOk = r >= 0;
        });   // תמיד הגרסה הכי חדשה של הדף
    }

    // ================= ▶ נגן דף-הצפייה (עוקף את חסימת ההטמעה של יוטיוב) =================
    private static final String PV_JS =
        "(function(){if(!window.__cc){window.__cc=1;" +
        "var st=document.createElement('style');st.textContent='ytm-mobile-topbar-renderer,header,#header-bar,ytm-pivot-bar-renderer,.mobile-topbar-header,ytm-companion-slot,.ytm-autonav-bar,ytm-item-section-renderer[section-identifier=related-items],ytm-comments-entry-point-header-renderer{display:none!important}html,body{overflow:hidden!important;background:#000!important}';" +
        "document.documentElement.appendChild(st);" +
        "setInterval(function(){scrollTo(0,0);var v=document.querySelector('video');if(!v)return;" +
        "if(window.__want==='play'&&v.paused&&!v.ended)v.play().catch(function(){});" +
        "PB.st(v.paused?0:1,v.ended?1:0,Math.floor(v.currentTime||0),Math.floor(v.duration||0));},700);}" +
        "})()";

    private static String vidOf(String url) {
        try {
            Uri u = Uri.parse(url); String h = host(url);
            if (!(h.equals("youtube.com") || h.endsWith(".youtube.com"))) return null;
            String p = u.getPath() == null ? "" : u.getPath();
            if (p.startsWith("/watch")) return u.getQueryParameter("v");
            if (p.startsWith("/shorts/")) return p.substring(8).split("/")[0];
            return null;
        } catch (Exception e) { return null; }
    }

    /** הסרטון שנפתח לא מאושר / יציאה לדף אחר → חוזרים, והדף עובר לשיר הבא */
    private void pvGuard(String url) {
        String id = vidOf(url);
        if (id != null && okIds.contains(id)) {
            if (!id.equals(curId)) { curId = id; js("window.onPbNow&&onPbNow(" + JSONObject.quote(id) + ")"); }
            return;
        }
        if (url.startsWith("about:")) return;
        try { pv.stopLoading(); } catch (Exception ignored) {}
        js("window.onPbBlocked&&onPbBlocked()");
    }

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface", "ClickableViewAccessibility"})
    private void setupPlayer(String ua) {
        if (android.os.Build.VERSION.SDK_INT >= 26) pv.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings s = pv.getSettings();
        s.setBlockNetworkImage(true);              // 🐢 בלי תמונות של סרטונים מומלצים (מוסתרים ממילא) – חוסך זיכרון
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setUserAgentString(ua);
        CookieManager.getInstance().setAcceptThirdPartyCookies(pv, true);
        pv.setVerticalScrollBarEnabled(false);
        pv.setHorizontalScrollBarEnabled(false);
        pv.setOnTouchListener((v, e) -> e.getAction() == android.view.MotionEvent.ACTION_MOVE);   // בלי גלילה לסרטונים מומלצים
        pv.addJavascriptInterface(new Object() {
            @JavascriptInterface public void st(int playing, int ended, int t, int d) {
                js("window.onPb&&onPb({p:" + playing + ",e:" + ended + ",t:" + t + ",d:" + d + "})");
            }
        }, "PB");
        pv.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                String id = vidOf(r.getUrl().toString());
                if (id != null && okIds.contains(id)) return false;
                js("window.onPbBlocked&&onPbBlocked()");
                return true;                                            // ❌ כל קישור אחר – חסום
            }
            @Override public void doUpdateVisitedHistory(WebView v, String url, boolean reload) { pvGuard(url); }
            @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) { recreate(); return true; }   // 🐢 בלי קריסה בנגן חלש
            @Override public void onPageFinished(WebView v, String url) {
                CookieManager.getInstance().flush();
                v.evaluateJavascript(PV_JS, null);
            }
        });
        pv.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean user, Message m) { return false; }
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                fullView = view; fullCb = cb;
                fullHolder.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullHolder.setVisibility(View.VISIBLE);
            }
            @Override public void onHideCustomView() { exitFull(); }
            @Override public void onProgressChanged(WebView v, int p) { if (p > 60) v.evaluateJavascript(PV_JS, null); }
        });
    }

    /** דף מיוטיוב כמו מדפדפן רגיל (כדי לקבל את כל הנתונים) */
    private static String ytGet(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36");
        c.setRequestProperty("Accept-Language", "he-IL,he;q=0.9");
        c.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) { String l; while ((l = r.readLine()) != null) sb.append(l); }
        c.disconnect();
        return sb.toString();
    }

    private static final java.util.regex.Pattern P_ID = java.util.regex.Pattern.compile("\"(?:videoId|contentId)\"\\s*:\\s*\"([\\w-]{11})\"");
    private static final java.util.regex.Pattern P_TT = java.util.regex.Pattern.compile("\"title\"\\s*:\\s*\\{\\s*\"runs\"\\s*:\\s*\\[\\s*\\{\\s*\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final java.util.regex.Pattern P_CT = java.util.regex.Pattern.compile("\"continuationCommand\"\\s*:\\s*\\{\\s*\"token\"\\s*:\\s*\"([^\"]+)\"");

    /** מוסיף את הסרטונים שבקטע (JSON/HTML) לרשימה; מחזיר את טוקן ההמשך האחרון (או null) */
    private static String parseChunk(String h, JSONArray out, java.util.Set<String> seen) throws Exception {
        java.util.regex.Matcher m = P_ID.matcher(h);
        while (m.find()) {
            String id = m.group(1);
            if (!seen.add(id)) continue;
            String t = "";
            java.util.regex.Matcher tm = P_TT.matcher(h.substring(m.end(), Math.min(h.length(), m.end() + 3000)));
            if (tm.find()) try { t = new JSONArray("[\"" + tm.group(1) + "\"]").getString(0); } catch (Exception ignored) {}
            out.put(new JSONObject().put("id", id).put("t", t));
        }
        String tok = null;
        java.util.regex.Matcher c = P_CT.matcher(h);
        while (c.find()) tok = c.group(1);
        return tok;
    }

    private static String ytPost(String url, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setDoOutput(true); c.setRequestMethod("POST");
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36");
        c.setRequestProperty("Accept-Language", "he-IL,he;q=0.9");
        try (java.io.OutputStream o = c.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) { String l; while ((l = r.readLine()) != null) sb.append(l); }
        c.disconnect();
        return sb.toString();
    }

    /** כל הסרטונים של ערוץ (דף רשימת ההעלאות + דפי המשך). כל דף נשלח מיד לדף השירים */
    private void fetchList(String ch) throws Exception {
        // דף הרשימה לפעמים לא מעודכן (בעיקר בערוצים גדולים / בסינון) – לכן מוסיפים בראש את ה-RSS של הערוץ: 15 החדשים ביותר
        JSONArray out = new JSONArray();
        java.util.Set<String> seen = new java.util.HashSet<>();
        try {
            String x = ytGet("https://www.youtube.com/feeds/videos.xml?channel_id=" + ch);
            java.util.regex.Matcher e = java.util.regex.Pattern.compile("<yt:videoId>([\\w-]{11})</yt:videoId>.*?<title>([^<]*)</title>", java.util.regex.Pattern.DOTALL).matcher(x);
            while (e.find()) if (seen.add(e.group(1))) out.put(new JSONObject().put("id", e.group(1)).put("t", android.text.Html.fromHtml(e.group(2)).toString()));
        } catch (Exception ignored) {}
        if (out.length() == 0) try {   // אין RSS כרגע → 12 הראשונים מלשונית "סרטונים"
            JSONArray v = new JSONArray();
            parseChunk(ytGet("https://www.youtube.com/channel/" + ch + "/videos?hl=he"), v, new java.util.HashSet<>());
            for (int k = 0; k < Math.min(12, v.length()); k++) if (seen.add(v.getJSONObject(k).getString("id"))) out.put(v.get(k));
        } catch (Exception ignored) {}
        String h = "", tok = null;
        boolean okList = false;
        try { h = ytGet("https://www.youtube.com/playlist?list=UU" + ch.substring(2) + "&hl=he"); int n = out.length(); tok = parseChunk(h, out, seen); okList = tok != null || out.length() > n; } catch (Exception ignored) {}
        java.util.regex.Matcher km = java.util.regex.Pattern.compile("\"INNERTUBE_API_KEY\"\\s*:\\s*\"([^\"]+)\"").matcher(h);
        java.util.regex.Matcher vm = java.util.regex.Pattern.compile("\"INNERTUBE_CLIENT_VERSION\"\\s*:\\s*\"([^\"]+)\"").matcher(h);
        if (km.find()) ytKey = km.group(1);
        if (vm.find()) ytVer = vm.group(1);
        if (okList) nextTok.put(ch, tok == null ? "" : tok);
        js("window.gotList&&gotList(" + JSONObject.quote(ch) + "," + out + ")");
    }

    private volatile String ytKey = null, ytVer = "2.20241201.00.00";
    /** טוקן ההמשך של כל ערוץ ("" = הגענו לסוף) */
    private final java.util.Map<String, String> nextTok = new java.util.concurrent.ConcurrentHashMap<>();

    /** ➕ עוד דף אחד (כ-100) – רק כשנחמן מתקרב לסוף הרשימה, כדי לא להעמיס על הנגן */
    private void fetchMore(String ch) throws Exception {
        String tok = nextTok.get(ch);
        if (tok == null) throw new Exception("not loaded");
        JSONArray add = new JSONArray();
        if (!tok.isEmpty()) {
            String body = new JSONObject()
                .put("context", new JSONObject().put("client", new JSONObject().put("clientName", "WEB").put("clientVersion", ytVer).put("hl", "he").put("gl", "IL")))
                .put("continuation", tok).toString();
            String nt = parseChunk(ytPost("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false" + (ytKey != null ? "&key=" + ytKey : ""), body), add, new java.util.HashSet<>());
            nextTok.put(ch, nt == null || add.length() == 0 || nt.equals(tok) ? "" : nt);
        }
        js("window.gotList&&gotList(" + JSONObject.quote(ch) + "," + add + ",1," + (nextTok.get(ch).isEmpty() ? 1 : 0) + ")");
    }

    /** 📡 בלי אינטרנט: אותו דף מתוך האפליקציה (באותה כתובת – כדי שהשירים השמורים יתנגנו) */
    private boolean offlineLoaded = false;
    private void loadOffline() {
        if (offlineLoaded) return; offlineLoaded = true;
        try (java.io.InputStream in = getAssets().open("songs.html")) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            web.loadDataWithBaseURL(page, bo.toString("UTF-8"), "text/html", "UTF-8", null);
        } catch (Exception ignored) {}
    }

    // ================= 🎧 שירים לאופליין (בכרטיס הזיכרון) =================
    private java.io.File songsDir() {
        java.io.File[] ds = getExternalFilesDirs(android.os.Environment.DIRECTORY_MUSIC);
        java.io.File d = null;
        if (ds != null) { for (int i = ds.length - 1; i >= 0; i--) if (ds[i] != null) { d = ds[i]; break; } } // אחרון = כרטיס זיכרון אם יש
        if (d == null) d = new java.io.File(getFilesDir(), "songs");
        d.mkdirs();
        return d;
    }
    /** זיכרון הנגן */
    private java.io.File inDir() {
        java.io.File[] ds = getExternalFilesDirs(android.os.Environment.DIRECTORY_MUSIC);
        java.io.File d = ds != null && ds.length > 0 && ds[0] != null ? ds[0] : new java.io.File(getFilesDir(), "songs");
        d.mkdirs();
        return d;
    }
    /** כרטיס הזיכרון, או null אם אין כרטיס */
    private java.io.File sdDir() {
        try {
            java.io.File[] ds = getExternalFilesDirs(android.os.Environment.DIRECTORY_MUSIC);
            if (ds != null) for (int i = ds.length - 1; i >= 1; i--)
                if (ds[i] != null && android.os.Environment.MEDIA_MOUNTED.equals(android.os.Environment.getExternalStorageState(ds[i]))) { ds[i].mkdirs(); return ds[i]; }
        } catch (Exception ignored) {}
        return null;
    }
    /** שיר שמור – בכרטיס או בנגן */
    private java.io.File songFile(String name) {
        java.io.File sd = sdDir();
        if (sd != null) { java.io.File f = new java.io.File(sd, safeName(name)); if (f.isFile()) return f; }
        return new java.io.File(inDir(), safeName(name));
    }
    private static String safeName(String n) { return n == null ? "" : n.replaceAll("[\\\\/:*?\"<>|]", "_").trim(); }

    private android.webkit.WebResourceResponse serveLocal(String name, WebResourceRequest r) {
        try {
            java.io.File f = songFile(name);
            if (!f.isFile()) return new android.webkit.WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, new java.io.ByteArrayInputStream(new byte[0]));
            long len = f.length(), from = 0, to = len - 1;
            String rg = r.getRequestHeaders() == null ? null : r.getRequestHeaders().get("Range");
            java.util.Map<String, String> hd = new java.util.HashMap<>();
            hd.put("Accept-Ranges", "bytes"); hd.put("Access-Control-Allow-Origin", "*");
            String mime = name.toLowerCase(Locale.US).endsWith(".m4a") ? "audio/mp4" : "audio/mpeg";
            java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "r");
            if (rg != null && rg.startsWith("bytes=")) {
                String[] a = rg.substring(6).split("-", -1);
                if (!a[0].isEmpty()) from = Long.parseLong(a[0].trim());
                if (a.length > 1 && !a[1].trim().isEmpty()) to = Math.min(len - 1, Long.parseLong(a[1].trim()));
                raf.seek(from);
                final long cnt = to - from + 1;
                hd.put("Content-Range", "bytes " + from + "-" + to + "/" + len); hd.put("Content-Length", String.valueOf(cnt));
                java.io.InputStream in = new java.io.BufferedInputStream(new java.io.FileInputStream(raf.getFD()) {
                    long left = cnt;
                    @Override public int read() throws java.io.IOException { if (left <= 0) return -1; left--; return super.read(); }
                    @Override public int read(byte[] b, int o, int l) throws java.io.IOException { if (left <= 0) return -1; int n = super.read(b, o, (int) Math.min(l, left)); if (n > 0) left -= n; return n; }
                });
                return new android.webkit.WebResourceResponse(mime, null, 206, "Partial Content", hd, in);
            }
            hd.put("Content-Length", String.valueOf(len));
            return new android.webkit.WebResourceResponse(mime, null, 200, "OK", hd, new java.io.FileInputStream(raf.getFD()));
        } catch (Exception e) { return null; }
    }

    private String httpGet(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setInstanceFollowRedirects(true);
        int code = c.getResponseCode();
        for (int i = 0; i < 5 && (code == 301 || code == 302 || code == 303 || code == 307); i++) {   // Apps Script מפנה לשרת אחר
            String loc = c.getHeaderField("Location"); c.disconnect();
            c = (HttpURLConnection) new URL(loc).openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(30000); code = c.getResponseCode();
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) { String l; while ((l = r.readLine()) != null) sb.append(l); }
        c.disconnect();
        return sb.toString();
    }

    private void js(String code) { runOnUiThread(() -> { try { web.evaluateJavascript(code, null); } catch (Exception ignored) {} }); }

    private void exitFull() {
        if (fullView != null) { fullHolder.removeView(fullView); fullView = null; }
        fullHolder.setVisibility(View.GONE);
        if (fullCb != null) { try { fullCb.onCustomViewHidden(); } catch (Exception ignored) {} fullCb = null; }
    }

    private static String host(String url) {
        try { String h = Uri.parse(url).getHost(); return h == null ? "" : h.toLowerCase(Locale.US); } catch (Exception e) { return ""; }
    }

    private boolean isYoutubeHome(String url) {
        String h = host(url);
        if (!(h.equals("youtube.com") || h.endsWith(".youtube.com"))) return false;
        String p = Uri.parse(url).getPath();
        return p == null || !(p.startsWith("/signin") || p.startsWith("/embed"));
    }

    /** מה מותר לפתוח במסך הראשי */
    private boolean allowTop(String url) {
        if (url.startsWith(page)) return true;
        if (!loginMode) return false;
        String h = host(url);
        // בזמן התחברות בלבד: דפי ההתחברות של גוגל, וחזרה ליוטיוב (מיד חוזרים למעטפת)
        return h.equals("accounts.google.com") || h.equals("accounts.youtube.com") || h.equals("accounts.google.co.il")
            || h.equals("www.google.com") && Uri.parse(url).getPath() != null && Uri.parse(url).getPath().startsWith("/accounts")
            || h.equals("youtube.com") || h.equals("www.youtube.com") || h.equals("m.youtube.com");
    }

    private boolean signedIn() {
        String c = CookieManager.getInstance().getCookie("https://www.youtube.com");
        return c != null && (c.contains("SAPISID=") || c.contains("LOGIN_INFO="));
    }

    private void askPin(Runnable ok) {
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        Pin.noAutofill(e);
        new android.app.AlertDialog.Builder(this)
            .setTitle("🔒 רק אבא – הקוד של חסימה חכמה")
            .setView(e)
            .setPositiveButton("אישור", (d, w) -> {
                if (Pin.check(this, e.getText().toString())) ok.run();
                else if (Pin.locked(this)) Pin.show(this);
                else android.widget.Toast.makeText(this, "קוד שגוי", android.widget.Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("ביטול", null)
            .show();
    }

    class Bridge {
        @JavascriptInterface public boolean signed() { return signedIn(); }

        /** 🔑 אבא מתחבר לחשבון (פעם אחת) – אחרי הקוד */
        @JavascriptInterface public void login() {
            runOnUiThread(() -> askPin(() -> {
                loginMode = true;
                String back = "https://www.youtube.com/signin?action_handle_signin=true&app=m&next=%2F";
                try { web.loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&hl=he&passive=true&continue=" + URLEncoder.encode(back, "UTF-8")); } catch (Exception ignored) {}
            }));
        }

        /** 🚪 התנתקות – גם רק עם הקוד */
        @JavascriptInterface public void logout() {
            runOnUiThread(() -> askPin(() -> {
                CookieManager.getInstance().removeAllCookies(v -> { CookieManager.getInstance().flush(); web.loadUrl(page); });
            }));
        }

        /** שמות השירים (oEmbed של יוטיוב – בלי מפתח). מחזיר ל-window.gotTitles({id:title}) */
        @JavascriptInterface public void titles(final String idsJson) {
            new Thread(() -> {
                JSONObject out = new JSONObject();
                try {
                    JSONArray a = new JSONArray(idsJson);
                    for (int i = 0; i < a.length(); i++) {
                        String id = a.optString(i, "");
                        if (!id.matches("[A-Za-z0-9_-]{6,20}")) continue;
                        try {
                            HttpURLConnection c = (HttpURLConnection) new URL("https://www.youtube.com/oembed?format=json&url=" +
                                URLEncoder.encode("https://www.youtube.com/watch?v=" + id, "UTF-8")).openConnection();
                            c.setConnectTimeout(8000); c.setReadTimeout(8000);
                            if (c.getResponseCode() == 200) {
                                StringBuilder sb = new StringBuilder();
                                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) { String l; while ((l = r.readLine()) != null) sb.append(l); }
                                out.put(id, new JSONObject(sb.toString()).optString("title", ""));
                            }
                            c.disconnect();
                        } catch (Exception ignored) {}
                        if ((i + 1) % 10 == 0 || i == a.length() - 1) {
                            final String js = out.toString();
                            runOnUiThread(() -> web.evaluateJavascript("window.gotTitles&&gotTitles(" + js + ")", null));
                        }
                    }
                } catch (Exception ignored) {}
            }).start();
        }

        /** כתובת הסקריפט של תיקיית הדרייב (אם אבא הגדיר באפליקציית ההורים) */
        @JavascriptInterface public String cfgUrl() { return Cfg.cfg(SongsActivity.this).optString("songsUrl", ""); }

        /** רשימת השירים בתיקיית הדרייב של אבא → window.gotDrive(json) */
        @JavascriptInterface public void driveList(final String url) {
            new Thread(() -> {
                String res = "{\"ok\":false}";
                try { if (url != null && url.startsWith("https://script.google.com/")) res = httpGet(url); } catch (Exception ignored) {}
                final String out = JSONObject.quote(res);
                js("window.gotDrive&&gotDrive(" + out + ")");
            }).start();
        }

        /** אילו שירים כבר שמורים בנגן */
        @JavascriptInterface public String saved() {
            JSONArray a = new JSONArray();
            java.util.Set<String> seen = new java.util.HashSet<>();
            java.io.File sd = sdDir();
            for (java.io.File dir : new java.io.File[]{sd, inDir()}) {
                java.io.File[] fs = dir == null ? null : dir.listFiles();
                if (fs != null) for (java.io.File f : fs) if (f.isFile() && !f.getName().endsWith(".part") && seen.add(f.getName())) {
                    try { a.put(new JSONObject().put("n", f.getName()).put("s", f.length()).put("w", dir == sd ? "sd" : "in")); } catch (Exception ignored) {}
                }
            }
            return a.toString();
        }

        @JavascriptInterface public String space() {
            java.io.File d = songsDir(), sd = sdDir();
            try { return new JSONObject().put("free", d.getUsableSpace()).put("sd", sd != null).put("fin", inDir().getUsableSpace()).put("fsd", sd == null ? -1 : sd.getUsableSpace()).toString(); } catch (Exception e) { return "{}"; }
        }

        /** ⬇️ שמירת שיר מהדרייב לאופליין → dlProg(id,pct) / dlDone(id,ok) */
        @JavascriptInterface public void download(final String id, final String name) { downloadTo(id, name, ""); }

        /** where: "sd" = כרטיס הזיכרון, "in" = זיכרון הנגן, ריק = ברירת המחדל */
        @JavascriptInterface public void downloadTo(final String id, final String name, final String where) {
            if (id == null || !id.matches("[A-Za-z0-9_-]{10,80}")) return;
            new Thread(() -> {
                java.io.File sd = sdDir(), dir = "in".equals(where) ? inDir() : "sd".equals(where) && sd != null ? sd : songsDir(), part = new java.io.File(dir, safeName(name) + ".part"), fin = new java.io.File(dir, safeName(name));
                boolean ok = false;
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL("https://drive.usercontent.google.com/download?export=download&confirm=t&id=" + id).openConnection();
                    c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setInstanceFollowRedirects(true);
                    int code = c.getResponseCode();
                    String ct = c.getContentType() == null ? "" : c.getContentType();
                    if (code == 200 && !ct.startsWith("text/html")) {
                        long total = c.getContentLengthLong(), got = 0; int last = -1;
                        try (java.io.InputStream in = c.getInputStream(); java.io.FileOutputStream out = new java.io.FileOutputStream(part)) {
                            byte[] buf = new byte[32768]; int n;
                            while ((n = in.read(buf)) > 0) {
                                out.write(buf, 0, n); got += n;
                                int pct = total > 0 ? (int) (got * 100 / total) : -1;
                                if (pct != last && (pct % 5 == 0)) { last = pct; js("window.dlProg&&dlProg(" + JSONObject.quote(id) + "," + pct + ")"); }
                            }
                        }
                        ok = got > 10000 && part.renameTo(fin);
                    }
                    c.disconnect();
                } catch (Exception ignored) {}
                if (!ok) part.delete();
                js("window.dlDone&&dlDone(" + JSONObject.quote(id) + "," + ok + ")");
            }).start();
        }

        /** 🗑️ מחיקת שיר שמור */
        @JavascriptInterface public boolean del(String name) { return songFile(name).delete(); }

        @JavascriptInterface public String localUrl(String name) { return page.replace("songs.html", "__local/") + Uri.encode(safeName(name)); }

        /** 🔍 בדיקה: האם הסינון (DNS) מכריח "מצב מוגבל" ביוטיוב */
        @JavascriptInterface public String ytDns() {
            try {
                java.util.Set<String> yt = new java.util.HashSet<>(), r = new java.util.HashSet<>(), rm = new java.util.HashSet<>();
                for (java.net.InetAddress a : java.net.InetAddress.getAllByName("www.youtube.com")) yt.add(a.getHostAddress());
                for (java.net.InetAddress a : java.net.InetAddress.getAllByName("restrict.youtube.com")) r.add(a.getHostAddress());
                for (java.net.InetAddress a : java.net.InetAddress.getAllByName("restrictmoderate.youtube.com")) rm.add(a.getHostAddress());
                yt.retainAll(new java.util.HashSet<String>() {{ addAll(r); addAll(rm); }});
                return yt.isEmpty() ? "free" : (r.containsAll(yt) ? "strict" : "moderate");
            } catch (Exception e) { return "err"; }
        }

        /** 📺 הערוצים שאבא אישר (מאפליקציית ההורים) – [{u,n}] */
        @JavascriptInterface public String channels() {
            JSONArray a = Cfg.cfg(SongsActivity.this).optJSONArray("ytCh");
            return a == null ? "[]" : a.toString();
        }

        /** קישור ערוץ (@שם / channel/UC…) → מזהה ערוץ ושם. חוזר ל-window.gotCh(u, {id,n}) ונשמר בזיכרון */
        @JavascriptInterface public void resolve(final String u) {
            if (u == null || !u.matches("https?://(www\\.|m\\.)?youtube\\.com/.*")) return;
            String cached = Cfg.p(SongsActivity.this).getString("ytch_" + u, "");
            if (!cached.isEmpty()) { js("window.gotCh&&gotCh(" + JSONObject.quote(u) + "," + cached + ")"); return; }
            new Thread(() -> {
                try {
                    String id = null, n = "";
                    java.util.regex.Matcher m0 = java.util.regex.Pattern.compile("/channel/(UC[\\w-]{22})").matcher(u);
                    if (m0.find()) id = m0.group(1);
                    String html = ytGet(u.split("\\?")[0]);
                    if (id == null) {
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"(?:externalId|channelId)\":\"(UC[\\w-]{22})\"").matcher(html);
                        if (m.find()) id = m.group(1);
                    }
                    if (id == null) {
                        java.util.regex.Matcher m2 = java.util.regex.Pattern.compile("(?:youtube\\.com/channel/|\"browseId\":\")(UC[\\w-]{22})").matcher(html);
                        if (m2.find()) id = m2.group(1);
                    }
                    java.util.regex.Matcher t = java.util.regex.Pattern.compile("<meta property=\"og:title\" content=\"([^\"]*)\"").matcher(html);
                    if (t.find()) n = android.text.Html.fromHtml(t.group(1)).toString();
                    if (id != null) {
                        String js = new JSONObject().put("id", id).put("n", n).toString();
                        Cfg.p(SongsActivity.this).edit().putString("ytch_" + u, js).apply();
                        js("window.gotCh&&gotCh(" + JSONObject.quote(u) + "," + js + ")");
                        return;
                    }
                } catch (Exception ignored) {}
                js("window.gotCh&&gotCh(" + JSONObject.quote(u) + ",{fail:1})");
            }).start();
        }

        /** 🙋 בקשה לערוץ חדש – מגיעה לאבא (רשימת בקשות + הודעה בצ'אט) */
        @JavascriptInterface public void reqCh(final String txt) {
            if (txt == null || txt.trim().isEmpty()) return;
            final String t = txt.trim().length() > 200 ? txt.trim().substring(0, 200) : txt.trim();
            new Thread(() -> {
                try {
                    String id = Cfg.deviceId(SongsActivity.this);
                    Fb.put("d/" + id + "/chReq/" + System.currentTimeMillis(), new JSONObject().put("t", t).put("at", System.currentTimeMillis()).toString());
                } catch (Exception ignored) {}
                ChatActivity.sendMsg(getApplicationContext(), "📺 בקשה לערוץ חדש ב\"השירים של אבא\": " + t);
            }).start();
        }

        /** 🎙️ האזנה רציפה לפקודות (שיר הבא / עצור / המשך…) – בלי כפתור */
        @JavascriptInterface public boolean voiceOk() { return Voice.available(SongsActivity.this); }
        @JavascriptInterface public void voiceOn() { voiceWanted = true; Voice.startLoop(SongsActivity.this, web); }
        @JavascriptInterface public void voiceOff() { voiceWanted = false; Voice.stopLoop(); }
        /** 🔊 עוצמה: +1 / -1 */
        @JavascriptInterface public void vol(int d) {
            try { ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, d > 0 ? android.media.AudioManager.ADJUST_RAISE : android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI); } catch (Exception ignored) {}
        }
        @JavascriptInterface public void say(String t) { if (ttsOk && t != null) tts.speak(t, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "s"); }

        /** ▶ נגן דף-הצפייה קיים בגרסה הזאת */
        @JavascriptInterface public boolean nat() { return true; }

        /** רשימת הסרטונים של ערוץ → window.gotList(ch, [{id,t}]) */
        @JavascriptInterface public void list(final String ch) {
            if (ch == null || !ch.matches("UC[\\w-]{22}")) return;
            new Thread(() -> {
                try { fetchList(ch); } catch (Exception e) { js("window.gotList&&gotList(" + JSONObject.quote(ch) + ",[])"); }
            }).start();
        }

        /** עוד דף מהרשימה → window.gotList(ch, [...], 1, done) */
        @JavascriptInterface public void more(final String ch) {
            if (ch == null) return;
            new Thread(() -> {
                try { fetchMore(ch); } catch (Exception e) { js("window.gotList&&gotList(" + JSONObject.quote(ch) + ",null,1,0)"); }
            }).start();
        }

        /** ניגון סרטון מאושר. ok = כל המזהים המאושרים (JSON) */
        @JavascriptInterface public void play(final String id, final String ok) {
            if (id == null || !id.matches("[\\w-]{11}")) return;
            try { JSONArray a = new JSONArray(ok); okIds.clear(); for (int i = 0; i < a.length(); i++) okIds.add(a.optString(i)); } catch (Exception ignored) {}
            okIds.add(id);
            runOnUiThread(() -> {
                curId = id;
                pv.setVisibility(View.VISIBLE);
                pv.loadUrl("https://m.youtube.com/watch?v=" + id + "&hl=he");
                pv.postDelayed(() -> pv.evaluateJavascript("window.__want='play'", null), 1500);
            });
        }

        /** play / pause / seek0 */
        @JavascriptInterface public void pc(final String c) {
            final String code = "play".equals(c) ? "window.__want='play';var v=document.querySelector('video');v&&v.play();"
                : "pause".equals(c) ? "window.__want='pause';var v=document.querySelector('video');v&&v.pause();"
                : "seek0".equals(c) ? "var v=document.querySelector('video');if(v){v.currentTime=0;}" : null;
            if (code != null) runOnUiThread(() -> pv.evaluateJavascript(code, null));
        }

        @JavascriptInterface public void pvHide() {
            runOnUiThread(() -> { pv.evaluateJavascript("window.__want='pause';var v=document.querySelector('video');v&&v.pause();", null); pv.setVisibility(View.GONE); });
        }

        @JavascriptInterface public void close() { runOnUiThread(SongsActivity.this::finish); }
    }

    @Override
    public void onBackPressed() {
        if (fullView != null) { exitFull(); return; }
        if (loginMode) { loginMode = false; web.loadUrl(page); return; }
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript("!!(window.backSheet&&backSheet())", v -> { if (!"true".equals(v) && !isFinishing()) super.onBackPressed(); });   // חלון פתוח בדף – חזרה סוגרת אותו
    }

    @Override
    protected void onPause() { super.onPause(); Voice.stopLoop(); }

    @Override
    protected void onResume() { super.onResume(); if (voiceWanted) Voice.startLoop(this, web); if (web != null) js("window.onSongsResume&&onSongsResume()"); }

    @Override
    public void onRequestPermissionsResult(int rc, String[] p, int[] g) {
        super.onRequestPermissionsResult(rc, p, g);
        if (rc == 7731 && g.length > 0 && g[0] == android.content.pm.PackageManager.PERMISSION_GRANTED && voiceWanted) Voice.startLoop(this, web);
    }

    @Override
    protected void onDestroy() {
        try { web.destroy(); } catch (Exception ignored) {}
        try { pv.destroy(); } catch (Exception ignored) {}
        try { if (tts != null) tts.shutdown(); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
