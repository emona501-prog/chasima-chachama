package com.chaiapps.chasima;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** 😱 מתיחה מאבא: "הנגן וכל מערכת האנדרואיד יימחקו" – ספירה לאחור של 10 שניות. לא מוחק כלום! */
public class PrankActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private int left = 10;
    private boolean done = false;
    private TextView num, status;
    private ProgressBar bar;
    private static final String[] STEPS = {"מוחק אפליקציות…", "מוחק תמונות וסרטונים…", "מוחק את הסולם והנקודות…", "מוחק משחקים…",
            "מוחק אנשי קשר…", "מוחק הגדרות מערכת…", "מוחק את אנדרואיד…", "מאפס זיכרון…", "מוחק קבצי מערכת…", "כמעט סיימתי…"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout l = Ui.screen(this);
        try { ((View) l.getParent()).setBackgroundColor(Color.BLACK); } catch (Exception ignored) {}
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.text(this, l, "⚠️", 80, Color.WHITE, false).setPadding(0, Ui.dp(this, 30), 0, 0);
        Ui.text(this, l, "אזהרת מערכת!", 34, 0xFFEF4444, true);
        Ui.text(this, l, "הנגן וכל מערכת האנדרואיד\nיימחקו לחלוטין בעוד", 24, Color.WHITE, true);
        num = Ui.text(this, l, "10", 110, 0xFFEF4444, true);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(10); bar.setProgress(0);
        l.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 18)));
        status = Ui.text(this, l, "מתחיל מחיקה…", 18, 0xFFFCA5A5, false);
        Ui.text(this, l, "אין אפשרות לבטל ❌", 16, 0x99FFFFFF, false).setPadding(0, Ui.dp(this, 20), 0, 0);
        h.postDelayed(tick, 1000);
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            left--;
            try {
                android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (v != null) v.vibrate(left > 0 ? 120 : 600);
            } catch (Throwable ignored) {}
            if (left > 0) {
                num.setText(String.valueOf(left));
                bar.setProgress(10 - left);
                status.setText(STEPS[Math.min(STEPS.length - 1, 10 - left)]);
                h.postDelayed(this, 1000);
            } else finish2();
        }
    };

    private void finish2() {
        done = true;
        LinearLayout l = Ui.screen(this);
        try { ((View) l.getParent()).setBackgroundColor(0xFF7F1D1D); } catch (Exception ignored) {}
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.text(this, l, "🏃‍♂️💨", 90, Color.WHITE, false).setPadding(0, Ui.dp(this, 60), 0, 0);
        Ui.text(this, l, "רוץ מהר לבקש סליחה מאבא!!", 34, 0xFFFDE68A, true);
        Ui.button(this, l, "בסדר… 😅", Ui.GREEN, v -> finish());
    }

    @Override
    public void onBackPressed() { if (done) super.onBackPressed(); }

    @Override
    protected void onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy(); }
}
