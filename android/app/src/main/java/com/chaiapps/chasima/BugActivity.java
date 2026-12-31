package com.chaiapps.chasima;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;

import java.util.ArrayList;

/** 🌀 שלב ב של מתיחת הבאג: מחכה למשפט "אני תלמיד של רבי נחמן מברסלב" – בדיבור או בכתיבה. */
public class BugActivity extends Activity {
    static volatile BugActivity inst;
    private static long t0 = 0;                 // נשמר גם אם יצא וחזר
    private final Handler h = new Handler(Looper.getMainLooper());
    private WebView w;
    private SpeechRecognizer rec;
    private boolean done = false, muted = false, listen = true;
    private int netErr = 0, back = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        inst = this;
        t0 = System.currentTimeMillis();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        w = new WebView(this);
        w.setBackgroundColor(0xFF05060F);
        w.getSettings().setJavaScriptEnabled(true);
        w.getSettings().setMediaPlaybackRequiresUserGesture(false);
        w.addJavascriptInterface(new B(), "BugB");
        setContentView(w);
        w.loadUrl("file:///android_asset/bug.html");
        // 📸 התגובה שלו – לאבא
        for (long t : new long[]{3000, 14000, 35000}) h.postDelayed(this::shoot, t);
        h.postDelayed(() -> { if (!done) quit(); }, 200000);    // ביטחון: לעולם לא נתקע
        h.post(call);
    }

    private void full() {
        w.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) full(); }

    private final Runnable call = new Runnable() {
        @Override public void run() {
            if (done || isFinishing()) return;
            if (Bug.inCall(BugActivity.this) && !micOpen) { Bug.stop(BugActivity.this, "📞 נעצרה – שיחה בנגן"); return; }
            h.postDelayed(this, 1500);
        }
    };
    private boolean micOpen = false;

    private void js(String c) { try { w.evaluateJavascript(c, null); } catch (Exception ignored) {} }
    private void shoot() { if (!isFinishing()) try { StealthCam.capture(this, "prank", null, "front"); } catch (Throwable ignored) {} }

    private final class B {
        @JavascriptInterface public void ready() {
            runOnUiThread(() -> {
                boolean mic = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        && Voice.available(BugActivity.this);
                js("BUG.start({mode:'talk',daniel:" + Bug.daniel(BugActivity.this) + ",hint:" + Cfg.cfg(BugActivity.this).optBoolean("bugHint", true) + ",mic:" + mic + "})");
                if (!Bug.lastImg.isEmpty()) js("BUG.img('" + Bug.lastImg + "')");
                if (mic) h.postDelayed(() -> { mute(true); start(); }, 3600);   // אחרי הזמזומים
            });
        }
        @JavascriptInterface public void typing() { runOnUiThread(() -> { listen = false; stopRec(); }); }
        @JavascriptInterface public void won(boolean late) {
            runOnUiThread(() -> {
                done = true; listen = false; stopRec();
                long s = (System.currentTimeMillis() - t0) / 1000;
                Bug.report(BugActivity.this, late ? "🏃 נגמרה לבד – הוא לא אמר את המשפט" : "🔥 אמר את המשפט אחרי " + s + " שניות!");
                h.postDelayed(BugActivity.this::shoot, 900);
                h.postDelayed(BugActivity.this::quit, 60000);
            });
        }
        @JavascriptInterface public void close() { runOnUiThread(BugActivity.this::quit); }
    }

    private void start() {
        if (done || !listen || isFinishing()) return;
        try {
            if (rec == null) {
                rec = SpeechRecognizer.createSpeechRecognizer(this);
                rec.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle b) { micOpen = true; }
                    @Override public void onBeginningOfSpeech() {}
                    @Override public void onRmsChanged(float v) {}
                    @Override public void onBufferReceived(byte[] b) {}
                    @Override public void onEndOfSpeech() {}
                    @Override public void onEvent(int t, Bundle b) {}
                    @Override public void onPartialResults(Bundle b) {}
                    @Override public void onError(int e) {
                        micOpen = false;
                        if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { listen = false; js("BUG.noMic()"); return; }
                        if (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || e == SpeechRecognizer.ERROR_SERVER) {
                            if (++netErr >= 3) { listen = false; js("BUG.noMic()"); return; }      // אין אינטרנט – כותבים
                        }
                        if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e == SpeechRecognizer.ERROR_CLIENT) stopRec();
                        h.postDelayed(BugActivity.this::start, e == 6 || e == 7 ? 150 : 700);
                    }
                    @Override public void onResults(Bundle b) {
                        micOpen = false; netErr = 0;
                        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (r != null && !r.isEmpty()) js("BUG.heard(" + new JSONArray(r) + ")");
                        h.postDelayed(BugActivity.this::start, 150);
                    }
                });
            }
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "he-IL");
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            rec.startListening(i);
        } catch (Exception e) { h.postDelayed(this::start, 1500); }
    }

    private void stopRec() {
        micOpen = false;
        try { if (rec != null) { rec.cancel(); rec.destroy(); } } catch (Exception ignored) {}
        rec = null;
    }

    /** רק הצפצוף של תחילת ההאזנה – כמו בפקודות הקוליות */
    private void mute(boolean on) {
        if (muted == on) return;
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            int d = on ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE;
            am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, d, 0);
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, d, 0);
            muted = on;
        } catch (Exception ignored) {}
    }

    void quit() { done = true; listen = false; stopRec(); mute(false); if (inst == this) inst = null; finish(); }

    @Override public void onBackPressed() { if (done) quit(); }

    @Override
    protected void onStop() {
        super.onStop();
        // יצא באמצע (בית / אפליקציה אחרת) – הבאג "רודף" אחריו. כיבה מסך → פשוט יחכה כאן
        if (!done && !isFinishing() && back < 12) h.postDelayed(() -> {
            if (done || isFinishing() || !Bug.awake(this) || Bug.inCall(this)) return;
            back++;
            GuardService g = GuardService.instance;
            try { (g != null ? g : this).startActivity(new Intent(this, BugActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION)); } catch (Exception ignored) {}
        }, 600);
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null); stopRec(); mute(false);
        if (inst == this) inst = null;
        try { w.destroy(); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
