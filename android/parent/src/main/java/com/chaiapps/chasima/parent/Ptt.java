package com.chaiapps.chasima.parent;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 📻 מכשיר קשר: מאזין ל-d/<id>/pttLast (מיידי, בזרם), וכשמגיע שידור מהצד השני – מוריד ומשמיע מיד
 * עם "ביפ" בהתחלה ו"קששש" בסוף. האפקט של קול-מכשיר-קשר כבר צרוב בהקלטה אצל השולח.
 */
final class Ptt {
    private Ptt() {}
    private static final AtomicBoolean stop = new AtomicBoolean(false);
    private static volatile boolean running = false;
    interface Gate { boolean ok(); }

    /** me = "k" בנגן, "p" אצל אבא. gate – האם לנגן עכשיו (שבת / אבא במסך הפתוח וכו') */
    static void start(final Context c0, final String id, final String me, final Gate gate) {
        if (running || id == null || id.isEmpty()) return;
        running = true;
        final Context c = c0.getApplicationContext();
        new Thread(() -> {
            long wait = 3000;
            while (!stop.get()) {
                try {
                    Fb.stream("d/" + id + "/pttLast", (ev, data) -> {
                        if (!ev.equals("put") && !ev.equals("patch")) return;
                        try {
                            JSONObject o = new JSONObject(data).optJSONObject("data");
                            if (o == null) return;
                            onLast(c, id, me, o, gate);
                        } catch (Exception ignored) {}
                    }, stop);
                    wait = 3000;
                } catch (Exception e) {
                    try { Thread.sleep(wait); } catch (InterruptedException ie) { return; }
                    wait = Math.min(wait * 2, 30000);
                }
            }
        }).start();
    }

    private static void onLast(Context c, String id, String me, JSONObject o, Gate gate) {
        String from = o.optString("from"), k = o.optString("k");
        long t = o.optLong("t", 0);
        android.content.SharedPreferences sp = c.getSharedPreferences("ptt", 0);
        long last = sp.getLong("last", 0);
        if (last == 0) { sp.edit().putLong("last", t).apply(); return; }   // פעם ראשונה – לא משמיעים ישנים
        if (t <= last || from.equals(me) || k.isEmpty()) return;
        sp.edit().putLong("last", t).apply();
        if (System.currentTimeMillis() - t > 5 * 60000) return;           // שידור ישן (הייתי מנותק) – רק בצ'אט
        if (gate != null && !gate.ok()) return;
        try {
            JSONObject m = new JSONObject(Fb.get("d/" + id + "/ptt/" + k));
            byte[] b = android.util.Base64.decode(m.getString("b64"), android.util.Base64.DEFAULT);
            File f = new File(c.getCacheDir(), "ptt_in");
            try (FileOutputStream out = new FileOutputStream(f)) { out.write(b); }
            play(c, f);
        } catch (Exception ignored) {}
    }

    private static synchronized void play(Context c, File f) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) < am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 3)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 2, 0);
        } catch (Exception ignored) {}
        fx(true);
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            mp.setDataSource(f.getAbsolutePath());
            mp.prepare();
            final Object lk = new Object();
            final boolean[] dn = {false};
            mp.setOnCompletionListener(x -> { synchronized (lk) { dn[0] = true; lk.notifyAll(); } });
            mp.start();
            synchronized (lk) { if (!dn[0]) lk.wait(Math.max(2000, mp.getDuration() + 1500)); }
            mp.release();
        } catch (Exception ignored) {}
        fx(false);
    }

    /** ביפ (התחלה) / קששש (סוף) – נוצרים בקוד */
    private static void fx(boolean beep) {
        try {
            int sr = 22050, n = beep ? sr * 18 / 100 : sr * 28 / 100;
            short[] s = new short[n];
            java.util.Random r = new java.util.Random();
            for (int i = 0; i < n; i++) {
                double env = beep ? (i < 200 ? i / 200.0 : (n - i < 300 ? (n - i) / 300.0 : 1)) : Math.max(0, 1 - i / (double) n);
                double v = beep ? Math.sin(2 * Math.PI * (i < n / 2 ? 1400 : 1850) * i / sr) * 0.35
                        : (r.nextDouble() * 2 - 1) * 0.28 * env + Math.sin(2 * Math.PI * 900 * i / sr) * 0.05 * env;
                s[i] = (short) (v * env * 32767);
            }
            AudioTrack at = new AudioTrack(AudioManager.STREAM_MUSIC, sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, n * 2, AudioTrack.MODE_STATIC);
            at.write(s, 0, n);
            at.play();
            Thread.sleep(n * 1000L / sr + 60);
            at.release();
        } catch (Exception ignored) {}
    }
}
