package com.chaiapps.chasima;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.webkit.WebView;

import org.json.JSONObject;

import java.util.ArrayList;

/**
 * 📚 הקשבה לקריאה בקול בספרייה של הסולם. כל האזנה היא משפט אחד – הדף מבקש להתחיל שוב.
 * לדף: window.onSR({t:"מה ששמענו", f:סופי?}) / {err:קוד} / {end:1}
 */
final class Reader {
    private Reader() {}
    private static SpeechRecognizer rec;
    private static int sid = 0;
    private static boolean muted = false, googleBad = false;

    static boolean available(Context c) {
        try { return SpeechRecognizer.isRecognitionAvailable(c); } catch (Exception e) { return false; }
    }

    static void start(final Activity a, final WebView w) {
        a.runOnUiThread(() -> { mute(a, true); begin(a, w, ++sid, !googleBad); });
    }

    static void stop(final Activity a) {
        a.runOnUiThread(() -> { sid++; kill(); mute(a, false); });
    }

    private static void kill() {
        try { if (rec != null) { rec.cancel(); rec.destroy(); } } catch (Exception ignored) {}
        rec = null;
    }

    /** המנוע של גוגל טוב יותר בעברית; אם הוא לא עובד – מנוע ברירת המחדל */
    private static ComponentName google(Context c) {
        try {
            ComponentName other = null;
            for (ResolveInfo r : c.getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0)) {
                if (r.serviceInfo == null) continue;
                String p = r.serviceInfo.packageName;
                if ("com.google.android.googlequicksearchbox".equals(p)) return new ComponentName(p, r.serviceInfo.name);
                if (other == null && p.startsWith("com.google.android")) other = new ComponentName(p, r.serviceInfo.name);
            }
            return other;
        } catch (Exception e) { return null; }
    }

    private static void begin(final Activity a, final WebView w, final int id, final boolean useGoogle) {
        if (id != sid) return;
        kill();
        final ComponentName g = useGoogle ? google(a) : null;
        try {
            rec = g != null ? SpeechRecognizer.createSpeechRecognizer(a, g) : SpeechRecognizer.createSpeechRecognizer(a);
            rec.setRecognitionListener(new RecognitionListener() {
                private boolean spoke = false;
                @Override public void onReadyForSpeech(Bundle b) {}
                @Override public void onBeginningOfSpeech() { spoke = true; }
                @Override public void onRmsChanged(float v) {}
                @Override public void onBufferReceived(byte[] b) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onError(int e) {
                    if (id != sid) return;
                    // 6 = שקט, 7 = לא זוהה, 8 = עסוק, 1/2/4 = רשת, 9 = הרשאה. כל השאר לפני שנשמע משהו = המנוע לא מתאים
                    if (g != null && !spoke && e != 6 && e != 7 && e != 8 && e != 1 && e != 2 && e != 4 && e != 9) {
                        googleBad = true; w.post(() -> begin(a, w, id, false)); return;
                    }
                    send(w, null, false, e, true);
                }
                @Override public void onResults(Bundle b) { if (id == sid) send(w, first(b), true, -1, true); }
                @Override public void onPartialResults(Bundle b) { if (id == sid && first(b) != null) send(w, first(b), false, -1, false); }
                @Override public void onEvent(int t, Bundle b) {}
            });
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "he-IL");
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, a.getPackageName());
            // ילד קורא לאט ועוצר בין מילים – לא לסגור מהר
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
            rec.startListening(i);
        } catch (Exception e) {
            if (g != null) { googleBad = true; begin(a, w, id, false); }
            else send(w, null, false, 5, true);
        }
    }

    private static String first(Bundle b) {
        ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return r == null || r.isEmpty() || r.get(0).trim().isEmpty() ? null : r.get(0);
    }

    private static void send(final WebView w, String t, boolean fin, int err, boolean end) {
        try {
            JSONObject o = new JSONObject();
            if (t != null) o.put("t", t).put("f", fin);
            if (err >= 0) o.put("err", err);
            if (end) o.put("end", 1);
            final String js = "window.onSR&&onSR(" + o + ")";
            w.post(() -> { try { w.evaluateJavascript(js, null); } catch (Exception ignored) {} });
        } catch (Exception ignored) {}
    }

    /** משתיק רק את הצפצוף של תחילת ההקשבה */
    private static void mute(Activity a, boolean on) {
        if (muted == on) return;
        muted = on;
        int dir = on ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE;
        AudioManager am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        for (int s : new int[]{AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM})
            try { am.adjustStreamVolume(s, dir, 0); } catch (Exception ignored) {}
    }
}
