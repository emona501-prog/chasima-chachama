package com.chaiapps.chasima;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 😱 שלב א' של המתיחה: "עדכן את הנגן מהר לפני שיימחק!" – 30 שניות, סירנה, מסך מהבהב, וכפתור עדכון ענק. */
public class ScareUpdActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private int left = 30;
    private boolean flash = false, gone = false, updating = false;
    private View root;
    private TextView num, st;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        LinearLayout l = Ui.screen(this);
        root = (View) l.getParent();
        root.setBackgroundColor(0xFF7F1D1D);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.text(this, l, "🚨", 80, Color.WHITE, false).setPadding(0, Ui.dp(this, 20), 0, 0);
        Ui.text(this, l, "התראת אבטחה קריטית!", 30, Color.WHITE, true);
        Ui.text(this, l, "זוהתה תקלה חמורה במערכת.\nהנגן וכל התוכן שלו יימחקו לחלוטין!", 20, 0xFFFDE68A, true);
        Ui.text(this, l, "עדכן את הנגן מהר לפני שיימחק!", 24, Color.WHITE, true);
        num = Ui.text(this, l, "30", 96, Color.WHITE, true);
        Button go = Ui.button(this, l, "⬇️ עדכן עכשיו", Ui.GREEN, v -> update());
        go.setTextSize(28);
        st = Ui.text(this, l, "", 18, Color.WHITE, true);
        Siren.start(this);
        h.postDelayed(tick, 1000);
        h.post(blink);
    }

    private final Runnable blink = new Runnable() {
        @Override public void run() {
            if (gone) return;
            flash = !flash;
            root.setBackgroundColor(flash ? 0xFFDC2626 : 0xFF1F0000);
            h.postDelayed(this, 450);
        }
    };

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (gone) return;
            left--;
            num.setText(String.valueOf(Math.max(0, left)));
            try { android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE); if (v != null) v.vibrate(150); } catch (Throwable ignored) {}
            if (left <= 0) { st.setText("⛔ מאוחר מדי… המחיקה מתחילה"); h.postDelayed(() -> startPrank(), 1500); return; }
            h.postDelayed(this, 1000);
        }
    };

    private void update() {
        if (gone || updating) return;
        updating = true;
        h.removeCallbacks(tick);
        st.setText("⏳ מעדכן… אל תכבה את הנגן!");
        // יש גרסה חדשה אמיתית? מתקינים אותה (המתיחה תמשיך מיד אחרי ההתקנה). אחרת – "עדכון" מזויף שנכשל 😈
        Updater.checkAndUpdate(this, msg -> runOnUiThread(() -> {
            if (gone) return;
            if (msg.contains("האחרונה") || msg.startsWith("❌")) fake(0);
            else st.setText("⏳ " + msg);
        }), false);
        h.postDelayed(() -> { if (!gone && String.valueOf(st.getText()).startsWith("⏳ מעדכן")) fake(0); }, 15000);
    }

    private boolean faking = false;
    private void fake(int p) {
        if (gone) return;
        if (p == 0) { if (faking) return; faking = true; }
        if (p <= 87) { st.setText("⏳ מעדכן… " + p + "%"); h.postDelayed(() -> fake(p + 3 + (int) (Math.random() * 6)), 220); return; }
        st.setText("❌ העדכון נכשל!! המחיקה מתחילה…");
        h.postDelayed(this::startPrank, 1800);
    }

    private void startPrank() {
        if (gone) return;
        gone = true;
        Cfg.p(this).edit().putBoolean("prankPend", false).putBoolean("prankAfterUpd", false).apply();
        startActivity(new Intent(this, PrankActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        finish();
    }

    @Override public void onBackPressed() {}

    @Override
    protected void onPause() {
        super.onPause();
        if (!gone && !updating && !isFinishing())
            h.postDelayed(() -> { try { startActivity(new Intent(this, ScareUpdActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); } catch (Exception ignored) {} }, 300);
    }

    @Override protected void onDestroy() { if (gone) h.removeCallbacksAndMessages(null); super.onDestroy(); }
}
