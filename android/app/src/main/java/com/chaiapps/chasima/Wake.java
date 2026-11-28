package com.chaiapps.chasima;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/**
 * ⏰ שעון מעורר שאבא מגדיר מרחוק. נשמר בנגן ומצלצל גם בלי אינטרנט.
 * cfg.wake = [{id, h:"07:00", d:[0..5] (0=ראשון), on, lbl, snd:"ring"|"siren"|"rec"}]
 * cfg.wakeSkip = ["yyyy-MM-dd", ...] ימים טובים (אבא מחשב לפי הלוח העברי). בשבת – אף פעם.
 */
public class Wake extends BroadcastReceiver {
    static final String ACT = "com.chaiapps.chasima.WAKE";

    @Override
    public void onReceive(Context c, Intent i) {
        String id = i.getStringExtra("id");
        JSONObject a = find(c, id);
        if (a == null && !"snooze".equals(i.getStringExtra("kind"))) { schedule(c); return; }
        if (a == null) a = new JSONObject();
        if (holyNow(c)) { schedule(c); return; }       // 🕯️ לא מצלצלים בשבת/חג
        fire(c, id, a.optString("lbl", ""), a.optString("snd", "ring"), i.getIntExtra("snz", 0));
        schedule(c);
    }

    static void fire(Context c, String id, String lbl, String snd, int snz) {
        Intent w = new Intent(c, WakeActivity.class).putExtra("id", id).putExtra("lbl", lbl).putExtra("snd", snd).putExtra("snz", snz)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try { c.startActivity(w); } catch (Exception ignored) {}
        // גיבוי: התראה במסך מלא (אם אנדרואיד לא נתן לפתוח מסך מהרקע)
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel("wake", "שעון מעורר", NotificationManager.IMPORTANCE_HIGH);
                ch.setSound(null, null);
                nm.createNotificationChannel(ch);
            }
            PendingIntent pi = PendingIntent.getActivity(c, 3301, w, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "wake") : new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("⏰ בוקר טוב!")
                    .setContentText(lbl.isEmpty() ? "הגיע הזמן לקום" : lbl).setContentIntent(pi).setFullScreenIntent(pi, true)
                    .setCategory(Notification.CATEGORY_ALARM).setOngoing(true);
            if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_MAX);
            nm.notify(3301, b.build());
        } catch (Exception ignored) {}
    }

    static void cancelNote(Context c) {
        try { ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(3301); } catch (Exception ignored) {}
    }

    static JSONObject find(Context c, String id) {
        JSONArray w = Cfg.cfg(c).optJSONArray("wake");
        if (w == null || id == null) return null;
        for (int i = 0; i < w.length(); i++) { JSONObject a = w.optJSONObject(i); if (a != null && id.equals(a.optString("id"))) return a; }
        return null;
    }

    static boolean skipDay(Context c, Calendar d) {
        if (d.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY) return true;
        String k = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(d.getTime());
        JSONArray s = Cfg.cfg(c).optJSONArray("wakeSkip");
        if (s != null) for (int i = 0; i < s.length(); i++) if (k.equals(s.optString(i))) return true;
        return false;
    }

    /** שבת/חג עכשיו (כולל ערב אחרי 15:00 – אבא לא מגדיר שעונים בערב שבת מאוחר) */
    static boolean holyNow(Context c) {
        Calendar n = Calendar.getInstance();
        if (skipDay(c, n)) return true;
        Calendar t = (Calendar) n.clone(); t.add(Calendar.DAY_OF_YEAR, 1);
        return skipDay(c, t) && n.get(Calendar.HOUR_OF_DAY) >= 15;
    }

    /** קובע את הצלצול הבא לכל שעון */
    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        int old = Cfg.p(c).getInt("wakeN", 0);
        for (int i = 0; i < Math.max(old, 8); i++) {
            PendingIntent p = PendingIntent.getBroadcast(c, 4400 + i, new Intent(c, Wake.class).setAction(ACT), PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (p != null) { am.cancel(p); p.cancel(); }
        }
        JSONArray w = Cfg.cfg(c).optJSONArray("wake");
        int n = 0;
        StringBuilder next = new StringBuilder();
        if (w != null) for (int i = 0; i < w.length() && n < 8; i++) {
            JSONObject a = w.optJSONObject(i);
            if (a == null || !a.optBoolean("on", true)) continue;
            long at = nextAt(c, a);
            if (at <= 0) continue;
            Intent it = new Intent(c, Wake.class).setAction(ACT).putExtra("id", a.optString("id"));
            PendingIntent p = PendingIntent.getBroadcast(c, 4400 + n, it, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            set(c, am, at, p);
            if (next.length() == 0 || at < Long.parseLong(next.toString())) { next.setLength(0); next.append(at); }
            n++;
        }
        Cfg.p(c).edit().putInt("wakeN", n).putLong("wakeNext", next.length() == 0 ? 0 : Long.parseLong(next.toString())).apply();
    }

    static void snooze(Context c, String id, int snz) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent it = new Intent(c, Wake.class).setAction(ACT).putExtra("id", id).putExtra("kind", "snooze").putExtra("snz", snz);
        PendingIntent p = PendingIntent.getBroadcast(c, 4499, it, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        set(c, am, System.currentTimeMillis() + 5 * 60000L, p);
    }

    private static void set(Context c, AlarmManager am, long at, PendingIntent p) {
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); return; }
            PendingIntent show = PendingIntent.getActivity(c, 4498, new Intent(c, SulamActivity.class), PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), p);
        } catch (Exception e) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); } catch (Exception ignored) {}
        }
    }

    static long nextAt(Context c, JSONObject a) {
        String h = a.optString("h", "");
        if (!h.matches("\\d{1,2}:\\d{2}")) return 0;
        int hh = Integer.parseInt(h.split(":")[0]), mm = Integer.parseInt(h.split(":")[1]);
        JSONArray d = a.optJSONArray("d");
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, hh); k.set(Calendar.MINUTE, mm); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 14; i++) {
            if (k.getTimeInMillis() > System.currentTimeMillis() + 5000) {
                int dow = k.get(Calendar.DAY_OF_WEEK) - 1; // 0=ראשון
                boolean dayOk = d == null || d.length() == 0;
                if (d != null) for (int j = 0; j < d.length(); j++) if (d.optInt(j, -1) == dow) dayOk = true;
                Calendar nx = (Calendar) k.clone(); nx.add(Calendar.DAY_OF_YEAR, 1);
                boolean erevLate = skipDay(c, nx) && hh >= 15;
                if (dayOk && !skipDay(c, k) && !erevLate) return k.getTimeInMillis();
            }
            k.add(Calendar.DAY_OF_YEAR, 1);
        }
        return 0;
    }
}
