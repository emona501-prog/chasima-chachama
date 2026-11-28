package com.chaiapps.chasima;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSuggestion;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 📶 רשתות WiFi שאבא הגדיר (למשל הנקודה החמה של הטלפון שלו).
 * הנגן מוסיף אותן לאנדרואיד כ"רשתות מוצעות" – ואנדרואיד מתחבר אליהן לבד כשהן בטווח
 * וכשאין רשת שמורה אחרת. (אנדרואיד מבקש אישור חד-פעמי בהתראה בפעם הראשונה.)
 */
final class WifiNets {
    private WifiNets() {}

    /** נקרא אחרי כל משיכת הגדרות. מעדכן רק כשהרשימה השתנתה. */
    static void apply(Context c) {
        if (Build.VERSION.SDK_INT < 29) return;
        try {
            JSONArray arr = Cfg.cfg(c).optJSONArray("wifi");
            String now = arr == null ? "[]" : arr.toString();
            String last = Cfg.p(c).getString("wifiApplied", "");
            if (now.equals(last)) return;
            WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return;
            // מסירים את מה שהוספנו בפעם הקודמת
            List<WifiNetworkSuggestion> old = build(last.isEmpty() ? new JSONArray() : new JSONArray(last));
            if (!old.isEmpty()) try { wm.removeNetworkSuggestions(old); } catch (Exception ignored) {}
            List<WifiNetworkSuggestion> add = build(arr == null ? new JSONArray() : arr);
            int r = add.isEmpty() ? 0 : wm.addNetworkSuggestions(add);
            if (r == 0) Cfg.p(c).edit().putString("wifiApplied", now).apply();
        } catch (Exception ignored) {}
    }

    private static List<WifiNetworkSuggestion> build(JSONArray arr) {
        List<WifiNetworkSuggestion> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT < 29) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject n = arr.optJSONObject(i);
            if (n == null) continue;
            String ssid = n.optString("s", "").trim(), pass = n.optString("p", "");
            if (ssid.isEmpty()) continue;
            try {
                WifiNetworkSuggestion.Builder b = new WifiNetworkSuggestion.Builder().setSsid(ssid).setPriority(1000 - i);
                if (pass.length() >= 8) b.setWpa2Passphrase(pass);
                out.add(b.build());
                if (pass.length() >= 8 && Build.VERSION.SDK_INT >= 29) {
                    try { out.add(new WifiNetworkSuggestion.Builder().setSsid(ssid).setWpa3Passphrase(pass).setPriority(999 - i).build()); }
                    catch (Exception ignored) {}
                }
            } catch (Exception ignored) {}
        }
        return out;
    }

    /** מסכי WiFi בהגדרות – פתוחים לילד (כמו בלוטות'). */
    static boolean isWifiScreen(String t) {
        String s = t.toLowerCase(java.util.Locale.US);
        return s.contains("wi-fi") || s.contains("wifi") || s.contains("וויי-פיי") || s.contains("ויי-פיי") || s.contains("וייפיי")
                || s.contains("רשת ואינטרנט") || s.contains("network & internet") || s.contains("internet") || s.contains("אינטרנט")
                || s.contains("נקודה חמה") || s.contains("hotspot") || s.contains("הוספת רשת") || s.contains("add network")
                || s.contains("רשתות שמורות") || s.contains("saved networks");
    }
}
