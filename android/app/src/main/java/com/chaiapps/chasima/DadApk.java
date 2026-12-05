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
                // ✅ מאשרים מראש את האפליקציה – אבא כבר סינן
                String pkg = "";
                try {
                    PackageInfo pi = c.getPackageManager().getPackageArchiveInfo(out.getAbsolutePath(), 0);
                    if (pi != null) pkg = pi.packageName;
                } catch (Exception ignored) {}
                if (!pkg.isEmpty() && !pkg.equals(c.getPackageName())) {
                    Set<String> s2 = new HashSet<>(Cfg.p(c).getStringSet("dadPkgs", new HashSet<>()));
                    s2.add(pkg);
                    Cfg.p(c).edit().putStringSet("dadPkgs", s2).apply();
                    try { Fb.patch("d/" + id + "/cfg/rules", new JSONObject().put(Cfg.key(pkg), "allow").toString()); } catch (Exception ignored) {}
                }
                passUntil = System.currentTimeMillis() + 15 * 60000L;
                final File f = out;
                main.post(() -> open(c, f, say));
            } catch (Exception e) {
                say.say("❌ ההורדה נכשלה – בדוק אינטרנט ונסה שוב");
            }
        }).start();
    }

    private static void open(Context c, File apk, Say say) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !c.getPackageManager().canRequestPackageInstalls()) {
                say.say("🔑 פעם אחת: להדליק \"התר ממקור זה\" – ולחזור וללחוץ שוב 📲 התקן");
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
