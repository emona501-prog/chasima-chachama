package com.chaiapps.chasima;

import android.app.Activity;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/** ⏰ מסך השעון המעורר: ההקלטה של אבא / צלצול, נודניק, "קמתי!" – ואבא מקבל הודעה. */
public class WakeActivity extends Activity {
    private MediaPlayer mp;
    private Vibrator vb;
    private final Handler h = new Handler(Looper.getMainLooper());
    private String id = "", lbl = "";
    private int snz = 0;
    private boolean done = false;
    private float vol = 0.25f;
    private final Runnable louder = new Runnable() {
        @Override public void run() {
            if (mp == null) return;
            vol = Math.min(1f, vol + 0.08f);
            try { mp.setVolume(vol, vol); } catch (Exception ignored) {}
            if (vol < 1f) h.postDelayed(this, 3000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        id = getIntent().getStringExtra("id"); if (id == null) id = "";
        lbl = getIntent().getStringExtra("lbl"); if (lbl == null) lbl = "";
        snz = getIntent().getIntExtra("snz", 0);
        String snd = getIntent().getStringExtra("snd");
        build();
        play(snd == null ? "ring" : snd);
        h.postDelayed(() -> { if (!done) finishWake("missed"); }, 10 * 60000L);   // 10 דקות בלי תגובה
    }

    private void build() {
        String name = Cfg.cfg(this).optString("name", "");
        if (name.isEmpty()) name = "נחמן";
        LinearLayout l = Ui.screen(this);
        TextView clock = Ui.text(this, l, new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date()), 72, Color.WHITE, true);
        clock.setPadding(0, Ui.dp(this, 40), 0, 0);
        try {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(android.graphics.BitmapFactory.decodeStream(getAssets().open(KidIcon.daniel(this) ? "sulam/img/modehD.jpg" : "sulam/img/modeh.jpg")));   // ☀️ נחמן אומר מודה אני
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setClipToOutline(true);
            android.graphics.drawable.GradientDrawable rg = new android.graphics.drawable.GradientDrawable();
            rg.setCornerRadius(Ui.dp(this, 22)); iv.setBackground(rg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 200), Ui.dp(this, 200));
            lp.gravity = android.view.Gravity.CENTER_HORIZONTAL; lp.topMargin = Ui.dp(this, 16);
            l.addView(iv, lp);
        } catch (Exception ignored) {}
        Ui.text(this, l, "☀️ בוקר טוב " + name + "!", 28, 0xFFFDE68A, true);
        LinearLayout c = Ui.card(this, l);
        Ui.text(this, c, lbl.isEmpty() ? "מודה אני לפניך… הגיע הזמן לקום 💪" : lbl, 20, Color.WHITE, false);
        Ui.button(this, l, "✅ קמתי!", Ui.GREEN, v -> finishWake("up"));
        if (snz < 3) Ui.button(this, l, "😴 עוד 5 דקות (" + (3 - snz) + " נשארו)", 0x55FFFFFF, v -> {
            Wake.snooze(this, id, snz + 1);
            report("snooze", snz + 1);
            stopAll(); done = true; finish();
        });
    }

    private void play(String snd) {
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0);
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            java.io.File rec = new java.io.File(getFilesDir(), "wake_custom");
            if ("rec".equals(snd) && rec.exists() && rec.length() > 0) mp.setDataSource(rec.getAbsolutePath());
            else if ("siren".equals(snd)) {
                android.content.res.AssetFileDescriptor fd = getResources().openRawResourceFd(R.raw.siren);
                mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength()); fd.close();
            } else {
                Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                mp.setDataSource(this, u);
            }
            mp.setLooping(true);
            mp.setVolume(vol, vol);
            mp.prepare();
            mp.start();
            h.postDelayed(louder, 3000);
        } catch (Exception e) {
            try {
                android.content.res.AssetFileDescriptor fd = getResources().openRawResourceFd(R.raw.siren);
                mp = new MediaPlayer(); mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength()); fd.close();
                mp.setLooping(true); mp.prepare(); mp.start();
            } catch (Exception ignored) {}
        }
        try { vb = (Vibrator) getSystemService(VIBRATOR_SERVICE); if (vb != null) vb.vibrate(new long[]{0, 700, 700}, 0); } catch (Exception ignored) {}
    }

    private void stopAll() {
        h.removeCallbacksAndMessages(null);
        try { if (mp != null) { mp.stop(); mp.release(); } } catch (Exception ignored) {}
        mp = null;
        try { if (vb != null) vb.cancel(); } catch (Exception ignored) {}
        Wake.cancelNote(this);
    }

    private void finishWake(String how) {
        if (done) return;
        done = true;
        report(how, snz);
        stopAll();
        finish();
    }

    private void report(String how, int s) {
        final android.content.Context a = getApplicationContext();
        final long t = System.currentTimeMillis();
        final String hm = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date(t));
        final String msg = "up".equals(how) ? "⏰ " + Cfg.kid(this) + " קם! כיבה את השעון ב-" + hm + (s > 0 ? " (אחרי " + s + " נודניקים)" : "")
                : "snooze".equals(how) ? "😴 " + Cfg.kid(this) + " לחץ נודניק (" + s + ") ב-" + hm
                : "⚠️ השעון המעורר צלצל 10 דקות ו" + Cfg.kid(this) + " לא כיבה (" + hm + ")";
        new Thread(() -> {
            try {
                JSONObject st = new JSONObject().put("wake", new JSONObject().put("t", t).put("how", how).put("snz", s).put("id", id))
                        .put("alert", msg);
                Fb.patch("d/" + Cfg.deviceId(a) + "/st", st.toString());
            } catch (Exception ignored) {}
        }).start();
    }

    @Override public void onBackPressed() { }
    @Override protected void onDestroy() { if (!done) stopAll(); super.onDestroy(); }
}
