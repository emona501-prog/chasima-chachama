package com.chaiapps.chasima;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * 🌀 "באג השתלט על הנגן" – מתיחה שאבא מפעיל בלחיצה.
 * שלב א: שכבה מעל המסך עם צילום מסך מעוות, ומתחתיה משחקים נפתחים ונסגרים.
 * שלב ב: BugActivity – מחכה למשפט. לא מוחק ולא משנה כלום; נגמר לבד אחרי 3 דקות.
 */
final class Bug {
    private Bug() {}
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static WebView web;
    private static boolean on = false;
    private static long end = 0;
    private static int step = 0;
    static volatile String lastImg = "";

    static boolean running() { return on || BugActivity.inst != null; }
    static boolean daniel(Context c) { return KidIcon.daniel(c); }

    static boolean inCall(Context c) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            return am != null && am.getMode() != AudioManager.MODE_NORMAL;
        } catch (Exception e) { return false; }
    }

    static boolean awake(Context c) {
        android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
        android.app.KeyguardManager km = (android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        return pm != null && pm.isInteractive() && (km == null || !km.isKeyguardLocked());
    }

    static void report(Context c, String m) {
        final String id = Cfg.deviceId(c);
        new Thread(() -> { try { Fb.patch("d/" + id + "/st", new JSONObject().put("bugMsg", m).put("bugT", System.currentTimeMillis()).toString()); } catch (Exception ignored) {} }).start();
    }

    /** מתחילים (על ה-main thread) */
    static void go(final GuardService s, final List<String> apps) {
        if (running()) return;
        on = true; step = 0; lastImg = "";
        final boolean d = daniel(s);
        end = System.currentTimeMillis() + (d ? 14000 : 26000);
        report(s, "🌀 המתיחה התחילה");
        try {
            web = new WebView(s);
            web.setBackgroundColor(0);
            web.getSettings().setJavaScriptEnabled(true);
            web.getSettings().setMediaPlaybackRequiresUserGesture(false);
            web.addJavascriptInterface(new Object() {
                @JavascriptInterface public void ready() { H.post(() -> js("BUG.start({mode:'over',daniel:" + d + "})")); }
            }, "BugB");
            web.loadUrl("file:///android_asset/bug.html");
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                    PixelFormat.TRANSLUCENT);
            ((WindowManager) s.getSystemService(Context.WINDOW_SERVICE)).addView(web, lp);
        } catch (Exception e) { clear(s); talk(s); return; }
        H.postDelayed(() -> shotLoop(s), 350);
        H.postDelayed(() -> actLoop(s, apps, d), 2600);
        H.postDelayed(() -> watch(s), 500);
    }

    private static void js(String code) { try { if (web != null) web.evaluateJavascript(code, null); } catch (Exception ignored) {} }

    /** שומר: מסך כבוי / שיחה / סוף הזמן */
    private static void watch(final GuardService s) {
        if (!on) return;
        if (inCall(s)) { stop(s, "📞 נעצרה – שיחה בנגן"); return; }
        if (!awake(s)) {                       // כיבה את המסך – השלב השני יחכה לו כשידליק
            clear(s);
            Cfg.p(s).edit().putLong("bugTalk", System.currentTimeMillis()).apply();
            return;
        }
        if (System.currentTimeMillis() >= end) { talk(s); H.postDelayed(() -> clear(s), 900); return; }
        H.postDelayed(() -> watch(s), 400);
    }

    static void talk(Context c) {
        Cfg.p(c).edit().putLong("bugTalk", 0).apply();
        try { c.startActivity(new Intent(c, BugActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); } catch (Exception ignored) {}
    }

    /** הנגן "משתגע": משחק ← בית ← הסולם ← משחק… */
    private static void actLoop(final GuardService s, final List<String> apps, final boolean d) {
        if (!on || System.currentTimeMillis() > end - 1500) return;
        try {
            int k = step++;
            if (k % 2 == 1) s.performGlobalAction(GuardService.GLOBAL_ACTION_HOME);
            else if (apps.isEmpty() || k % 6 == 4)
                s.startActivity(new Intent(s, SulamMain.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            else {
                Intent i = s.getPackageManager().getLaunchIntentForPackage(apps.get((k / 2) % apps.size()));
                if (i != null) s.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        } catch (Exception ignored) {}
        H.postDelayed(() -> actLoop(s, apps, d), d ? 3600 : 3000);
    }

    private static void shotLoop(final GuardService s) {
        if (!on || Build.VERSION.SDK_INT < 30) return;      // באנדרואיד ישן – פסים ודמויות מעל המסך
        final WebView w = web;
        if (w != null) w.setVisibility(View.INVISIBLE);     // לא לצלם את השכבה של עצמנו
        H.postDelayed(() -> {
            try { Shot.take(s, url -> H.post(() -> {
                if (w != null) w.setVisibility(View.VISIBLE);
                if (url != null && on) { lastImg = url; js("BUG.img('" + url + "')"); }
            })); } catch (Throwable t) { if (w != null) w.setVisibility(View.VISIBLE); }
        }, 90);
        H.postDelayed(() -> { if (w != null) w.setVisibility(View.VISIBLE); }, 700);   // ביטחון
        H.postDelayed(() -> shotLoop(s), 1700);
    }

    private static void clear(Context c) {
        on = false;
        final WebView w = web; web = null;
        if (w == null) return;
        try { ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).removeViewImmediate(w); } catch (Exception ignored) {}
        try { w.destroy(); } catch (Exception ignored) {}
    }

    /** ⏹ אבא עצר / שיחה נכנסת */
    static void stop(final Context c, final String why) {
        H.post(() -> {
            boolean was = running();
            Cfg.p(c).edit().putLong("bugPend", 0).putLong("bugTalk", 0).apply();
            clear(c);
            BugActivity a = BugActivity.inst;
            if (a != null) a.quit();
            if (was || why.startsWith("⏹")) report(c, why);
        });
    }

    interface Got { void url(String u); }

    /** צילום המסך (אנדרואיד 11+) */
    @TargetApi(30)
    private static final class Shot {
        static void take(GuardService s, final Got g) {
            s.takeScreenshot(android.view.Display.DEFAULT_DISPLAY, java.util.concurrent.Executors.newSingleThreadExecutor(),
                    new android.accessibilityservice.AccessibilityService.TakeScreenshotCallback() {
                        @Override public void onSuccess(android.accessibilityservice.AccessibilityService.ScreenshotResult r) {
                            String u = null;
                            try {
                                Bitmap hw = Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace());
                                if (hw != null) {
                                    Bitmap b = hw.copy(Bitmap.Config.ARGB_8888, false);
                                    int w = 420, h = Math.max(1, b.getHeight() * w / b.getWidth());
                                    ByteArrayOutputStream o = new ByteArrayOutputStream();
                                    Bitmap.createScaledBitmap(b, w, h, true).compress(Bitmap.CompressFormat.JPEG, 70, o);
                                    u = "data:image/jpeg;base64," + android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP);
                                }
                                r.getHardwareBuffer().close();
                            } catch (Throwable ignored) {}
                            g.url(u);
                        }
                        @Override public void onFailure(int code) { g.url(null); }
                    });
        }
    }
}
