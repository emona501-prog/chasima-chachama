package com.chaiapps.chasima;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * 📲 קובץ התקנה (APK) שאבא שלח בצ'אט: מוריד, מאשר מראש את האפליקציה (allow), ופותח את ההתקנה.
 * בזמן הזה (15 דק') השומר נותן לחלון ההתקנה ולאישור "ממקור זה" של חסימה חכמה לעבור – ורק להם.
 */
final class DadApk {
    private DadApk() {}
    static volatile long passUntil = 0;

    interface Say { void say(String msg); }

    static void run(final Context c0, final String k, final Say s) {
        final Context c = c0.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        final Say say = m -> main.post(() -> { try { s.say(m); } catch (Exception ignored) {} });
        new Thread(() -> {
            try {
                String id = Cfg.deviceId(c);
                String js = Fb.get("d/" + id + "/files/" + k);
                if (js == null || js.equals("null")) { say.say("❌ הקובץ כבר לא קיים"); return; }
                JSONObject meta = new JSONObject(js);
                if (!"p".equals(meta.optString("from", "p"))) { say.say("❌ רק קבצים מאבא"); return; }
                String name = meta.optString("n", "app.apk");
                if (!name.toLowerCase(java.util.Locale.US).endsWith(".apk") && !meta.optString("m").contains("android.package-archive")) {
                    say.say("❌ זה לא קובץ התקנה"); return;
                }
                int n = meta.optInt("c", 0);
                File dir = new File(c.getExternalCacheDir() != null ? c.getExternalCacheDir() : c.getCacheDir(), "dadapk");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File out = new File(dir, k + ".apk");
                if (!out.exists() || out.length() != meta.optLong("z", -1)) {
                    try (FileOutputStream fo = new FileOutputStream(out)) {
                        for (int i = 0; i < n; i++) {
                            String part = null;
                            for (int t = 0; t < 3 && part == null; t++) {
                                try { part = Fb.get("d/" + id + "/fc/" + k + "/" + i); } catch (Exception e) { Thread.sleep(1500); }
                            }
                            if (part == null || part.equals("null")) throw new Exception("חלק חסר");
                            part = new org.json.JSONTokener(part).nextValue().toString();   // מחרוזת JSON → טקסט
                            fo.write(android.util.Base64.decode(part, android.util.Base64.DEFAULT));
                            say.say("📥 מוריד… " + Math.round((i + 1) * 100f / n) + "%");
                        }
                    }
                }
                approve(c, pkgOf(c, out));   // ✅ מאשרים מראש את האפליקציה – אבא כבר סינן
                passUntil = System.currentTimeMillis() + 15 * 60000L;
                final File f = out;
                main.post(() -> open(c, f, say));
            } catch (Exception e) {
                say.say("❌ ההורדה נכשלה – בדוק אינטרנט ונסה שוב");
            }
        }).start();
    }

    private static String pkgOf(Context c, File apk) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
            return pi == null ? "" : pi.packageName;
        } catch (Exception e) { return ""; }
    }

    private static void approve(Context c, String pkg) {
        if (pkg.isEmpty() || pkg.equals(c.getPackageName())) return;
        Set<String> s2 = new HashSet<>(Cfg.p(c).getStringSet("dadPkgs", new HashSet<>()));
        s2.add(pkg);
        Cfg.p(c).edit().putStringSet("dadPkgs", s2).apply();
        try { Fb.patch("d/" + Cfg.deviceId(c) + "/cfg/rules", new JSONObject().put(Cfg.key(pkg), "allow").toString()); } catch (Exception ignored) {}
    }

    private static volatile boolean busy = false;

    /**
     * 🔗 קישור הורדה ישיר (APK) שאבא שלח בצ'אט: מוריד, מאשר ופותח התקנה.
     * notApk רץ אם הקישור הוא סתם אתר (נפתח בדפדפן הבטוח).
     */
    static void runUrl(final Context c0, final String url, final Say s, final Runnable notApk) {
        final Context c = c0.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        final Say say = m -> main.post(() -> { try { s.say(m); } catch (Exception ignored) {} });
        if (busy) { say.say("⏳ כבר מוריד… עוד רגע"); return; }
        busy = true;
        new Thread(() -> {
            java.net.HttpURLConnection h = null;
            File part = null;
            boolean isApk = url.toLowerCase(java.util.Locale.US).split("[?#]")[0].endsWith(".apk");
            try {
                File dir = new File(c.getExternalCacheDir() != null ? c.getExternalCacheDir() : c.getCacheDir(), "dadapk");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                final File out = new File(dir, "u" + Integer.toHexString(url.hashCode()) + ".apk");
                if (!(out.exists() && System.currentTimeMillis() - out.lastModified() < 3600000L)) {   // הורד בשעה האחרונה (למשל חזר מ"התר ממקור זה")
                    String u = url;
                    for (int hop = 0; ; hop++) {
                        h = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                        h.setConnectTimeout(12000); h.setReadTimeout(30000); h.setInstanceFollowRedirects(false);
                        h.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36");
                        int code = h.getResponseCode();
                        String loc = h.getHeaderField("Location");
                        if (code >= 300 && code < 400 && loc != null && hop < 8) { u = new java.net.URL(new java.net.URL(u), loc).toString(); h.disconnect(); continue; }
                        if (code >= 400) throw new Exception("קוד " + code);
                        break;
                    }
                    String ct = String.valueOf(h.getContentType()).toLowerCase(java.util.Locale.US);
                    String cd = String.valueOf(h.getHeaderField("Content-Disposition")).toLowerCase(java.util.Locale.US);
                    boolean html = ct.contains("text/html");
                    if (html || !(isApk || ct.contains("android.package-archive") || cd.contains(".apk") || u.toLowerCase(java.util.Locale.US).split("[?#]")[0].endsWith(".apk"))) {
                        main.post(notApk);
                        return;
                    }
                    isApk = true;
                    long len = Build.VERSION.SDK_INT >= 24 ? h.getContentLengthLong() : h.getContentLength();
                    if (len > 0 && dir.getUsableSpace() < len * 2 + 50L * 1024 * 1024) { say.say("❌ אין מספיק מקום פנוי בנגן"); return; }
                    File[] olds = dir.listFiles();
                    if (olds != null) for (File f : olds) if (f.getName().startsWith("u")) //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    part = new File(dir, out.getName() + ".part");
                    long got = 0, lastSay = 0;
                    try (java.io.InputStream in = h.getInputStream(); FileOutputStream fo = new FileOutputStream(part)) {
                        byte[] b = new byte[65536];
                        int r;
                        while ((r = in.read(b)) > 0) {
                            fo.write(b, 0, r); got += r;
                            long now = System.currentTimeMillis();
                            if (now - lastSay > 2500) { lastSay = now; say.say("📥 מוריד… " + (len > 0 ? got * 100 / len + "%" : got / 1048576 + "MB")); }
                        }
                    }
                    if (len > 0 && got != len) throw new Exception("ההורדה נקטעה");
                    if (!part.renameTo(out)) throw new Exception("שמירה");
                }
                String pkg = pkgOf(c, out);
                if (pkg.isEmpty() || pkg.equals(c.getPackageName())) {
                    //noinspection ResultOfMethodCallIgnored
                    out.delete();
                    say.say("❌ הקובץ הזה לא מתאים להתקנה בנגן");
                    return;
                }
                approve(c, pkg);
                passUntil = System.currentTimeMillis() + 15 * 60000L;
                main.post(() -> open(c, out, say));
            } catch (Exception e) {
                if (part != null) //noinspection ResultOfMethodCallIgnored
                    part.delete();
                if (isApk) say.say("❌ ההורדה נכשלה – בדוק אינטרנט ולחץ שוב על הקישור");
                else main.post(notApk);
            } finally {
                busy = false;
                if (h != null) h.disconnect();
            }
        }).start();
    }

    private static void open(Context c, File apk, Say say) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !c.getPackageManager().canRequestPackageInstalls()) {
                say.say("🔑 פעם אחת: להדליק \"התר ממקור זה\" – ולחזור וללחוץ שוב");
                c.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
            Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".fp", apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            say.say("📲 פותח התקנה…");
        } catch (Exception e) {
            say.say("❌ לא הצלחתי לפתוח את ההתקנה");
        }
    }
}
