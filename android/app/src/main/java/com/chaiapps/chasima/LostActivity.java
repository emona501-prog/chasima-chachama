package com.chaiapps.chasima;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.widget.LinearLayout;

import org.json.JSONObject;

/** מסך "אבוד/נעול" מלא – מופיע כשההורה נועל את הנגן מרחוק. */
public class LostActivity extends Activity {

    private final Handler h = new Handler(Looper.getMainLooper());

    private final Runnable watch = new Runnable() {
        @Override
        public void run() {
            JSONObject lost = Cfg.cfg(LostActivity.this).optJSONObject("lost");
            if (lost == null || !lost.optBoolean("on", false)) {
                if (GuardService.punished(LostActivity.this)) { renderPunish(); h.postDelayed(this, 1000); return; }
                finish();
                return;
            }
            render(lost.optString("msg", ""));
            h.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        JSONObject l0 = Cfg.cfg(this).optJSONObject("lost");
        if ((l0 == null || !l0.optBoolean("on", false)) && GuardService.punished(this)) renderPunish();
        else render(l0 != null ? l0.optString("msg", "") : "");
    }

    /** 😤 עונש על ניסיון למחוק את חסימה חכמה */
    private android.widget.TextView punLeft = null;

    private void renderPunish() {
        long left = Cfg.p(this).getLong("punishUntil", 0) - System.currentTimeMillis();
        String mm = String.format(java.util.Locale.US, "%d:%02d", Math.max(0, left) / 60000, (Math.max(0, left) / 1000) % 60);
        if ("pun".equals(shown) && punLeft != null) { punLeft.setText("⏳ נשאר עוד " + mm); return; }
        shown = "pun";
        LinearLayout l = Ui.screen(this);
        try { ((android.view.View) l.getParent()).setBackgroundColor(0xFF7F1D1D); } catch (Exception ignored) {}
        Ui.text(this, l, "😡", 96, Color.WHITE, false).setPadding(0, Ui.dp(this, 50), 0, 0);
        Ui.text(this, l, "שובב!!", 40, Color.WHITE, true);
        Ui.text(this, l, "מה אתה מנסה לעשות?!", 28, 0xFFFDE68A, true);
        LinearLayout c = Ui.card(this, l);
        Ui.text(this, c, "🔒 הנגן נחסם לשעה הקרובה.\nאולי ככה תלמד 😤", 22, Color.WHITE, true);
        punLeft = Ui.text(this, l, "⏳ נשאר עוד " + mm, 24, 0xFFFDE68A, true);
        Ui.button(this, l, "💬 לכתוב לאבא", Ui.GREEN, v -> {
            toChat = true;
            try { startActivity(new android.content.Intent(this, SulamActivity.class).putExtra("view", "chatonly")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
        });
        Ui.text(this, l, "חסימה חכמה", 14, 0x99FFFFFF, false).setPadding(0, Ui.dp(this, 30), 0, 0);
    }

    private String shown = null;
    private boolean toChat = false;

    private void render(String msg) {
        if (msg.equals(shown)) return;
        shown = msg;
        LinearLayout l = Ui.screen(this);
        Ui.text(this, l, "🔒", 80, Color.WHITE, false).setPadding(0, Ui.dp(this, 60), 0, 0);
        Ui.text(this, l, "הנגן נעול", 30, Color.WHITE, true);
        if (!msg.isEmpty()) {
            LinearLayout c = Ui.card(this, l);
            Ui.text(this, c, msg, 20, 0xFFFDE68A, true);
        }
        Ui.button(this, l, "📖 ברסלב PRO", 0xFF2563EB, v -> {
            try {
                android.content.pm.PackageManager pm = getPackageManager();
                for (android.content.pm.ApplicationInfo ai : pm.getInstalledApplications(0))
                    if (ai.packageName.startsWith(GuardService.BP_PREFIX)) {
                        Intent li = pm.getLaunchIntentForPackage(ai.packageName);
                        if (li != null) { toChat = true; startActivity(li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
                    }
            } catch (Exception ignored) {}
        });
        Ui.button(this, l, "🪜 הסולם שלי", 0xFF7C3AED, v -> {
            toChat = true;
            try { startActivity(new Intent(this, SulamActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
        });
        Ui.button(this, l, "💬 לכתוב לאבא", Ui.GREEN, v -> {
            toChat = true;
            try { startActivity(new android.content.Intent(this, SulamActivity.class).putExtra("view", "chatonly")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
        });
        Ui.text(this, l, "חסימה חכמה", 14, 0x99FFFFFF, false).setPadding(0, Ui.dp(this, 30), 0, 0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        h.post(watch);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(watch);
        // אם עדיין נעול – חוזרים למסך הנעילה
        JSONObject lost = Cfg.cfg(this).optJSONObject("lost");
        if (toChat) { toChat = false; return; }
        // בעונש לא חוזרים לבד – השומר מחזיר את המסך רק כשנפתחת אפליקציה אסורה (ברסלב PRO והסולם פתוחים)
        if (lost != null && lost.optBoolean("on", false)) {
            startActivity(new Intent(this, LostActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // אין יציאה
    }
}
