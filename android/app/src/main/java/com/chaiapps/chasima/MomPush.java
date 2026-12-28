package com.chaiapps.chasima;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 🔔 התראה לאייפון של אמא כשהילד שולח הודעה בצ'אט – דרך ntfy.sh.
 * cfg.momN = שם הערוץ הסודי. בהתראה אין תוכן של ההודעה – רק שהגיעה הודעה.
 */
final class MomPush {
    private MomPush() {}
    private static volatile long last = 0;

    /** body = ההודעה שנשלחה לצ'אט */
    static void onChat(Context c, String body) {
        try {
            if (!"k".equals(new JSONObject(body).optString("from"))) return;
            long now = System.currentTimeMillis();
            if (now - last < 20000) return;          // כמה הודעות ברצף = התראה אחת
            if (send(c, "💬 הודעה חדשה מ" + Cfg.kid(c), "לחצי כדי לפתוח את הצ'אט") == null) last = now;
        } catch (Exception ignored) {}
    }

    /** cfg.momTest = זמן הלחיצה על "התראת בדיקה" אצל אבא. התוצאה חוזרת ל-st.momMsg */
    static void test(Context c) {
        try {
            long t = Cfg.cfg(c).optLong("momTest", 0);
            if (t == 0 || t <= Cfg.p(c).getLong("momTestV", 0)) return;
            Cfg.p(c).edit().putLong("momTestV", t).apply();
            final Context a = c.getApplicationContext();
            new Thread(() -> {
                String err = send(a, "🔔 בדיקה – ההתראות עובדות!", "כך תיראה התראה כש" + Cfg.kid(a) + " שולח הודעה");
                try {
                    Fb.patch("d/" + Cfg.deviceId(a) + "/st", new JSONObject().put("momMsg",
                            err == null ? "✅ הנגן שלח את ההתראה" : "⚠️ הנגן לא הצליח לשלוח: " + err).put("momMsgT", t).toString());
                } catch (Exception ignored) {}
            }).start();
        } catch (Exception ignored) {}
    }

    /** null = נשלח; אחרת תיאור התקלה */
    private static String send(Context c, String title, String msg) {
        String topic = Cfg.cfg(c).optString("momN", "");
        if (!topic.matches("[A-Za-z0-9_-]{8,64}")) return "אין ערוץ";
        HttpURLConnection h = null;
        try {
            byte[] b = new JSONObject().put("topic", topic).put("title", title).put("message", msg)
                    .put("priority", 4).put("click", BuildConfig.SITE + "mom.html").toString().getBytes("UTF-8");
            h = (HttpURLConnection) new URL("https://ntfy.sh/").openConnection();
            h.setConnectTimeout(15000); h.setReadTimeout(15000);
            h.setRequestMethod("POST"); h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream o = h.getOutputStream()) { o.write(b); }
            int code = h.getResponseCode();
            return code < 300 ? null : "קוד " + code;
        } catch (Exception e) {
            return "אין גישה לשרת ההתראות (" + e.getClass().getSimpleName() + ")";
        } finally { if (h != null) h.disconnect(); }
    }
}
