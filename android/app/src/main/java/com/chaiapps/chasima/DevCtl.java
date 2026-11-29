package com.chaiapps.chasima;

import android.content.ContentResolver;
import android.content.Context;
import android.media.AudioManager;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONObject;

/**
 * 🎛️ אבא שולט בהגדרות הנגן מרחוק: עוצמות, בהירות, כיבוי מסך, גודל טקסט – והגדרות הסולם.
 * cfg.dev = {v, vol:{m,r,n,a} (אחוזים), bri (0-100), auto (bool), to (שניות), fs (1.0=רגיל)}
 * cfg.sul = {v, voice, sfx, intro:"day"|"always"|"off", rem:"HH:mm"|""}
 */
final class DevCtl {
    private DevCtl() {}

    private static final int[][] STREAMS = {
            {'m', AudioManager.STREAM_MUSIC}, {'r', AudioManager.STREAM_RING},
            {'n', AudioManager.STREAM_NOTIFICATION}, {'a', AudioManager.STREAM_ALARM}};

    static boolean canWrite(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(c);
    }

    /** מחזיר הודעת שגיאה (או "" אם הכל הוחל) */
    static String apply(Context c, JSONObject d) {
        StringBuilder err = new StringBuilder();
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        JSONObject vol = d.optJSONObject("vol");
        if (vol != null && am != null) {
            for (int[] s : STREAMS) {
                String k = String.valueOf((char) s[0]);
                if (!vol.has(k)) continue;
                int pct = Math.max(0, Math.min(100, vol.optInt(k)));
                try { am.setStreamVolume(s[1], Math.round(am.getStreamMaxVolume(s[1]) * pct / 100f), 0); }
                catch (Exception e) { if (k.equals("r") || k.equals("n")) err.append("צלצול/התראות לא השתנו (מצב 'נא לא להפריע'?) "); }
            }
        }
        boolean needW = d.has("bri") || d.has("auto") || d.has("to") || d.has("fs");
        if (needW && !canWrite(c)) {
            err.append("בהירות/מסך/טקסט – צריך אישור \"שינוי הגדרות מערכת\" בנגן (חסימה חכמה ← קוד ← לאשר הרשאות)");
        } else if (needW) {
            ContentResolver cr = c.getContentResolver();
            try {
                if (d.has("auto")) Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                        d.optBoolean("auto") ? Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC : Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                if (d.has("bri")) {
                    if (!d.has("auto")) Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.max(5, Math.min(255, Math.round(d.optInt("bri") * 2.55f))));
                }
                if (d.has("to")) Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, Math.max(15, d.optInt("to")) * 1000);
                if (d.has("fs")) Settings.System.putFloat(cr, Settings.System.FONT_SCALE, (float) Math.max(0.8, Math.min(1.6, d.optDouble("fs", 1))));
            } catch (Exception e) { err.append("חלק מההגדרות לא הוחלו: ").append(e.getMessage()); }
        }
        return err.toString().trim();
    }

    /** הגדרות הסולם: התזכורת נשמרת כאן, השאר נקרא ע"י הסולם בפתיחה */
    static void applySul(Context c, JSONObject s) {
        android.content.SharedPreferences.Editor e = Cfg.p(c).edit().putString("sulRemote", s.toString());
        if (s.has("rem")) e.putString("sulRem", s.optString("rem", ""));
        e.apply();
    }

    /** המצב הנוכחי בנגן – לדיווח לאבא */
    static JSONObject state(Context c) {
        JSONObject o = new JSONObject();
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                JSONObject v = new JSONObject();
                for (int[] s : STREAMS) {
                    int mx = am.getStreamMaxVolume(s[1]);
                    v.put(String.valueOf((char) s[0]), mx > 0 ? Math.round(am.getStreamVolume(s[1]) * 100f / mx) : 0);
                }
                o.put("vol", v);
                o.put("ring", am.getRingerMode());   // 0 שקט, 1 רטט, 2 רגיל
            }
            ContentResolver cr = c.getContentResolver();
            o.put("bri", Math.round(Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128) / 2.55f));
            o.put("auto", Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1);
            o.put("to", Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 30000) / 1000);
            o.put("fs", Settings.System.getFloat(cr, Settings.System.FONT_SCALE, 1f));
            o.put("ws", canWrite(c));
            String sr = Cfg.p(c).getString("sulState", "");
            if (!sr.isEmpty()) o.put("sul", new JSONObject(sr));
            o.put("rem", Cfg.p(c).getString("sulRem", ""));
        } catch (Exception ignored) {}
        return o;
    }
}
