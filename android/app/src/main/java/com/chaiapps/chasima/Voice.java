package com.chaiapps.chasima;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * 🎙️ פקודות קוליות במסך השירים – מקשיב כל הזמן (בלי כפתור) כל עוד המסך פתוח.
 * כל משפט שמזוהה נשלח לדף: window.onVoice({ok, texts:[…], err})
 * הצפצוף של אנדרואיד בכל התחלת האזנה מושתק (רק צלילי מערכת/התראה – לא המוזיקה).
 */
final class Voice {
    private static SpeechRecognizer rec;
    private static boolean loop = false;
    private static Activity act;
    private static WebView web;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static boolean muted = false;
    private static int errs = 0;

    static boolean available(Context c) {
        try { return SpeechRecognizer.isRecognitionAvailable(c); } catch (Exception e) { return false; }
    }

    /** התחלת האזנה רציפה */
    static void startLoop(final Activity a, final WebView w) {
        a.runOnUiThread(() -> {
            act = a; web = w;
            if (!available(a)) { send(false, null, "none"); return; }
            if (a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                // לא מקפיצים חלונית במסך השירים (לחיצה על "דחה" חוסמת את המיקרופון גם לצ'אט) – אבא מאשר פעם אחת
                send(false, null, "perm");
                return;
            }
            loop = true; errs = 0;
            mute(true);
            listen();
        });
    }

    /** עצירה (יציאה מהמסך / כיבוי) */
    static void stopLoop() {
        loop = false;
        H.removeCallbacksAndMessages(null);
        H.post(() -> {
            try { if (rec != null) { rec.cancel(); rec.destroy(); } } catch (Exception ignored) {}
            rec = null;
            mute(false);
        });
    }

    static boolean running() { return loop; }

    private static void listen() {
        if (!loop || act == null) return;
        try {
            if (rec == null) {
                rec = SpeechRecognizer.createSpeechRecognizer(act);
                rec.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle b) { js("window.onVoiceState&&onVoiceState('listen')"); }
                    @Override public void onBeginningOfSpeech() { js("window.onVoiceState&&onVoiceState('speech')"); }
                    @Override public void onRmsChanged(float v) {}
                    @Override public void onBufferReceived(byte[] b) {}
                    @Override public void onEndOfSpeech() {}
                    @Override public void onError(int e) {
                        js("window.onVoiceState&&onVoiceState('e" + e + "')");
                        // 7 = לא זוהה, 6 = שקט – רגיל לגמרי בהאזנה רציפה. ממשיכים להקשיב.
                        if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { loop = false; mute(false); send(false, null, "perm"); return; }
                        if (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || e == SpeechRecognizer.ERROR_SERVER) errs++;
                        if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e == SpeechRecognizer.ERROR_CLIENT) {
                            try { rec.destroy(); } catch (Exception ignored) {}
                            rec = null;
                        }
                        if (errs > 6) { js("window.onVoiceState&&onVoiceState('net')"); next(8000); errs = 3; return; }
                        next(e == 7 || e == 6 ? 150 : 700);
                    }
                    @Override public void onResults(Bundle b) {
                        errs = 0;
                        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (r != null && !r.isEmpty()) send(true, r, null);
                        next(150);
                    }
                    @Override public void onPartialResults(Bundle b) {}
                    @Override public void onEvent(int t, Bundle b) {}
                });
            }
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "he-IL");
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4);
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, act.getPackageName());
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L);
            rec.startListening(i);
        } catch (Exception e) { js("window.onVoiceState&&onVoiceState('x')"); next(1500); }
    }

    private static void next(long ms) { if (loop) H.postDelayed(Voice::listen, ms); }

    /** משתיק רק את צפצוף ההתחלה של זיהוי הדיבור (צלילי מערכת והתראות) – המוזיקה ממשיכה */
    private static void mute(boolean on) {
        if (act == null || muted == on) return;
        try {
            AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
            int dir = on ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE;
            am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, dir, 0);
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, dir, 0);
            muted = on;
        } catch (Exception ignored) {}
    }

    private static void send(boolean ok, ArrayList<String> texts, String err) {
        try {
            JSONObject o = new JSONObject().put("ok", ok).put("texts", new JSONArray(texts == null ? new ArrayList<String>() : texts));
            if (err != null) o.put("err", err);
            js("window.onVoice&&onVoice(" + o + ")");
        } catch (Exception ignored) {}
    }

    private static void js(final String code) {
        final WebView w = web;
        if (w == null) return;
        w.post(() -> { try { w.evaluateJavascript(code, null); } catch (Exception ignored) {} });
    }
}
