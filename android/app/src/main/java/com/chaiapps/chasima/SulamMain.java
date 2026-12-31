package com.chaiapps.chasima;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.util.Locale;

/** "הסולם שלי" – סדר יום, ניקוד, סולם וקופה. המסך עצמו הוא דף HTML מתוך assets/sulam. */
public class SulamMain extends Activity {

    private WebView web;
    private TextToSpeech tts;
    private static java.lang.ref.WeakReference<SulamMain> live = new java.lang.ref.WeakReference<>(null);

    static final String[] BP_PKGS = {"com.chaiproductions.breslovpro.lite", "com.chaiproductions.breslovpro"};

    /** נתונים חדשים מברסלב PRO – אם המסך פתוח, מעבירים מיד לדף. */
    static void pushBp(String json) {
        SulamMain a = live.get();
        if (a == null || a.web == null) return;
        final String js = "window.onBp&&onBp(" + JSONObject.quote(json) + ")";
        a.runOnUiThread(() -> { try { a.web.evaluateJavascript(js, null); } catch (Exception ignored) {} });
    }

    /** איזה ברסלב PRO מותקן (קודם זה ששלח נתונים לאחרונה). */
    String bpPkg() { return bpPkgOf(this); }

    static String bpPkgOf(android.content.Context c) {
        String last = Cfg.p(c).getString("bpPkg", "");
        android.content.pm.PackageManager pm = c.getPackageManager();
        if (!last.isEmpty() && pm.getLaunchIntentForPackage(last) != null) return last;
        for (String p : BP_PKGS) if (pm.getLaunchIntentForPackage(p) != null) return p;
        return "";
    }
    private boolean ttsOk = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF1A1046);
        getWindow().setNavigationBarColor(0xFF140C3C);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#1A1046"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "Sulam");
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public void onPermissionRequest(android.webkit.PermissionRequest r) {
                runOnUiThread(() -> {
                    boolean audio = java.util.Arrays.asList(r.getResources()).contains(android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE);
                    if (!audio) { r.deny(); return; }
                    if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        r.grant(new String[]{android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else {
                        // אצל הילד אין גישה להגדרות – רק חלון האישור (אם חסום לתמיד, אבא מאשר ממסך ההורה)
                        if ("ask".equals(Perm.state(SulamMain.this, "mic"))) { pendingMic = r; Perm.ask(SulamMain.this, "mic", 55); }
                        else r.deny();
                    }
                });
            }
            @Override
            public boolean onShowFileChooser(WebView v, android.webkit.ValueCallback<android.net.Uri[]> cb, FileChooserParams fp) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try {
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
                    i.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    if (fp.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(android.content.Intent.createChooser(i, "בחר קבצים"), 77);
                } catch (Exception e) { fileCb = null; return false; }
                return true;
            }
        });
        setContentView(web);
        live = new java.lang.ref.WeakReference<>(this);
        String view = getIntent() != null ? getIntent().getStringExtra("view") : null;
        if (lockedNow()) view = "chatonly";
        web.loadUrl("file:///android_asset/sulam/index.html" + (view != null && view.matches("[a-z]+") ? "#" + view : ""));

        tts = new TextToSpeech(getApplicationContext(), st -> {
            if (st != TextToSpeech.SUCCESS) return;
            int r = tts.setLanguage(new Locale("he", "IL"));
            if (r < 0) r = tts.setLanguage(new Locale("iw", "IL"));
            ttsOk = r >= 0;
            tts.setSpeechRate(1.0f);
            tts.setPitch(1.05f);
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("(window.onBack&&window.onBack())?1:0", v -> {
            if (!"1".equals(v)) finish();
        });
    }

    @Override
    protected void onStop() { super.onStop(); Reader.stop(this); }

    @Override
    protected void onDestroy() {
        try { if (tts != null) tts.shutdown(); } catch (Exception ignored) {}
        if (web != null) web.destroy();
        super.onDestroy();
    }

    private android.webkit.ValueCallback<android.net.Uri[]> fileCb;

    @Override
    protected void onActivityResult(int req, int res, android.content.Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 77 && fileCb != null) {
            android.net.Uri[] r = null;
            if (res == RESULT_OK && data != null && data.getClipData() != null && data.getClipData().getItemCount() > 0) {
                r = new android.net.Uri[data.getClipData().getItemCount()];
                for (int j = 0; j < r.length; j++) r[j] = data.getClipData().getItemAt(j).getUri();
            } else if (res == RESULT_OK && data != null && data.getData() != null) r = new android.net.Uri[]{data.getData()};
            fileCb.onReceiveValue(r);
            fileCb = null;
        }
    }

    @Override
    protected void onNewIntent(android.content.Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        String view = i.getStringExtra("view");
        if (lockedNow()) view = "chatonly";
        if ("chatonly".equals(view) && web != null) web.evaluateJavascript("try{chatOnly(true)}catch(e){}", null);
        else if (view != null && view.matches("[a-z]+") && web != null)
            web.evaluateJavascript("try{chatOnly(false);introEnd();go('" + view + "')}catch(e){}", null);
    }

    /** אבא שינה הגדרות סולם – אם הסולם פתוח, מחילים מיד */
    static void remoteSet() {
        try {
            SulamMain a = live == null ? null : live.get();
            if (a != null && a.web != null) a.runOnUiThread(() -> a.web.evaluateJavascript("try{applyRemote()}catch(e){}", null));
        } catch (Exception ignored) {}
    }

    /** הנגן נעול (3 קודים שגויים / נעילה מרחוק) – פתוח רק הצ'אט עם אבא */
    static boolean lockedNow(android.content.Context c) {
        try {
            if (Pin.locked(c)) return true;
            org.json.JSONObject lost = Cfg.cfg(c).optJSONObject("lost");
            return lost != null && lost.optBoolean("on", false);
        } catch (Exception e) { return false; }
    }

    private boolean lockedNow() { return lockedNow(this); }

    /** שמירת קובץ שהגיע בצ'אט לתיקיית ההורדות בנגן */
    static long delTree(java.io.File f, boolean self) {
        long n = 0;
        java.io.File[] k = f.listFiles();
        if (k != null) for (java.io.File x : k) n += delTree(x, true);
        if (self && f.isFile()) { n += f.length(); f.delete(); } else if (self) f.delete();
        return n;
    }

    /** 💾 שמירה לאחסון שנבחר (טלפון / כרטיס זיכרון) – שירים ל-Music, סרטונים ל-Movies, תמונות ל-Pictures, השאר ל-Download, בתיקייה "מאבא" */
    static String saveTo(android.content.Context c, String name, String mime, String b64, String vol) {
        if (android.os.Build.VERSION.SDK_INT < 30 || vol == null || vol.isEmpty()) return saveDownload(c, name, mime, b64);
        try {
            byte[] data = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
            String safe = name == null || name.isEmpty() ? "file" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
            String m = mime == null || mime.isEmpty() ? "application/octet-stream" : mime;
            android.net.Uri col; String dir;
            if (m.startsWith("audio/")) { col = android.provider.MediaStore.Audio.Media.getContentUri(vol); dir = android.os.Environment.DIRECTORY_MUSIC; }
            else if (m.startsWith("video/")) { col = android.provider.MediaStore.Video.Media.getContentUri(vol); dir = android.os.Environment.DIRECTORY_MOVIES; }
            else if (m.startsWith("image/")) { col = android.provider.MediaStore.Images.Media.getContentUri(vol); dir = android.os.Environment.DIRECTORY_PICTURES; }
            else { col = android.provider.MediaStore.Downloads.getContentUri(vol); dir = android.os.Environment.DIRECTORY_DOWNLOADS; }
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, safe);
            v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, m);
            v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, dir + "/מאבא");
            android.net.Uri u = c.getContentResolver().insert(col, v);
            if (u == null) return "";
            try (java.io.OutputStream o = c.getContentResolver().openOutputStream(u)) { o.write(data); }
            return dir + "/מאבא/" + safe;
        } catch (Exception e) { return ""; }
    }

    static String saveDownload(android.content.Context c, String name, String mime, String b64) {
        try {
            byte[] data = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
            String safe = name == null || name.isEmpty() ? "file" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues v = new android.content.ContentValues();
                v.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, safe);
                v.put(android.provider.MediaStore.Downloads.MIME_TYPE, mime == null || mime.isEmpty() ? "application/octet-stream" : mime);
                android.net.Uri u = c.getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (u == null) return "";
                try (java.io.OutputStream o = c.getContentResolver().openOutputStream(u)) { o.write(data); }
                return safe;
            } else {
                java.io.File dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);
                dir.mkdirs();
                java.io.File f = new java.io.File(dir, safe);
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(data); }
                return safe;
            }
        } catch (Exception e) { return ""; }
    }

    @Override
    protected void onResume() {
        super.onResume();
        live = new java.lang.ref.WeakReference<>(this);
        kidCheck();
        if (GuardService.instance == null) new Thread(() -> {   // השומר עוד לא פועל (התקנה ראשונה) – מביאים לבד מי הילד
            try {
                String js = Fb.get("d/" + Cfg.deviceId(getApplicationContext()) + "/cfg");
                if (js != null && js.startsWith("{")) { Cfg.saveCfg(getApplicationContext(), js); runOnUiThread(this::kidCheck); }
            } catch (Exception ignored) {}
        }).start();
        if (web != null) { final boolean lk = lockedNow(); web.postDelayed(() -> web.evaluateJavascript("try{chatOnly(" + lk + ");applyRemote()}catch(e){}", null), 300); }
        // חוזרים מברסלב PRO – מבקשים ממנו לשלוח שוב (ואם כבר שלח – הדף יקבל את האחרון)
        String d = Cfg.p(this).getString("bp", "");
        if (!d.isEmpty() && web != null) web.postDelayed(() -> pushBp(d), 400);
    }

    private String kidSig = null;
    /** אבא בחר שם/דמות – טוענים את הסולם מחדש עם הילד הנכון */
    private void kidCheck() {
        if (isFinishing()) return;
        KidIcon.apply(this);
        String s = KidIcon.sig(this);
        if (kidSig != null && !kidSig.equals(s) && web != null) web.reload();
        kidSig = s;
    }

    class Bridge {
        /** 🔗 קישור שאבא שלח בצ'אט – מאושר אוטומטית ונפתח ישר. חנות Play → דף האפליקציה; אתר → הדפדפן הבטוח. */
        @JavascriptInterface
        public void openLink(final String url) {
            if (url == null) return;
            runOnUiThread(() -> {
                try {
                    android.net.Uri u = android.net.Uri.parse(url.trim());
                    String hst = u.getHost() == null ? "" : u.getHost().toLowerCase(java.util.Locale.US);
                    String pkg = "market".equals(u.getScheme()) || hst.endsWith("play.google.com") ? u.getQueryParameter("id") : null;
                    if (pkg != null && !pkg.isEmpty() && !pkg.equals(getPackageName())) {
                        // ✅ אבא שלח – מאשרים את האפליקציה מראש ופותחים את הדף שלה בחנות
                        java.util.Set<String> s2 = new java.util.HashSet<>(Cfg.p(SulamMain.this).getStringSet("dadPkgs", new java.util.HashSet<>()));
                        s2.add(pkg);
                        Cfg.p(SulamMain.this).edit().putStringSet("dadPkgs", s2).apply();
                        final String id = Cfg.deviceId(SulamMain.this), fp = pkg;
                        new Thread(() -> { try { Fb.patch("d/" + id + "/cfg/rules", new JSONObject().put(Cfg.key(fp), "allow").toString()); } catch (Exception ignored) {} }).start();
                        GuardService.dadPlayUntil = System.currentTimeMillis() + 15 * 60000L;
                        Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        i.setPackage("com.android.vending");
                        try { startActivity(i); } catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                        return;
                    }
                    if (hst.isEmpty()) return;
                    // 🌐 אתר – נכנס לרשימת האתרים שאבא שלח, ונפתח בדפדפן הבטוח
                    java.util.Set<String> ds = new java.util.HashSet<>(Cfg.p(SulamMain.this).getStringSet("dadSites", new java.util.HashSet<>()));
                    ds.add(hst.replaceFirst("^www\\.", ""));
                    Cfg.p(SulamMain.this).edit().putStringSet("dadSites", ds).apply();
                    // 📲 קישור הורדה ישיר לאפליקציה → מוריד ומתקין; אתר רגיל → הדפדפן הבטוח
                    android.widget.Toast.makeText(SulamMain.this, "🔗 פותח את הקישור מאבא…", android.widget.Toast.LENGTH_SHORT).show();
                    DadApk.runUrl(SulamMain.this, url.trim(),
                            m -> { if (web != null) web.evaluateJavascript("toast(" + JSONObject.quote(m) + ")", null); },
                            () -> { if (!isFinishing()) startActivity(new Intent(SulamMain.this, WebActivity.class).putExtra("open", url.trim()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); });
                } catch (Exception ignored) {}
            });
        }

        /** 🔄 עדכון האפליקציה (גרסה רשמית מגיטהאב). ההודעות חוזרות לדף. */
        @JavascriptInterface
        public void installApk(final String k) {
            if (k == null || !k.matches("[A-Za-z0-9_-]+")) return;
            DadApk.run(SulamMain.this, k, msg -> {
                try { web.evaluateJavascript("window.onApk&&onApk(" + JSONObject.quote(k) + "," + JSONObject.quote(String.valueOf(msg)) + ")", null); } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void update() {
            Updater.run(SulamMain.this, msg -> runOnUiThread(() -> {
                try { web.evaluateJavascript("window.onUpd&&onUpd(" + JSONObject.quote(String.valueOf(msg)) + ")", null); } catch (Exception ignored) {}
            }));
        }

        @JavascriptInterface
        public String saveFile(String name, String mime, String b64) { return saveDownload(SulamMain.this, name, mime, b64); }

        /** 🧹 ניקוי קבצים שתופסים מקום בנגן: קבצי התקנה שהורדו, עדכונים ישנים, מטמון. מחזיר כמה MB התפנו. */
        @JavascriptInterface
        public String cleanFiles() {
            long freed = 0;
            java.io.File[] roots = {getExternalCacheDir(), getCacheDir()};
            for (java.io.File r : roots) if (r != null) freed += delTree(r, false);
            runOnUiThread(() -> { try { web.clearCache(true); } catch (Exception ignored) {} });
            return String.valueOf(Math.round(freed / 1048576.0 * 10) / 10.0);
        }

        /** 💾 איפה אפשר לשמור: זיכרון הטלפון / כרטיס זיכרון. JSON: [{v:"external_primary", n:"זיכרון הטלפון", sd:false}, …] */
        @JavascriptInterface
        public String storages() {
            org.json.JSONArray out = new org.json.JSONArray();
            try {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    android.os.storage.StorageManager sm = (android.os.storage.StorageManager) getSystemService(STORAGE_SERVICE);
                    for (android.os.storage.StorageVolume v : sm.getStorageVolumes()) {
                        if (!android.os.Environment.MEDIA_MOUNTED.equals(v.getState())) continue;
                        String vol = v.getMediaStoreVolumeName(); if (vol == null) continue;
                        out.put(new JSONObject().put("v", vol).put("sd", v.isRemovable())
                                .put("n", v.isPrimary() ? "זיכרון הטלפון" : v.isRemovable() ? "כרטיס זיכרון" : String.valueOf(v.getDescription(SulamMain.this))));
                    }
                }
            } catch (Exception ignored) {}
            return out.toString();
        }

        @JavascriptInterface
        public String saveFileTo(String name, String mime, String b64, String vol) { return saveTo(SulamMain.this, name, mime, b64, vol); }

        @JavascriptInterface
        public String ver() { return BuildConfig.VERSION_NAME; }

        /** האם הנגן כבר יודע שיש גרסה חדשה בגיטהאב */
        @JavascriptInterface
        public boolean updAvail() { return Cfg.p(SulamMain.this).getInt("updAvail", 0) > BuildConfig.VERSION_CODE; }

        /** אייקון "הסולם שלי" במסך הבית של הנגן (הנגן מציג חלון אישור) */
        @JavascriptInterface
        public boolean pinIcon() {
            try {
                android.content.Context c = SulamMain.this;
                if (!androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(c)) return false;
                android.content.Intent i = new android.content.Intent(c, SulamMain.class).setAction(android.content.Intent.ACTION_MAIN);
                androidx.core.content.pm.ShortcutInfoCompat sc = new androidx.core.content.pm.ShortcutInfoCompat.Builder(c, "sulam")
                        .setShortLabel("הסולם שלי")
                        .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(c, KidIcon.res(c)))
                        .setIntent(i).build();
                return androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(c, sc, null);
            } catch (Exception e) { return false; }
        }

        @JavascriptInterface
        public String bpData() { return Cfg.p(SulamMain.this).getString("bp", ""); }

        @JavascriptInterface
        public String bpApp() { return bpPkg(); }

        /** פתיחת ברסלב PRO במקום מסוים: g:<יעד> / ng:<יעד חדש> / goals */
        @JavascriptInterface
        public boolean openBp(String act) {
            String pkg = bpPkg();
            if (pkg.isEmpty() || act == null || !act.matches("[a-z:0-9]+")) return false;
            try {
                android.content.Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                if (i == null) return false;
                i.putExtra("wact", act);
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return true;
            } catch (Exception e) { return false; }
        }

        /** תזכורות ליעדים: [{id, at, t, x, act}] */
        @JavascriptInterface
        public void setGoalRems(String json) {
            if (json == null || json.length() > 20000) return;
            Cfg.p(SulamMain.this).edit().putString("sulGoalRem", json).apply();
        }

        /** תזכורת יומית (HH:MM, ריק = בלי) */
        @JavascriptInterface
        public void setRem(String hhmm) {
            Cfg.p(SulamMain.this).edit().putString("sulRem", hhmm == null ? "" : hhmm).apply();
        }

        @JavascriptInterface
        public String getRem() { return Cfg.p(SulamMain.this).getString("sulRem", ""); }

        /** 🎯 לוח ההתראות של אתגרי הבונוס לשבוע הקרוב */
        @JavascriptInterface
        public void setNotes(String json) {
            if (json != null && json.length() < 20000) Cfg.p(SulamMain.this).edit().putString("sulNotes", json).apply();
        }

        /** היום כבר סימנו משהו – לא צריך תזכורת */
        @JavascriptInterface
        public void markDay(String dk) { Cfg.p(SulamMain.this).edit().putString("sulDay", dk).apply(); }

        @JavascriptInterface
        public String id() { return Cfg.deviceId(SulamMain.this); }

        @JavascriptInterface
        public String kidName() { return Cfg.cfg(SulamMain.this).optString("name", ""); }

        @JavascriptInterface
        public boolean pinOk(String p) {
            boolean ok = Pin.check(SulamMain.this, p);
            if (!ok && Pin.locked(SulamMain.this)) Pin.show(SulamMain.this);
            return ok;
        }

        /** 📣 הודעות ומשימות מתוזמנות שאבא קבע */
        @JavascriptInterface
        public String dch() {
            JSONObject o = Cfg.cfg(SulamMain.this).optJSONObject("dch");
            return o == null ? "{}" : o.toString();
        }

        /** 👁️ צפייה אחת – חוסם צילום מסך בזמן הצפייה */
        @JavascriptInterface
        public void secure(final boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
                else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
            });
        }

        /** 🛡️ חוסם פרסומות: מצב + מתי אבא ביקש להדליק */
        @JavascriptInterface
        public String dnsInfo() {
            try {
                JSONObject o = Dns.state(SulamMain.this);
                o.put("ask", Cfg.cfg(SulamMain.this).optLong("dnsAsk", 0));
                o.put("want", Dns.host(SulamMain.this));
                return o.toString();
            } catch (Exception e) { return "{}"; }
        }

        /** אבא הקיש קוד → מדליק לבד (אם אפשר) או פותח את ההגדרה ל-10 דקות. "" = קוד שגוי */
        @JavascriptInterface
        public String dnsOpen(String pin) {
            if (!Pin.check(SulamMain.this, pin)) { if (Pin.locked(SulamMain.this)) Pin.show(SulamMain.this); return ""; }
            if (Dns.autoSet(SulamMain.this)) return "auto";
            Cfg.setLocalSettingsUntil(SulamMain.this, System.currentTimeMillis() + 10 * 60000L);
            runOnUiThread(() -> Dns.openSettings(SulamMain.this));
            return "open";
        }

        /** 🎛️ הגדרות שאבא קבע מרחוק (קול, צלילים, פתיחה) */
        @JavascriptInterface
        public String sulRemote() { return Cfg.p(SulamMain.this).getString("sulRemote", ""); }

        /** הסולם מדווח לאבא מה מוגדר אצלו */
        @JavascriptInterface
        public void sulState(String json) { Cfg.p(SulamMain.this).edit().putString("sulState", json == null ? "" : json).apply(); }

        /** granted / ask / blocked */
        @JavascriptInterface
        public String permState(String name) { return Perm.state(SulamMain.this, name); }

        /** 📻 מכשיר קשר – ההשמעה החיה נעשית מקומית */
        @JavascriptInterface
        public boolean hasPtt() { return true; }

        @JavascriptInterface
        public void pttStop() { Ptt.stopNow(); }

        @JavascriptInterface
        public boolean pttPlaying() { return Ptt.isPlaying(); }

        /** 🛡️ דלת סודית: פתיחת חסימה חכמה (גם כשהאייקון מוסתר) – שם עדיין צריך קוד הורה */
        @JavascriptInterface
        public void openSongs() { openSongsQ(""); }

        /** 🎵 פתיחת השירים – ואם נאמר שם של שיר, מנגנים אותו */
        @JavascriptInterface
        public void openSongsQ(final String q) {
            runOnUiThread(() -> {
                try { startActivity(new android.content.Intent(SulamMain.this, SongsActivity.class).putExtra("q", q == null ? "" : q)); } catch (Exception ignored) {}
            });
        }

        /** 👦 שם הילד ודמות (מהגדרות אבא) */
        @JavascriptInterface
        public String kid() {
            org.json.JSONObject c = Cfg.cfg(SulamMain.this);
            try { return new org.json.JSONObject().put("name", c.optString("name", "")).put("av", c.optString("kidAv", "")).put("prof", c.optString("prof", "")).toString(); } catch (Exception e) { return "{}"; }
        }



        @JavascriptInterface
        public void openGuard() {
            runOnUiThread(() -> {
                try { startActivity(new android.content.Intent(SulamMain.this, MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
            });
        }

        /** 📚 הספרייה: הקשבה לקריאה בקול */
        @JavascriptInterface
        public boolean srOk() { return Reader.available(SulamMain.this); }

        @JavascriptInterface
        public void srStart(String lang) {
            runOnUiThread(() -> {
                if (web == null || isFinishing()) return;
                String st = Perm.state(SulamMain.this, "mic");
                if ("granted".equals(st)) Reader.start(SulamMain.this, web);
                else if ("ask".equals(st)) Perm.ask(SulamMain.this, "mic", 56);
                else web.evaluateJavascript("window.onSR&&onSR({err:9})", null);   // חסום – אבא מאשר ממסך ההורה
            });
        }

        @JavascriptInterface
        public void srStop() { Reader.stop(SulamMain.this); }

        @JavascriptInterface
        public boolean hasVoice() { return ttsOk; }

        @JavascriptInterface
        public void say(String txt) {
            if (!ttsOk || txt == null) return;
            tts.speak(txt, TextToSpeech.QUEUE_FLUSH, null, "s" + System.currentTimeMillis());
        }

        @JavascriptInterface
        public void vibrate(int ms) {
            try {
                Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v == null) return;
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(Math.min(ms, 1000), VibrationEffect.DEFAULT_AMPLITUDE));
                else v.vibrate(Math.min(ms, 1000));
            } catch (Exception ignored) {}
        }

        /** הודעה לאבא בצ'אט הקיים (אבא מקבל התראה). */
        @JavascriptInterface
        public void chat(String txt) {
            if (txt == null || txt.trim().isEmpty()) return;
            new Thread(() -> ChatActivity.sendMsg(getApplicationContext(), txt)).start();
        }

        /** 👨‍👦‍👦 הקבוצה שאבא פתח: l = החברים, w = האם הילדים כותבים בה */
        @JavascriptInterface
        public String grp() {
            JSONObject c = Cfg.cfg(getApplicationContext()), o = new JSONObject();
            try { o.put("l", c.optJSONArray("grp")); o.put("w", c.optBoolean("grpW", true)); } catch (Exception ignored) {}
            return o.toString();
        }

        /** כתיבה לאח שבקבוצה: רק הוספת הודעה / קובץ / לב – בלי לקרוא ובלי למחוק כלום אצלו */
        private boolean grpPath(String method, String q) {
            JSONObject c = Cfg.cfg(getApplicationContext());
            org.json.JSONArray l = c.optJSONArray("grp");
            if (l == null || q.contains("..") || !c.optBoolean("grpW", true)) return false;
            for (int i = 0; i < l.length(); i++) {
                String s = l.optJSONObject(i) == null ? "" : l.optJSONObject(i).optString("id");
                if (s.isEmpty() || !q.startsWith("d/" + s + "/")) continue;
                String r = q.substring(s.length() + 3);
                if (r.matches("chat/[^/]+/r/s[^/]+")) return "PUT".equals(method) || "DELETE".equals(method);
                return "PUT".equals(method) && (r.matches("chat/[^/]+") || r.matches("files/[^/]+") || r.matches("fc/[^/]+/\\d+"));
            }
            return false;
        }

        /** בקשה לשרת. מותר רק בתוך d/<הנגן הזה>/s/ . התשובה חוזרת ל-window.__scb */
        @JavascriptInterface
        public void http(final String cbId, final String method, final String path, final String body) {
            new Thread(() -> {
                int ok = 1; String res;
                try {
                    String me = "d/" + Cfg.deviceId(getApplicationContext()) + "/";
                    String q = path == null ? "" : path.split("\\?")[0];
                    boolean okPath = path != null && !path.contains("..") && (path.startsWith(me + "s/") || path.startsWith(me + "chat")
                            || path.startsWith(me + "files") || path.startsWith(me + "fc/") || path.startsWith(me + "fcfg")
                            // 📻 מכשיר קשר: שידורים, "שידור אחרון", בקשת שחרור, וקריאה בלבד של מצב ההשתקה
                            || q.equals(me + "ptt") || q.startsWith(me + "ptt/") || q.equals(me + "pttLast") || q.equals(me + "pttReq")
                            || q.equals(me + "st/alert")
                            || (q.equals(me + "cfg/pttMute") && "GET".equals(method))
                            // 📅 הסכם שעות: קריאת ההסכם, ושליחת ההצעה של נחמן
                            || (q.equals(me + "cfg/deal") && "GET".equals(method)) || q.equals(me + "deal/prop"));
                    okPath = okPath || grpPath(method, q);
                    if (!okPath) throw new Exception("נתיב לא מורשה");
                    res = Fb.raw(method, path, body == null || body.isEmpty() ? null : body);
                    if ("POST".equals(method) && q.equals(me + "chat") && body != null) {   // 🔔 התראה לאמא
                        final android.content.Context a = getApplicationContext();
                        new Thread(() -> MomPush.onChat(a, body)).start();
                    }
                } catch (Exception e) { ok = 0; res = String.valueOf(e.getMessage()); }
                final String js = "window.__scb&&__scb(" + JSONObject.quote(cbId) + "," + ok + "," + JSONObject.quote(res == null ? "" : res) + ")";
                runOnUiThread(() -> { try { web.evaluateJavascript(js, null); } catch (Exception ignored) {} });
            }).start();
        }
    }

    /** 🎤 הקלטה קולית בצ'אט – ממתין לאישור מיקרופון */
    private android.webkit.PermissionRequest pendingMic;

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == 56 && web != null) {
            if (res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) Reader.start(this, web);
            else web.evaluateJavascript("window.onSR&&onSR({err:9})", null);
            return;
        }
        if (req == 55 && pendingMic != null) {
            if (res.length > 0 && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
                pendingMic.grant(new String[]{android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            else pendingMic.deny();
            pendingMic = null;
        }
    }
}
