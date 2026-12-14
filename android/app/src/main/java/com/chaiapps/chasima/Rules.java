package com.chaiapps.chasima;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Set;

/** כאן מוחלט אם אפליקציה מותרת עכשיו או חסומה (ולמה). */
final class Rules {
    private Rules() {}

    static final String SETTINGS = "com.android.settings";

    /** אפליקציית החיפוש של ההגדרות (נפרדת מההגדרות עצמן) */
    static boolean isSettingsSearch(String pkg) {
        return pkg.equals("com.android.settings.intelligence") || pkg.equals("com.google.android.settings.intelligence");
    }

    static boolean isInstaller(String pkg) {
        return pkg.equals("com.android.packageinstaller")
                || pkg.equals("com.google.android.packageinstaller");
    }

    static boolean isBrowser(Context c, String pkg) {
        try {
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("http://example.com"));
            for (android.content.pm.ResolveInfo r : c.getPackageManager().queryIntentActivities(i, 0))
                if (r.activityInfo != null && pkg.equals(r.activityInfo.packageName)) return true;
        } catch (Exception ignored) {}
        return false;
    }

    static boolean isPhone(String pkg) {
        return pkg.equals("com.android.dialer") || pkg.equals("com.google.android.dialer")
                || pkg.equals("com.android.phone") || pkg.equals("com.android.server.telecom")
                || pkg.equals("com.android.emergency");
    }

    static String rule(JSONObject cfg, String pkg) {
        JSONObject r = cfg.optJSONObject("rules");
        return r != null ? r.optString(Cfg.key(pkg), "") : "";
    }

    /** המצב הנוכחי (normal / lock / free) אחרי בדיקת תפוגה. */
    static String mode(JSONObject cfg, long now) {
        String mode = cfg.optString("mode", "normal");
        long until = cfg.optLong("until", 0);
        if (!mode.equals("normal") && until > 0 && until < now) mode = "normal";
        return mode;
    }

    static int bonusToday(JSONObject cfg) {
        JSONObject b = cfg.optJSONObject("bonus");
        if (b == null || !Cfg.today().equals(b.optString("d", ""))) return 0;
        return b.optInt("m", 0);
    }

    /** האם הזמן באפליקציה הזו נספר במכסה היומית. */
    static boolean counts(Context c, String pkg, Set<String> launchable) {
        if (pkg == null || !launchable.contains(pkg)) return false;
        JSONObject cfg = Cfg.cfg(c);
        return rule(cfg, pkg).equals("allow") && !mode(cfg, System.currentTimeMillis()).equals("free");
    }

    /**
     * @return null אם מותר, אחרת הסיבה לחסימה (טקסט לילד).
     */
    static String check(Context c, String pkg, String cls, Set<String> launchable, Set<String> exempt) {
        if (pkg == null || pkg.isEmpty()) return null;
        if (exempt.contains(pkg)) return null;
        // עד שההורה מסיים את ההתקנה בנגן – לא חוסמים כלום
        if (!Cfg.setupDone(c)) return null;

        long now = System.currentTimeMillis();
        JSONObject cfg = Cfg.cfg(c);

        // מחיקת אפליקציות – מותרת תמיד (את חסימה חכמה מגן "מנהל המכשיר")
        if (isInstaller(pkg) && cls != null && cls.toLowerCase(java.util.Locale.US).contains("uninstall")) return null;

        // חלון "לאשר הרשאה?" (מיקרופון לצ'אט וכו') – מותר
        if (isInstaller(pkg) && cls != null && cls.toLowerCase(java.util.Locale.US).contains("grantpermission")) return null;

        // בלוטות' בהגדרות – תמיד מותר
        if (pkg.equals(SETTINGS) && cls != null && cls.endsWith("|bt")) return null;

        // הגדרות המכשיר והתקנת אפליקציות – רק באישור הורה
        if (pkg.equals(SETTINGS) || isInstaller(pkg)) {
            if (Cfg.localSettingsUntil(c) > now) return null;
            // 🔓 הגדרות חכמות: ההגדרות פתוחות (המסכים המסוכנים נחסמים בשומר לפי הכותרת)
            if (pkg.equals(SETTINGS) && cfg.optBoolean("smartSettings", false)) return null;
            if (cfg.optLong("settingsUntil", 0) > now) return null;
            return pkg.equals(SETTINGS) ? "ההגדרות נעולות" : "התקנת אפליקציות נעולה";
        }

        // רכיבי מערכת שאין להם אייקון (מסכי הרשאות וכו') – לא נוגעים
        if (!launchable.contains(pkg)) return null;
        if (isPhone(pkg)) return null;

        // כלים בסיסיים (מחשבון, שעון מעורר, גלריה, קבצים, בלוטות') – פתוחים תמיד, אלא אם אבא חסם במפורש
        if (isUtility(pkg) && !rule(cfg, pkg).equals("block")) return null;

        // השהיית כל ההגנה ע"י ההורה – הכל פתוח (חוץ מהגדרות/התקנה שכבר טופלו למעלה)
        if (cfg.optString("mode", "normal").equals("off")) return null;

        // שעות מנוחה – הכול נעול, גם "תמיד", גם זמן חופשי
        JSONObject rest = cfg.optJSONObject("rest");
        if (rest != null && rest.optBoolean("on", false) && inWindow(rest, now)) {
            return "עכשיו שעות מנוחה – הנגן נעול 🌙";
        }

        // 📅 "הסכם שעות": נחמן לא קבע שעות עד המועד – ננעל לפי השעות של אבא
        JSONObject deal = cfg.optJSONObject("deal");
        if (deal != null && deal.optBoolean("on", false) && !deal.optBoolean("done", false)
                && now >= deal.optLong("due", Long.MAX_VALUE)) {
            JSONObject def = deal.optJSONObject("def");
            if (def != null && inWindow(def, now)) return "⏰ לא קבעת שעות עד שישי – הנגן נעול לפי השעות של אבא";
        }

        String rule = rule(cfg, pkg);
        String mode = mode(cfg, now);

        // אישור זמני מאבא לאפליקציה מסוימת ("פתח עכשיו") – עוקף נעילה, שעות ומכסה
        JSONObject pass = cfg.optJSONObject("pass");
        if (pass != null && pass.optLong(Cfg.key(pkg), 0) > now) return null;

        // 🎮 מכסת משחקים יומית – רק משחקים, לא נוגע בשום אפליקציה אחרת
        if (Apps.isGame(c, pkg)) {
            int gm = Cfg.gameAllowedMin(cfg);
            if (gm == 0) return "🎮 היום אין משחקים";
            if (gm > 0 && Cfg.gameSec(c) >= gm * 60) return "🎮 נגמר זמן המשחקים להיום";
        }

        if (rule.equals("always")) return null;

        if (mode.equals("lock")) return "הנגן נעול כרגע על ידי אבא";
        if (rule.isEmpty()) return "האפליקציה עוד לא אושרה";
        if (rule.equals("block")) return "האפליקציה חסומה";

        // rule == allow
        if (mode.equals("free")) return null;
        JSONObject sched = cfg.optJSONObject("sched");
        if (sched != null && sched.optBoolean("on", false) && !inWindow(sched, now)) {
            return "עכשיו לא שעות השימוש בנגן";
        }
        JSONObject lim = cfg.optJSONObject("limit");
        if (lim != null && lim.optBoolean("on", false)) {
            int allowed = (lim.optInt("min", 0) + bonusToday(cfg)) * 60;
            if (Cfg.usedSec(c) >= allowed) return "נגמר זמן המסך להיום ⏱️";
        }
        return null;
    }

    /** אפליקציות כלים בסיסיות שלא צריך לחסום. */
    static boolean isUtility(String pkg) {
        String p = pkg.toLowerCase(java.util.Locale.US);
        return p.contains("calculator") || p.endsWith(".calc")
                || p.contains("deskclock") || p.endsWith(".clock") || p.contains("alarmclock")
                || p.contains("gallery")
                || p.contains("documentsui") || p.contains("filemanager") || p.contains("fileexplorer")
                || p.endsWith(".files") || p.contains("apps.nbu.files")
                || p.contains("bluetooth");
    }

    static boolean isBtScreen(String t) {
        String s = t.toLowerCase(java.util.Locale.US);
        return WifiNets.isWifiScreen(t) || s.contains("bluetooth") || s.contains("בלוטות") || s.contains("connecteddevice")
                || s.contains("מכשירים מחוברים") || s.contains("connected devices") || s.contains("pair")
                || s.contains("התאמ") || s.contains("התאם") || s.contains("מכשירים זמינים") || s.contains("available devices")
                || s.contains("מכשיר חדש") || s.contains("new device") || s.contains("previously connected") || s.contains("שחוברו בעבר");
    }

    /** המסך הראשי של ההגדרות (משם אפשר להגיע לכל דבר) */
    static boolean isSettingsHome(String cls, String t) {
        String c = cls == null ? "" : cls;
        String s = t == null ? "" : t.toLowerCase(java.util.Locale.US);
        return c.contains("SettingsHomepage") || c.equals("com.android.settings.Settings") || c.endsWith(".homepage.SettingsHomepageActivity")
                || s.contains("חיפוש בהגדרות") || s.contains("search settings");
    }

    static boolean inWindow(JSONObject sched, long now) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        int dow = cal.get(Calendar.DAY_OF_WEEK) - 1; // 0 = ראשון
        int min = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        if (matches(windows(sched, dow), min, false)) return true;
        // חלון שהתחיל אתמול ועובר את חצות
        return matches(windows(sched, (dow + 6) % 7), min, true);
    }

    private static JSONArray windows(JSONObject sched, int dow) {
        JSONObject days = sched.optJSONObject("days");
        if (days == null) {
            JSONArray arr = sched.optJSONArray("days");
            if (arr == null) return new JSONArray();
            Object o = arr.opt(dow);
            return toArray(o);
        }
        return toArray(days.opt(String.valueOf(dow)));
    }

    private static JSONArray toArray(Object o) {
        if (o instanceof JSONArray) return (JSONArray) o;
        JSONArray a = new JSONArray();
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            java.util.Iterator<String> it = j.keys();
            while (it.hasNext()) a.put(j.opt(it.next()));
        }
        return a;
    }

    private static boolean matches(JSONArray ws, int min, boolean fromYesterday) {
        for (int i = 0; i < ws.length(); i++) {
            JSONObject w = ws.optJSONObject(i);
            if (w == null) continue;
            int f = toMin(w.optString("f", "")), t = toMin(w.optString("t", ""));
            if (f < 0 || t < 0) continue;
            if (f <= t) {
                if (!fromYesterday && min >= f && min < t) return true;
            } else { // עובר חצות
                if (!fromYesterday && min >= f) return true;
                if (fromYesterday && min < t) return true;
            }
        }
        return false;
    }

    /** 🌅 שקיעה בירושלים – דקות מחצות (שעון מקומי) */
    static int sunsetMin(Calendar c) {
        double lat = 31.778, lng = 35.235, rad = Math.PI / 180;
        int N = c.get(Calendar.DAY_OF_YEAR);
        double g = 2 * Math.PI / 365 * (N - 1);
        double eq = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g) - 0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g));
        double dec = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g) - 0.006758 * Math.cos(2 * g) + 0.000907 * Math.sin(2 * g) - 0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g);
        double ha = Math.acos(Math.cos(90.833 * rad) / (Math.cos(lat * rad) * Math.cos(dec)) - Math.tan(lat * rad) * Math.tan(dec)) / rad;
        Calendar noon = (Calendar) c.clone();
        noon.set(Calendar.HOUR_OF_DAY, 12); noon.set(Calendar.MINUTE, 0);
        int tz = noon.getTimeZone().getOffset(noon.getTimeInMillis()) / 60000;
        return (int) Math.round(720 - 4 * (lng - ha) - eq + tz);
    }

    private static int toMin(String s) {
        // "sunset-20" / "sunset+10" – יחסית לשקיעה של היום
        if (s != null && s.startsWith("sunset")) {
            try {
                int off = s.length() > 6 ? Integer.parseInt(s.substring(6).replace("+", "")) : 0;
                return Math.max(0, Math.min(1439, sunsetMin(Calendar.getInstance()) + off));
            } catch (Exception e) { return -1; }
        }
        try {
            String[] p = s.split(":");
            return Integer.parseInt(p[0].trim()) * 60 + Integer.parseInt(p[1].trim());
        } catch (Exception e) {
            return -1;
        }
    }
}
