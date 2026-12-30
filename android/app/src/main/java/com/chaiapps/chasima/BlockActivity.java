package com.chaiapps.chasima;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/** המסך שהילד רואה כשאפליקציה חסומה. */
public class BlockActivity extends Activity {

    private String pkg = "", name = "", why = "", scr = "";
    private int tapCount = 0;
    private long lastTap = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build(getIntent());
    }

    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable recheck = new Runnable() {
        @Override
        public void run() {
            // אם אבא אישר בינתיים – סוגרים את מסך החסימה ופותחים את האפליקציה
            new Thread(() -> {
                try {
                    Cfg.saveCfg(BlockActivity.this, Fb.get("d/" + Cfg.deviceId(BlockActivity.this) + "/cfg"));
                } catch (Exception ignored) {}
                runOnUiThread(() -> {
                    if (pkg.isEmpty() || isFinishing()) return;
                    if (!scr.isEmpty()) {
                        // ⚙️ בקשה למסך מסוים – נפתח רק כשאבא אישר בדיוק אותו
                        JSONObject sp = Cfg.cfg(BlockActivity.this).optJSONObject("scrPass");
                        if (sp != null && sp.optLong(GuardService.scrKey(scr), 0) > System.currentTimeMillis()) {
                            finish();
                            try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
                            android.widget.Toast.makeText(BlockActivity.this, "✅ אבא פתח את: " + scr, android.widget.Toast.LENGTH_LONG).show();
                        } else h.postDelayed(recheck, 4000);
                        return;
                    }
                    String r = Rules.check(BlockActivity.this, pkg, "", Apps.launchable(BlockActivity.this), Apps.exempt(BlockActivity.this));
                    if (r == null) {
                        Intent li = getPackageManager().getLaunchIntentForPackage(pkg);
                        finish();
                        if (li != null) startActivity(li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } else {
                        h.postDelayed(recheck, 4000);
                    }
                });
            }).start();
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        h.postDelayed(recheck, 1500);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(recheck);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        build(intent);
    }

    private void build(Intent in) {
        pkg = in.getStringExtra("pkg");
        name = in.getStringExtra("name");
        String reason = in.getStringExtra("reason");
        why = reason == null ? "" : reason;
        scr = in.getStringExtra("scr");
        if (scr == null) scr = "";
        if (pkg == null) pkg = "";
        if (name == null) name = pkg;

        LinearLayout l = Ui.screen(this);
        // 🙂 נחמן מחכה רגוע עם ספר (במקום מנעול) – אותו כפתור סודי של 10 לחיצות
        android.view.View lock;
        try {
            android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setImageBitmap(android.graphics.BitmapFactory.decodeStream(getAssets().open(KidIcon.daniel(this) ? "sulam/img/waitD.jpg" : "sulam/img/wait.jpg")));
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            GradientDrawable rg = new GradientDrawable(); rg.setCornerRadius(Ui.dp(this, 24)); iv.setBackground(rg);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 170), Ui.dp(this, 220));
            ilp.gravity = android.view.Gravity.CENTER_HORIZONTAL; ilp.topMargin = Ui.dp(this, 24);
            l.addView(iv, ilp);
            lock = iv;
        } catch (Exception e) {
            android.widget.TextView t = Ui.text(this, l, "🔒", 72, Color.WHITE, false);
            t.setPadding(0, Ui.dp(this, 30), 0, 0);
            lock = t;
        }
        final android.view.View lockV = lock;
        lockV.setOnClickListener(v -> {
            long now = System.currentTimeMillis();
            if (now - lastTap > 3000) tapCount = 0;
            lastTap = now;
            if (++tapCount >= 10) {
                tapCount = 0;
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
            }
        });
        Ui.text(this, l, name, 26, Color.WHITE, true);
        Ui.text(this, l, reason == null ? "האפליקציה חסומה" : reason, 19, 0xFFFDE68A, true);
        if (!scr.isEmpty()) Ui.text(this, l, "⚙️ המסך: " + scr, 17, 0xFFFFFFFF, true);
        final TextView timerTv = Ui.text(this, l, "", 18, 0xFFFFFFFF, true);
        final android.os.Handler th = new android.os.Handler(android.os.Looper.getMainLooper());
        th.post(new Runnable() {
            @Override public void run() {
                if (isFinishing()) return;
                Timer.State st = Timer.get(BlockActivity.this, true);
                timerTv.setText(st == null ? "" : Timer.line(st));
                th.postDelayed(this, 1000);
            }
        });

        String msg = Cfg.cfg(this).optString("msg", "");
        if (!msg.isEmpty()) {
            LinearLayout c = Ui.card(this, l);
            Ui.text(this, c, "💬 " + msg, 17, Color.WHITE, false);
        }

        final boolean sys = Rules.SETTINGS.equals(pkg) || Rules.isInstaller(pkg);
        {
            final EditText note = new EditText(this);
            note.setHint("✍️ הודעה לאבא (לא חובה) – למה אתה צריך?");
            note.setTextColor(Color.WHITE);
            note.setHintTextColor(0x99FFFFFF);
            GradientDrawable ng = new GradientDrawable();
            ng.setColor(0x33FFFFFF);
            ng.setCornerRadius(Ui.dp(this, 14));
            note.setBackground(ng);
            note.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            nlp.bottomMargin = Ui.dp(this, 10);
            l.addView(note, nlp);
            final TextView status = Ui.text(this, l, "", 16, 0xFFBBF7D0, true);
            final Button[] ask = new Button[1];
            ask[0] = Ui.button(this, l, scr.isEmpty() ? "📩 בקשת אישור מאבא" : "📩 בקש מאבא לפתוח רק את המסך הזה", Ui.GREEN, v -> {
                ask[0].setEnabled(false);
                status.setText("שולח...");
                new Thread(() -> {
                    boolean ok = send(note.getText().toString().trim());
                    runOnUiThread(() -> {
                        status.setText(ok ? "✅ הבקשה נשלחה! מחכים לתשובה" : "❌ אין אינטרנט, נסה שוב");
                        ask[0].setEnabled(!ok);
                    });
                }).start();
            });
        }
        if (Rules.isBrowser(this, pkg)) {
            Ui.button(this, l, "🌐 דפדפן בטוח / בקשת אתר", Ui.GREEN, v -> {
                startActivity(new Intent(this, WebActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
            });
        }
        Ui.button(this, l, "💬 הודעות עם אבא", 0x55FFFFFF,
                v -> startActivity(new Intent(this, ChatActivity.class)));
        Ui.button(this, l, "🏠 חזרה למסך הבית", Ui.BLUE, v -> goHome());

        // פתיחה במקום עם קוד הורה (עובד גם בלי אינטרנט)
        final LinearLayout pc = new LinearLayout(this);
        pc.setOrientation(LinearLayout.VERTICAL);
        pc.setVisibility(android.view.View.GONE);
        Ui.button(this, l, "🔑 אבא כאן – פתיחה עם קוד הורה", 0x33FFFFFF, v ->
                pc.setVisibility(pc.getVisibility() == android.view.View.GONE ? android.view.View.VISIBLE : android.view.View.GONE));
        l.addView(pc);
        final EditText pin = new EditText(this);
        pin.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        Pin.noAutofill(pin);
        pin.setHint("קוד הורה");
        pin.setGravity(android.view.Gravity.CENTER);
        pin.setTextColor(Color.WHITE);
        pin.setHintTextColor(0x88FFFFFF);
        pc.addView(pin);
        final TextView pmsg = Ui.text(this, pc, "", 15, 0xFFFDE68A, true);
        int[][] opts = sys ? new int[][]{{10}, {30}} : new int[][]{{30}, {60}, {180}};
        for (int[] o : opts) {
            final int min = o[0];
            String lbl = (sys ? "⚙️ פתח הגדרות/התקנה ל־" : "🔓 פתח את " + name + " ל־") + (min < 60 ? min + " דקות" : (min / 60) + (min == 60 ? " שעה" : " שעות"));
            Ui.button(this, pc, lbl, Ui.GREEN, v -> {
                if (!Pin.check(this, pin.getText().toString())) {
                    pin.setText("");
                    if (Pin.locked(this)) { Pin.show(this); finish(); return; }
                    pmsg.setText("❌ קוד שגוי · נשארו " + Pin.left(this) + " ניסיונות");
                    return;
                }
                long until = System.currentTimeMillis() + min * 60000L;
                if (sys) {
                    Cfg.setLocalSettingsUntil(this, until);
                } else {
                    try { Cfg.localSet(this, "pass", new JSONObject().put(Cfg.key(pkg), until)); } catch (Exception ignored) {}
                    GuardService.localChanged();
                }
                finish();
                Intent li = sys ? null : getPackageManager().getLaunchIntentForPackage(pkg);
                if (li != null) startActivity(li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                else if (sys && Rules.SETTINGS.equals(pkg)) {
                    try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
                }
            });
        }
        Ui.text(this, l, "חסימה חכמה · חי אפליקציות", 13, 0x99FFFFFF, false).setPadding(0, Ui.dp(this, 24), 0, 0);
    }

    private boolean send(String msg) {
        try {
            JSONObject r = new JSONObject();
            r.put("p", pkg);
            r.put("n", name);
            r.put("why", why);
            if (Rules.SETTINGS.equals(pkg) || Rules.isInstaller(pkg)) r.put("sys", true);
            String rk = Cfg.key(pkg);
            if (!scr.isEmpty()) { r.put("scr", scr); r.put("sk", GuardService.scrKey(scr)); rk = "scr_" + GuardService.scrKey(scr); }
            if (!msg.isEmpty()) r.put("msg", msg);
            r.put("t", new JSONObject().put(".sv", "timestamp"));
            Fb.put("d/" + Cfg.deviceId(this) + "/req/" + rk, r.toString());
            if (!msg.isEmpty()) ChatActivity.sendMsg(this, "📩 ביקשתי את " + name + ": " + msg);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void goHome() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        goHome();
    }
}
