package com.chaiapps.chasima;

import android.content.Context;
import android.content.Intent;

/** 🔐 קוד הורה: 3 טעויות → הנגן ננעל ל-20 דקות, צילום, והודעה לאבא. */
final class Pin {
    private Pin() {}
    static final long LOCK_MS = 20 * 60000L;

    static boolean locked(Context c) { return Cfg.p(c).getLong("pinLockUntil", 0) > System.currentTimeMillis(); }
    static long until(Context c) { return Cfg.p(c).getLong("pinLockUntil", 0); }

    /** בודק קוד. מחזיר true אם נכון. בזמן נעילה – תמיד false. טעויות נספרות רק ב-15 הדקות האחרונות. */
    static boolean check(Context c, String p) {
        if (locked(c)) return false;
        String want = Cfg.cfg(c).optString("pin", "");
        if (!want.isEmpty() && want.equals(p == null ? "" : p.trim())) {
            Cfg.p(c).edit().putInt("badPin", 0).apply();
            return true;
        }
        long now = System.currentTimeMillis();
        int f = now - Cfg.p(c).getLong("badPinAt", 0) > 15 * 60000L ? 1 : Cfg.p(c).getInt("badPin", 0) + 1;
        Cfg.p(c).edit().putInt("badPin", f).putLong("badPinAt", now).apply();
        if (f >= 3) lock(c);
        return false;
    }

    /** כמה ניסיונות נשארו לפני נעילה */
    static int left(Context c) {
        if (System.currentTimeMillis() - Cfg.p(c).getLong("badPinAt", 0) > 15 * 60000L) return 3;
        return Math.max(0, 3 - Cfg.p(c).getInt("badPin", 0));
    }

    /** אבא שחרר מרחוק */
    static void unlock(Context c) {
        Cfg.p(c).edit().putLong("pinLockUntil", 0).putInt("badPin", 0).apply();
    }

    /** שדה קוד: בלי שמירת סיסמה של גוגל ובלי השלמה אוטומטית */
    static void noAutofill(android.widget.EditText e) {
        if (android.os.Build.VERSION.SDK_INT >= 26) e.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        e.setSaveEnabled(false);
    }

    static void lock(Context c) {
        final Context a = c.getApplicationContext();
        long u = System.currentTimeMillis() + LOCK_MS;
        Cfg.p(a).edit().putInt("badPin", 0).putLong("pinLockUntil", u).apply();
        Outbox.event(a, "pin");
        Trail.start(a, "pin");
        show(a);
    }

    static void show(Context c) {
        try {
            c.startActivity(new Intent(c, PinLockActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (Exception ignored) {}
    }
}
