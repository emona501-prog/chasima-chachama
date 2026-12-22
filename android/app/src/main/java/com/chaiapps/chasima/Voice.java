package com.chaiapps.chasima;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * 🎙️ פקודות קוליות – זיהוי דיבור בעברית (שירות הדיבור של הנגן, חינם).
 * התוצאה חוזרת לדף: window.onVoice({ok, texts:[…], err})
 */
final class Voice {
    private static SpeechRecognizer rec;

    static boolean available(Activity a) {
        try { return SpeechRecognizer.isRecognitionAvailable(a); } catch (Exception e) { return false; }
    }

    static void start(final Activity a, final WebView web) {
        a.runOnUiThread(() -> {
            if (!available(a)) { send(web, false, null, "none"); return; }
            if (a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 7731);
                send(web, false, null, "perm");
                return;
            }
            try {
                if (rec != null) { try { rec.destroy(); } catch (Exception ignored) {} }
                rec = SpeechRecognizer.createSpeechRecognizer(a);
                rec.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle b) { js(web, "window.onVoiceState&&onVoiceState('listen')"); }
                    @Override public void onBeginningOfSpeech() {}
                    @Override public void onRmsChanged(float v) {}
                    @Override public void onBufferReceived(byte[] b) {}
                    @Override public void onEndOfSpeech() { js(web, "window.onVoiceState&&onVoiceState('think')"); }
                    @Override public void onError(int e) { send(web, false, null, "e" + e); cleanup(); }
                    @Override public void onResults(Bundle b) {
                        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        send(web, r != null && !r.isEmpty(), r, null); cleanup();
                    }
                    @Override public void onPartialResults(Bundle b) {}
                    @Override public void onEvent(int t, Bundle b) {}
                });
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL");
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "he-IL");
                i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
                i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, a.getPackageName());
                rec.startListening(i);
            } catch (Exception e) { send(web, false, null, "x"); }
        });
    }

    static void stop() { try { if (rec != null) rec.stopListening(); } catch (Exception ignored) {} }

    private static void cleanup() { try { if (rec != null) rec.destroy(); } catch (Exception ignored) {} rec = null; }

    private static void send(WebView web, boolean ok, ArrayList<String> texts, String err) {
        try {
            JSONObject o = new JSONObject().put("ok", ok).put("texts", new JSONArray(texts == null ? new ArrayList<String>() : texts));
            if (err != null) o.put("err", err);
            js(web, "window.onVoice&&onVoice(" + o + ")");
        } catch (Exception ignored) {}
    }

    private static void js(final WebView web, final String code) {
        web.post(() -> { try { web.evaluateJavascript(code, null); } catch (Exception ignored) {} });
    }
}
