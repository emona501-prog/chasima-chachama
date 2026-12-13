package com.chaiapps.chasima;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** 😱 מתיחה מאבא: 60 שניות של "מחיקת הנגן" – יומן מחיקה רץ, שלבים, אחוזים. לא מוחק כלום! */
public class PrankActivity extends Activity {
    static final int TOTAL = 60;                    // שניות
    static volatile boolean running = false;       // המתיחה על המסך עכשיו
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private long start;
    private boolean done = false;
    private View root;
    private TextView stageTv, pctTv, logTv, warnTv;
    private ScrollView logSv;
    private ProgressBar bar;
    private final StringBuilder log = new StringBuilder();
    private int lines = 0;
    private final List<String> apps = new ArrayList<>();

    private static final String[][] STAGES = {
            {"🎮 מוחק את כל המשחקים", "game"},
            {"🖼️ מוחק את כל התמונות", "img"},
            {"🎬 מוחק את כל הסרטונים", "vid"},
            {"🎤 מוחק את כל ההקלטות", "rec"},
            {"🪜 מוחק את הסולם, הנקודות והקופה", "sul"},
            {"💬 מוחק את כל ההודעות והצ'אט", "chat"},
            {"📱 מוחק את כל האפליקציות", "app"},
            {"☠️ מוחק את מערכת האנדרואיד", "sys"},
            {"💀 מפרמט את הזיכרון", "fmt"},
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        running = true;
        // 🔁 עד שהמתיחה לא נגמרה – היא תחזור (גם אם כיבה את הנגן באמצע)
        android.content.SharedPreferences sp0 = Cfg.p(this);
        if (!sp0.getBoolean("prankActive", false)) sp0.edit().putLong("prankStart", System.currentTimeMillis()).putInt("prankRuns", 0).apply();
        sp0.edit().putBoolean("prankActive", true).putInt("prankRuns", sp0.getInt("prankRuns", 0) + 1).apply();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        try {
            PackageManager pm = getPackageManager();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
                String n = String.valueOf(r.loadLabel(pm));
                if (!n.isEmpty() && !apps.contains(n) && !r.activityInfo.packageName.equals(getPackageName())) apps.add(n);
            }
        } catch (Exception ignored) {}
        if (apps.isEmpty()) { apps.add("משחקים"); apps.add("ברסלב PRO"); apps.add("מוזיקה"); }
        intro();
        h.postDelayed(snap, 2500);   // 📸 רצף תמונות של הפרצוף שלו – לאבא (כבר מהסירנה)
    }

    /** 🚨 פתיחה: מסך מהבהב + סירנה – "סכנה! וירוס!" – 8 שניות, ואז המחיקה */
    private boolean introFlash = false, inIntro = true;
    private void intro() {
        LinearLayout l = Ui.screen(this);
        root = (View) l.getParent();
        root.setBackgroundColor(0xFFDC2626);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.text(this, l, "🚨🚨🚨", 70, Color.WHITE, false).setPadding(0, Ui.dp(this, 50), 0, 0);
        Ui.text(this, l, "סכנה!!!", 54, Color.WHITE, true);
        Ui.text(this, l, "זוהה וירוס הרסני במערכת", 26, Color.WHITE, true);
        Ui.text(this, l, "⚠️ מתחילה מחיקה מלאה של הנגן ⚠️", 22, 0xFFFDE68A, true);
        Siren.start(this);
        final Runnable fl = new Runnable() {
            @Override public void run() {
                if (!inIntro) return;
                introFlash = !introFlash;
                root.setBackgroundColor(introFlash ? 0xFF000000 : 0xFFDC2626);
                vib(200);
                h.postDelayed(this, 400);
            }
        };
        h.post(fl);
        h.postDelayed(() -> { inIntro = false; Siren.volume(0.55f); wipe(); }, 8000);
    }

    private void wipe() {
        LinearLayout l = Ui.screen(this);
        root = (View) l.getParent();
        root.setBackgroundColor(Color.BLACK);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        warnTv = Ui.text(this, l, "⚠️ אזהרת מערכת – מחיקה מלאה של הנגן", 22, 0xFFEF4444, true);
        stageTv = Ui.text(this, l, "מתחיל מחיקה…", 20, Color.WHITE, true);
        pctTv = Ui.text(this, l, "0%", 64, 0xFFEF4444, true);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        l.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 16)));
        logSv = new ScrollView(this);
        logTv = new TextView(this);
        logTv.setTypeface(Typeface.MONOSPACE);
        logTv.setTextSize(11);
        logTv.setTextColor(0xFF22C55E);
        logTv.setTextDirection(View.TEXT_DIRECTION_LTR);
        logTv.setGravity(Gravity.LEFT);
        logSv.addView(logTv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 330));
        lp.topMargin = Ui.dp(this, 10);
        l.addView(logSv, lp);
        Ui.text(this, l, "❌ אין אפשרות לבטל · אל תכבה את המכשיר", 14, 0x99FFFFFF, false);
        start = System.currentTimeMillis();
        h.post(step);
    }

    /** 📸 תמונה מהמצלמה הקדמית כל 6 שניות (9 תמונות) + אחת בסוף */
    private int shots = 0;
    private boolean camBusy = false;
    private final Runnable snap = new Runnable() {
        @Override
        public void run() {
            if (done || shots >= 10) return;
            shoot();
            h.postDelayed(this, 6500);
        }
    };

    private void shoot() {
        if (camBusy) return;
        camBusy = true; shots++;
        try { StealthCam.capture(this, "prank", () -> camBusy = false, "front"); } catch (Throwable t) { camBusy = false; }
        h.postDelayed(() -> camBusy = false, 5000);
    }

    private String rndName(String kind) {
        int n = 1000 + rnd.nextInt(8999);
        switch (kind) {
            case "game": return "/data/app/" + apps.get(rnd.nextInt(apps.size())) + "/save_" + rnd.nextInt(40) + ".dat";
            case "img": return "/DCIM/Camera/IMG_2026" + (1000 + rnd.nextInt(8999)) + "_" + n + ".jpg";
            case "vid": return "/DCIM/Camera/VID_2026" + (1000 + rnd.nextInt(8999)) + "_" + n + ".mp4";
            case "rec": return "/Recordings/הקלטה_" + n + ".m4a";
            case "sul": return "/sulam/" + (rnd.nextBoolean() ? "points" : "kupa") + "/day_" + (1 + rnd.nextInt(30)) + ".json";
            case "chat": return "/chat/msg_" + Long.toHexString(rnd.nextLong()).substring(0, 8) + ".dat";
            case "app": return "/data/app/" + apps.get(rnd.nextInt(apps.size())) + "/base.apk";
            case "sys": return "/system/" + new String[]{"framework", "lib64", "bin", "priv-app", "etc"}[rnd.nextInt(5)] + "/" + Long.toHexString(rnd.nextLong()).substring(0, 6) + ".so";
            default: return "SECTOR 0x" + Integer.toHexString(rnd.nextInt()).toUpperCase(Locale.US) + " ……… WIPED";
        }
    }

    private void add(String s) {
        log.append(s).append('\n');
        if (++lines > 60) { int i = log.indexOf("\n"); if (i >= 0) log.delete(0, i + 1); }
        logTv.setText(log);
        logSv.post(() -> logSv.fullScroll(View.FOCUS_DOWN));
    }

    private int lastStage = -1;
    private final Runnable step = new Runnable() {
        @Override
        public void run() {
            if (done || inIntro) return;
            double el = (System.currentTimeMillis() - start) / 1000.0;
            if (el >= TOTAL) { finish2(); return; }
            double f = el / TOTAL;
            int st = Math.min(STAGES.length - 1, (int) (f * STAGES.length));
            if (st != lastStage) {
                lastStage = st;
                stageTv.setText(STAGES[st][0] + "…");
                add("");
                add(">>> " + STAGES[st][0] + " <<<");
                vib(250);
                root.setBackgroundColor(0xFF7F1D1D);
                h.postDelayed(() -> { if (!done) root.setBackgroundColor(Color.BLACK); }, 150);
            }
            int pct = (int) Math.min(99, f * 100);
            pctTv.setText(pct + "%");
            bar.setProgress((int) (f * 1000));
            String kind = STAGES[st][1];
            for (int k = 0; k < 1 + rnd.nextInt(3); k++) add("DEL " + rndName(kind) + "  …  OK");
            if (rnd.nextInt(25) == 0) add("!! ERROR 0x" + Integer.toHexString(rnd.nextInt(65535)).toUpperCase(Locale.US) + " – FORCING DELETE");
            if (rnd.nextInt(14) == 0) {    // 💥 הבהוב
                warnTv.setTextColor(rnd.nextBoolean() ? Color.WHITE : 0xFFEF4444);
                pctTv.setTranslationX(rnd.nextInt(21) - 10);
            } else pctTv.setTranslationX(0);
            h.postDelayed(this, 90 + rnd.nextInt(90));
        }
    };

    private void vib(long ms) {
        try { android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE); if (v != null) v.vibrate(ms); } catch (Throwable ignored) {}
    }

    private void finish2() {
        done = true;
        running = false;
        Cfg.p(this).edit().putBoolean("prankActive", false).apply();
        Siren.stop();
        vib(800);
        LinearLayout l = Ui.screen(this);
        try { ((View) l.getParent()).setBackgroundColor(0xFF7F1D1D); } catch (Exception ignored) {}
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.text(this, l, "100%", 40, Color.WHITE, true).setPadding(0, Ui.dp(this, 40), 0, 0);
        Ui.text(this, l, "🏃‍♂️💨", 90, Color.WHITE, false);
        Ui.text(this, l, "רוץ מהר לבקש סליחה מאבא!!", 34, 0xFFFDE68A, true);
        Ui.button(this, l, "בסדר… 😅", Ui.GREEN, v -> finish());
        if (GuardService.punished(this)) Ui.text(this, l, "🔒 והנגן נחסם לשעה – על ניסיון למחוק את חסימה חכמה 😤", 18, Color.WHITE, true);
        h.postDelayed(() -> { camBusy = false; shoot(); }, 1500);   // 📸 התגובה ל"רוץ לבקש סליחה"
    }

    @Override
    public void onBackPressed() { if (done) super.onBackPressed(); }

    @Override
    protected void onPause() {
        super.onPause();
        // אי אפשר לברוח באמצע – חוזרים למסך המחיקה
        if (!done && !isFinishing()) h.postDelayed(() -> {
            try { startActivity(new Intent(this, PrankActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); } catch (Exception ignored) {}
        }, 250);
    }

    @Override
    protected void onDestroy() { if (done) Siren.stop(); else { running = false; Siren.stop(); } super.onDestroy(); }
}
