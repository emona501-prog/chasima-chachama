package com.chaiapps.chasima.parent;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.PowerManager;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 📻 מכשיר קשר: מאזין ל-d/<id>/pttLast (בזרם), וכשמגיע שידור מהצד השני – מוריד ומשמיע מיד
 * עם "ביפ" בהתחלה ו"קששש" בסוף.
 * - ההשמעה בתור נפרד (לא חוסמת את הזרם), עם נעילת ערות ומיקוד שמע (משחק מונמך בזמן השידור).
 * - אפשר לעצור באמצע (stopNow) – זה גם מנקה את התור.
 */
final class Ptt {
    private Ptt() {}
    private static final AtomicBoolean stop = new AtomicBoolean(false);
    private static final java.util.Set<String> running = new java.util.HashSet<>();   // 👨‍👦‍👦 האזנה לכל ילד
    private static final ExecutorService q = Executors.newSingleThreadExecutor();
    private static volatile MediaPlayer cur = null;
    private static volatile long gen = 0;          // stopNow מעלה – כל מה שבתור מתבטל
    private static volatile long playingUntil = 0;
    interface Gate { boolean ok(); }

    /** me = "k" בנגן, "p" אצל אבא. gate – האם לנגן עכשיו (שבת וכו') */
    static void start(final Context c0, final String id, final String me, final Gate gate) {
        if (id == null || id.isEmpty()) return;
        synchronized (running) { if (!running.add(id)) return; }
        final Context c = c0.getApplicationContext();
        new Thread(() -> {
            long wait = 3000;
            while (!stop.get()) {
                final boolean[] first = {true};   // האירוע הראשון בכל חיבור = המצב הקיים, לא שידור חדש
                try {
                    Fb.stream("d/" + id + "/pttLast", (ev, data) -> {
                        if (!ev.equals("put") && !ev.equals("patch")) return;
                        boolean snap = first[0]; first[0] = false;
                        try {
                            JSONObject o = new JSONObject(data).optJSONObject("data");
                            if (o == null) {              // עוד לא היה אף שידור – הבא בתור כבר יתנגן
                                android.content.SharedPreferences sp = c.getSharedPreferences("ptt", 0);
                                if (snap && sp.getLong("last_" + id, 0) == 0) sp.edit().putLong("last_" + id, 1).apply();
                                return;
                            }
                            onLast(c, id, me, o, gate, snap);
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

    static boolean isPlaying() { return cur != null || System.currentTimeMillis() < playingUntil; }

    /** עצירה מיידית של מה שמתנגן + ביטול התור */
    static void stopNow() {
        gen++;
        MediaPlayer m = cur;
        if (m != null) { try { m.stop(); } catch (Exception ignored) {} }
    }

    private static void onLast(Context c, String id, String me, JSONObject o, Gate gate, boolean snap) {
        String from = o.optString("from"), k = o.optString("k");
        long t = o.optLong("t", 0);
        android.content.SharedPreferences sp = c.getSharedPreferences("ptt", 0);
        long last = sp.getLong("last_" + id, 0);
        if (t <= last || k.isEmpty()) return;
        sp.edit().putLong("last_" + id, t).apply();
        if (from.equals(me)) return;
        if (last == 0) return;                                             // פעם ראשונה אי-פעם – לא משמיעים ישנים
        // רק בתמונת-המצב שבתחילת החיבור בודקים גיל (התנתקתי ל-5 דק' ויותר → רק בצ'אט). שידור חי – תמיד מתנגן.
        if (snap && Math.abs(System.currentTimeMillis() - t) > 5 * 60000) return;
        if (gate != null && !gate.ok()) return;
        final long g = gen;
        q.execute(() -> fetchPlay(c, id, k, g));
    }

    private static void fetchPlay(Context c, String id, String k, long g) {
        if (g != gen) return;
        PowerManager.WakeLock wl = null;
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm != null) { wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "chasima:ptt"); wl.acquire(90000); }
        } catch (Exception ignored) {}
        try {
            String js = null;
            for (int i = 0; i < 3 && js == null; i++) {                    // רשת חלשה – עוד ניסיון
                try { js = Fb.get("d/" + id + "/ptt/" + k); } catch (Exception e) { try { Thread.sleep(1200); } catch (InterruptedException ie) { return; } }
            }
            if (js == null || js.equals("null") || g != gen) return;
            JSONObject m = new JSONObject(js);
            byte[] b = android.util.Base64.decode(m.getString("b64"), android.util.Base64.DEFAULT);
            File f = new File(c.getCacheDir(), "ptt_in_" + k);
            try (FileOutputStream out = new FileOutputStream(f)) { out.write(b); }
            play(c, f, g, m.optDouble("d", 0));
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        } catch (Exception ignored) {
        } finally {
            try { if (wl != null && wl.isHeld()) wl.release(); } catch (Exception ignored) {}
        }
    }

    private static void play(Context c, File f, long g, double sentSec) {
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        AudioAttributes aa = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        Object focus = null;
        try {
            if (am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) < am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 3)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 2, 0);
        } catch (Exception ignored) {}
        try {
            if (am != null) {
                if (Build.VERSION.SDK_INT >= 26) {
                    AudioFocusRequest fr = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                            .setAudioAttributes(aa).setOnAudioFocusChangeListener(x -> {}).build();
                    am.requestAudioFocus(fr); focus = fr;
                } else {
                    am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
                }
            }
        } catch (Exception ignored) {}
        try {
            playingUntil = System.currentTimeMillis() + 2000;
            fx(true);
            if (g != gen) return;
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(aa);
            mp.setDataSource(f.getAbsolutePath());
            mp.prepare();
            final Object lk = new Object();
            final boolean[] dn = {false};
            mp.setOnCompletionListener(x -> { synchronized (lk) { dn[0] = true; lk.notifyAll(); } });
            mp.setOnErrorListener((x, w, e) -> { synchronized (lk) { dn[0] = true; lk.notifyAll(); } return true; });
            cur = mp;
            // ⚠️ הקלטה מהטלפון (webm) לרוב בלי אורך בכותרת → getDuration מחזיר 0/-1. לא חותכים לפי זה!
            // מחכים לסיום האמיתי; תקרה רק לביטחון: האורך הידוע (או ששלח השולח) + מרווח, לכל היותר 75 שנ'.
            long known = Math.max(mp.getDuration(), (long) (sentSec * 1000));
            long cap = known > 0 ? Math.min(75000, known + 4000) : 75000;
            playingUntil = System.currentTimeMillis() + cap;
            mp.start();
            long end = System.currentTimeMillis() + cap;
            synchronized (lk) {
                while (!dn[0] && g == gen && System.currentTimeMillis() < end) lk.wait(250);
            }
            cur = null;
            try { mp.release(); } catch (Exception ignored) {}
            if (g == gen) fx(false);
        } catch (Exception ignored) {
            cur = null;
        } finally {
            playingUntil = 0;
            try {
                if (am != null) {
                    if (Build.VERSION.SDK_INT >= 26 && focus != null) am.abandonAudioFocusRequest((AudioFocusRequest) focus);
                    else am.abandonAudioFocus(null);
                }
            } catch (Exception ignored) {}
        }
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
