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
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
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
        String q = getIntent().getStringExtra("q");
        web.loadUrl(page + "?t=" + System.currentTimeMillis() + (q != null && !q.isEmpty() ? "&q=" + Uri.encode(q) : ""));
        tts = new android.speech.tts.TextToSpeech(getApplicationContext(), st -> {
            if (st != android.speech.tts.TextToSpeech.SUCCESS) return;
            int r = tts.setLanguage(new Locale("he", "IL"));
            if (r < 0) r = tts.setLanguage(new Locale("iw", "IL"));
            ttsOk = r >= 0;
        });   // תמיד הגרסה הכי חדשה של הדף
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
    private static String safeName(String n) { return n == null ? "" : n.replaceAll("[\\\\/:*?\"<>|]", "_").trim(); }

    private android.webkit.WebResourceResponse serveLocal(String name, WebResourceRequest r) {
        try {
            java.io.File f = new java.io.File(songsDir(), safeName(name));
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
            java.io.File[] fs = songsDir().listFiles();
            if (fs != null) for (java.io.File f : fs) if (f.isFile() && !f.getName().endsWith(".part")) {
                try { a.put(new JSONObject().put("n", f.getName()).put("s", f.length())); } catch (Exception ignored) {}
            }
            return a.toString();
        }

        @JavascriptInterface public String space() {
            java.io.File d = songsDir();
            boolean sd = false;
            try { sd = android.os.Environment.isExternalStorageRemovable(d); } catch (Exception ignored) {}
            try { return new JSONObject().put("free", d.getUsableSpace()).put("sd", sd).toString(); } catch (Exception e) { return "{}"; }
        }

        /** ⬇️ שמירת שיר מהדרייב לאופליין → dlProg(id,pct) / dlDone(id,ok) */
        @JavascriptInterface public void download(final String id, final String name) {
            if (id == null || !id.matches("[A-Za-z0-9_-]{10,80}")) return;
            new Thread(() -> {
                java.io.File dir = songsDir(), part = new java.io.File(dir, safeName(name) + ".part"), fin = new java.io.File(dir, safeName(name));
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
        @JavascriptInterface public boolean del(String name) { return new java.io.File(songsDir(), safeName(name)).delete(); }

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
                    String html = httpGet(u.split("\\?")[0]);
                    if (id == null) {
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"(?:externalId|channelId)\":\"(UC[\\w-]{22})\"").matcher(html);
                        if (m.find()) id = m.group(1);
                    }
                    java.util.regex.Matcher t = java.util.regex.Pattern.compile("<meta property=\"og:title\" content=\"([^\"]*)\"").matcher(html);
                    if (t.find()) n = android.text.Html.fromHtml(t.group(1)).toString();
                    if (id != null) {
                        String js = new JSONObject().put("id", id).put("n", n).toString();
                        Cfg.p(SongsActivity.this).edit().putString("ytch_" + u, js).apply();
                        js("window.gotCh&&gotCh(" + JSONObject.quote(u) + "," + js + ")");
                    }
                } catch (Exception ignored) {}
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

        @JavascriptInterface public void close() { runOnUiThread(SongsActivity.this::finish); }
    }

    @Override
    public void onBackPressed() {
        if (fullView != null) { exitFull(); return; }
        if (loginMode) { loginMode = false; web.loadUrl(page); return; }
        super.onBackPressed();
    }

    @Override
    protected void onPause() { super.onPause(); Voice.stopLoop(); }

    @Override
    protected void onResume() { super.onResume(); if (voiceWanted) Voice.startLoop(this, web); }

    @Override
    public void onRequestPermissionsResult(int rc, String[] p, int[] g) {
        super.onRequestPermissionsResult(rc, p, g);
        if (rc == 7731 && g.length > 0 && g[0] == android.content.pm.PackageManager.PERMISSION_GRANTED && voiceWanted) Voice.startLoop(this, web);
    }

    @Override
    protected void onDestroy() {
        try { web.destroy(); } catch (Exception ignored) {}
        try { if (tts != null) tts.shutdown(); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
