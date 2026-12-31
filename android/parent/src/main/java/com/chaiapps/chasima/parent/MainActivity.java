package com.chaiapps.chasima.parent;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** אפליקציית ההורה: מציגה את האתר של חסימה חכמה ומפעילה התראות קופצות. */
public class MainActivity extends Activity {

    private WebView web;

    static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("parent", Context.MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF0F1B3D);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0F1B3D"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setMediaPlaybackRequiresUserGesture(false);   // השמעה אוטומטית של מכשיר הקשר
        web.clearCache(true);
        web.addJavascriptInterface(new Bridge(), "ChasimaApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (u.toString().startsWith(BuildConfig.SITE)) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                return true;
            }

            @Override
            public void onReceivedError(WebView v, int code, String desc, String url) {
                v.loadData("<html dir=rtl><body style='background:#0f1b3d;color:#fff;font-family:sans-serif;text-align:center;padding-top:40%'>"
                        + "<h2>אין חיבור לאינטרנט</h2><p>בדוק את החיבור ונסה שוב</p>"
                        + "<button style='padding:14px 30px;font-size:18px;border-radius:14px;border:0;background:#22c55e;color:#fff' "
                        + "onclick='location.href=\"" + BuildConfig.SITE + "\"'>נסה שוב</button></body></html>", "text/html; charset=utf-8", "UTF-8");
            }
        });
        web.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public void onPermissionRequest(android.webkit.PermissionRequest r) {
                runOnUiThread(() -> {
                    boolean audio = java.util.Arrays.asList(r.getResources()).contains(android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE);
                    if (!audio) { r.deny(); return; }
                    if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        r.grant(new String[]{android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else {
                        if (Perm.ask(MainActivity.this, "mic", 55)) pendingMic = r;
                        else r.deny();   // חסום לתמיד → נפתחו ההגדרות
                    }
                });
            }
            @Override
            public boolean onShowFileChooser(WebView v, android.webkit.ValueCallback<Uri[]> cb, FileChooserParams fp) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                // 📷/🎥 צילום או הסרטה ישר לצ'אט
                String[] acc = fp.getAcceptTypes();
                String a0 = acc != null && acc.length > 0 && acc[0] != null ? acc[0] : "";
                if (fp.isCaptureEnabled() && (a0.startsWith("image") || a0.startsWith("video"))) {
                    try {
                        boolean vid = a0.startsWith("video");
                        java.io.File dir = getExternalCacheDir() != null ? getExternalCacheDir() : getCacheDir();
                        java.io.File f = new java.io.File(dir, "cap_" + System.currentTimeMillis() + (vid ? ".mp4" : ".jpg"));
                        capFile = f;
                        capUri = androidx.core.content.FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".fp", f);
                        Intent i = new Intent(vid ? android.provider.MediaStore.ACTION_VIDEO_CAPTURE : android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
                        i.putExtra(android.provider.MediaStore.EXTRA_OUTPUT, capUri);
                        i.setClipData(android.content.ClipData.newRawUri("", capUri));
                        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        if (vid) {
                            i.putExtra(android.provider.MediaStore.EXTRA_SIZE_LIMIT, 44L * 1024 * 1024);
                            i.putExtra(android.provider.MediaStore.EXTRA_DURATION_LIMIT, 180);
                            i.putExtra(android.provider.MediaStore.EXTRA_VIDEO_QUALITY, 1);
                        }
                        startActivityForResult(i, 78);
                        return true;
                    } catch (Exception e) { /* אין מצלמה – נופלים לבחירת קובץ */ }
                }
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    if (fp.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);   // 📎 כמה קבצים בבת אחת
                    startActivityForResult(Intent.createChooser(i, "בחר קבצים"), 77);
                } catch (Exception e) { fileCb = null; return false; }
                return true;
            }
        });
        setContentView(web);
        web.loadUrl(BuildConfig.SITE + tabHash(getIntent()));

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        askBattery();
        if (!prefs(this).getString("id", "").isEmpty()) AlertService.start(this);
    }

    private android.webkit.ValueCallback<Uri[]> fileCb;
    private Uri capUri;
    private java.io.File capFile;

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if ((req == 78 || req == 77) && fileCb != null) {
            // 📎 נבחרו כמה קבצים – מחזירים את כולם
            if (req == 77 && res == RESULT_OK && data != null && data.getClipData() != null && data.getClipData().getItemCount() > 1) {   // כמה קבצים
                android.content.ClipData cd = data.getClipData();
                Uri[] all = new Uri[cd.getItemCount()];
                for (int k = 0; k < all.length; k++) all[k] = cd.getItemAt(k).getUri();
                fileCb.onReceiveValue(all); fileCb = null; return;
            }
            Uri src = null;
            if (res == RESULT_OK) {
                if (req == 78 && capFile != null && capFile.exists() && capFile.length() > 0) src = capUri;
                else if (data != null && data.getData() != null) src = data.getData();
                // קובץ אחד שנבחר במצב "בחירה מרובה" – מגיע ב-ClipData ולא ב-getData()
                else if (data != null && data.getClipData() != null && data.getClipData().getItemCount() > 0) src = data.getClipData().getItemAt(0).getUri();
            }
            if (src == null) { fileCb.onReceiveValue(null); fileCb = null; return; }
            String mt = null;
            try { mt = getContentResolver().getType(src); } catch (Exception ignored) {}
            boolean vid = (mt != null && mt.startsWith("video/")) || (req == 78 && capFile != null && capFile.getName().endsWith(".mp4"));
            if (!vid) { fileCb.onReceiveValue(new Uri[]{src}); fileCb = null; return; }
            // 🎥 מכינים את הסרטון כך שינוגן בכל מכשיר (H.264 ‏720p)
            final Uri orig = src;
            final android.app.ProgressDialog pd = new android.app.ProgressDialog(this);
            pd.setMessage("⏳ מכין את הסרטון לשליחה…");
            pd.setCancelable(false);
            try { pd.show(); } catch (Exception ignored) {}
            VideoShrink.run(this, orig, out -> {
                try { pd.dismiss(); } catch (Exception ignored) {}
                Uri u = orig;
                if (out != null) { try { u = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".fp", out); } catch (Exception ignored) {} }
                if (fileCb != null) { fileCb.onReceiveValue(new Uri[]{u}); fileCb = null; }
            });
        }
    }

    private String tabHash(Intent i) {
        String t = i == null ? null : i.getStringExtra("tab");
        String k = i == null ? null : i.getStringExtra("kid");
        if (t != null && k != null && k.matches("[A-Za-z0-9_-]+")) return "#kid=" + k + "&" + t;   // התראה של ילד מסוים – נפתח אצלו
        return t == null ? "" : "#" + t;
    }

    private void askBattery() {
        SharedPreferences p = prefs(this);
        if (p.getBoolean("askedBattery", false)) return;
        p.edit().putBoolean("askedBattery", true).apply();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String t = i.getStringExtra("tab"), k = i.getStringExtra("kid");
        if (t == null) return;
        String kid = k != null && k.matches("[A-Za-z0-9_-]+") ? k : "";
        web.evaluateJavascript("try{kidGo('" + kid + "','" + t.replace("'", "") + "')}catch(e){}", null);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    private long pausedAt = 0;
    static volatile boolean inFront = false;

    @Override
    protected void onPause() {
        super.onPause();
        inFront = false;
        pausedAt = System.currentTimeMillis();
    }

    @Override
    protected void onResume() {
        super.onResume();
        inFront = true;
        // חוזרים לאפליקציה אחרי זמן – טוענים מחדש כדי שהחיבור יהיה טרי
        if (pausedAt > 0 && System.currentTimeMillis() - pausedAt > 60000 && web != null) web.reload();
        Updater.resume(this);
        // חזרה מההגדרות – מעדכנים את הדף
        if (web != null) for (String n : new String[]{"mic", "notif"}) permCb(n);
    }

    /** גשר בין האתר לאפליקציה: האתר מודיע לאיזה נגן התחברנו. */
    class Bridge {
        @JavascriptInterface
        public void setDevice(String id) {
            if (id == null || id.isEmpty()) return;
            prefs(MainActivity.this).edit().putString("id", id).apply();
            AlertService.start(MainActivity.this);
        }

        /** 👨‍👦‍👦 רשימת כל הילדים המחוברים – התראות מכולם, לא רק מהנבחר */
        @JavascriptInterface
        public void setKids(String json) {
            if (json == null || json.equals(prefs(MainActivity.this).getString("kids", ""))) return;
            prefs(MainActivity.this).edit().putString("kids", json).apply();
            AlertService.start(MainActivity.this);
        }

        @JavascriptInterface
        public void clearDevice() {
            prefs(MainActivity.this).edit().remove("id").apply();
            stopService(new Intent(MainActivity.this, AlertService.class));
        }

        /** בקשה לשרת דרך האפליקציה עצמה (עוקף מגבלות של דפדפן). התשובה חוזרת ל-window.__fbcb. */
        @JavascriptInterface
        public void http(final String cbId, final String method, final String path, final String body) {
            new Thread(() -> {
                int ok = 1; String res;
                try { res = Fb.raw(method, path, body == null || body.isEmpty() ? null : body); }
                catch (Exception e) { ok = 0; res = String.valueOf(e.getMessage()); }
                final String js = "window.__fbcb&&__fbcb(" + org.json.JSONObject.quote(cbId) + "," + ok + "," + org.json.JSONObject.quote(res == null ? "" : res) + ")";
                runOnUiThread(() -> { try { web.evaluateJavascript(js, null); } catch (Exception ignored) {} });
            }).start();
        }

        @JavascriptInterface
        public boolean getNetAlerts() { return prefs(MainActivity.this).getBoolean("netAlerts", true); }

        @JavascriptInterface
        public void setNetAlerts(boolean on) { prefs(MainActivity.this).edit().putBoolean("netAlerts", on).putString("netState", "").apply(); }

        @JavascriptInterface
        public int appVersion() { return BuildConfig.VERSION_CODE; }

        /** 📻 מכשיר קשר מושמע מקומית ע"י האפליקציה (לא ע"י הדף) */
        @JavascriptInterface
        public boolean hasPtt() { return true; }

        @JavascriptInterface
        public void pttStop() { Ptt.stopNow(); }

        @JavascriptInterface
        public boolean pttPlaying() { return Ptt.isPlaying(); }

        /** עדכון האפליקציה מתוכה: הורדה והתקנה בלי דפדפן. התקדמות חוזרת ל-window.__updMsg */
        @JavascriptInterface
        public void selfUpdate(boolean onlyIfNew) {
            Updater.Progress pr = msg -> {
                String js = "window.__updMsg&&__updMsg(" + org.json.JSONObject.quote(msg) + ")";
                try { web.evaluateJavascript(js, null); } catch (Exception ignored) {}
            };
            if (onlyIfNew) Updater.checkAndUpdate(MainActivity.this, pr, false);
            else Updater.run(MainActivity.this, pr);
        }

        @JavascriptInterface
        public void checkUpdate() {
            new Thread(() -> {
                int latest = Updater.latestBuild();
                String js = "window.__updAvail&&__updAvail(" + latest + "," + BuildConfig.VERSION_CODE + ")";
                runOnUiThread(() -> { try { web.evaluateJavascript(js, null); } catch (Exception ignored) {} });
            }).start();
        }

        @JavascriptInterface
        public String getDevice() {
            return prefs(MainActivity.this).getString("id", "");
        }

        /** שמירת קובץ מהצ'אט לתיקיית ההורדות */
        @JavascriptInterface
        public String saveFile(String name, String mime, String b64) {
            try {
                byte[] data = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                String safe = name == null || name.isEmpty() ? "file" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
                if (Build.VERSION.SDK_INT >= 29) {
                    android.content.ContentValues v = new android.content.ContentValues();
                    v.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, safe);
                    v.put(android.provider.MediaStore.Downloads.MIME_TYPE, mime == null || mime.isEmpty() ? "application/octet-stream" : mime);
                    Uri u = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    if (u == null) return "";
                    try (java.io.OutputStream o = getContentResolver().openOutputStream(u)) { o.write(data); }
                } else {
                    java.io.File dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);
                    dir.mkdirs();
                    try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(dir, safe))) { o.write(data); }
                }
                return safe;
            } catch (Exception e) { return ""; }
        }

        @JavascriptInterface
        public String permState(String name) { return Perm.state(MainActivity.this, name); }

        @android.webkit.JavascriptInterface
        public void askPerm(final String name) {
            runOnUiThread(() -> {
                int req = "mic".equals(name) ? 56 : "notif".equals(name) ? 57 : 58;
                if (!Perm.ask(MainActivity.this, name, req)) permCb(name);
            });
        }

        @android.webkit.JavascriptInterface
                public boolean isApp() {
            return true;
        }
    }

    /** 🎤 הקלטה קולית בצ'אט – ממתין לאישור מיקרופון */
    private android.webkit.PermissionRequest pendingMic;

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == 55 && pendingMic != null) {
            if (res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
                pendingMic.grant(new String[]{android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            else pendingMic.deny();
            pendingMic = null;
        }
        String name = req == 55 || req == 56 ? "mic" : req == 57 ? "notif" : req == 58 ? "camera" : null;
        if (name != null) {
            Perm.afterResult(this, name);
            permCb(name);
        }
    }

    private void permCb(String name) {
        final String st = Perm.state(this, name);
        runOnUiThread(() -> { try { web.evaluateJavascript("window.onPerm&&onPerm('" + name + "','" + st + "')", null); } catch (Exception ignored) {} });
    }

}
