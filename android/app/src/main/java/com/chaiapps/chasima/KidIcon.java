package com.chaiapps.chasima;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.json.JSONObject;

/** 👑 אייקון "הסולם שלי" במסך הבית – לפי הדמות שאבא בחר (נחמן / דניאל) */
final class KidIcon {
    private KidIcon() {}

    static boolean daniel(Context c) { return "daniel".equals(Cfg.cfg(c).optString("kidAv", "")); }

    static int res(Context c) { return daniel(c) ? R.mipmap.ic_sulam_d : R.mipmap.ic_sulam; }

    static void apply(Context c) {
        try {
            if (Cfg.cfg(c).length() == 0) return;   // עוד לא ידוע מי הילד
            PackageManager pm = c.getPackageManager();
            boolean d = daniel(c);
            ComponentName n = new ComponentName(c, c.getPackageName() + ".SulamActivity"), dn = new ComponentName(c, c.getPackageName() + ".SulamDaniel");
            boolean now = pm.getComponentEnabledSetting(dn) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
            if (now == d) return;
            pm.setComponentEnabledSetting(d ? dn : n, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
            pm.setComponentEnabledSetting(d ? n : dn, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        } catch (Exception ignored) {}
    }

    /** טביעת אצבע של הילד – כשהיא משתנה, הסולם נטען מחדש עם הדמות הנכונה */
    static String sig(Context c) {
        JSONObject o = Cfg.cfg(c);
        return o.optString("name", "") + "|" + o.optString("kidAv", "") + "|" + o.optString("prof", "");
    }
}
