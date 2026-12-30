package com.chaiapps.chasima;

import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

/** 🛡️ חוסם פרסומות = "DNS פרטי" של אנדרואיד */
final class Dns {
    private Dns() {}
    static final String HOST = "family.adguard-dns.com";
    /** 🛡️ הסינון שאבא בחר. Control D משפחתי = חוסם תוכן למבוגרים בלי "מצב מוגבל" ביוטיוב */
    static final String[] OK_HOSTS = {"child-noads.joindns4.eu", "family.adguard-dns.com", "family.freedns.controld.com", "dns.adguard-dns.com", "family.cloudflare-dns.com", "adult-filter-dns.cleanbrowsing.org"};
    static String host(Context c) {
        String h = Cfg.cfg(c).optString("dnsHost", "");
        for (String x : OK_HOSTS) if (x.equals(h)) return h;
        return HOST;
    }

    static JSONObject state(Context c) {
        JSONObject o = new JSONObject();
        try {
            String mode = android.provider.Settings.Global.getString(c.getContentResolver(), "private_dns_mode");
            String host = android.provider.Settings.Global.getString(c.getContentResolver(), "private_dns_specifier");
            String srv = ""; boolean act = false;
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
                android.net.Network n = cm == null ? null : cm.getActiveNetwork();
                android.net.LinkProperties lp = n == null ? null : cm.getLinkProperties(n);
                if (lp != null) { act = lp.isPrivateDnsActive(); srv = lp.getPrivateDnsServerName() == null ? "" : lp.getPrivateDnsServerName(); }
            }
            if (host == null || host.isEmpty()) host = srv;
            boolean on = ("hostname".equals(mode) && host != null && !host.isEmpty()) || !srv.isEmpty();
            o.put("on", on); o.put("host", on ? host : ""); o.put("mode", mode == null ? "" : mode); o.put("act", act);
        } catch (Exception ignored) {}
        return o;
    }

    /** אם חסימה חכמה "בעלת המכשיר" – מדליקים לבד. אחרת false */
    static boolean autoSet(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 29 || !Owner.is(c)) return false;
        try {
            android.app.admin.DevicePolicyManager d = (android.app.admin.DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
            return d.setGlobalPrivateDnsModeSpecifiedHost(AdminReceiver.name(c), host(c)) == 0;
        } catch (Exception e) { return false; }
    }

    /** פותח את מסך הרשת (שם נמצא "DNS פרטי"), אחרי שהכתובת הועתקה */
    static void openSettings(Context c) {
        try {
            android.content.ClipboardManager cb = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cb != null) cb.setPrimaryClip(android.content.ClipData.newPlainText("dns", host(c)));
        } catch (Exception ignored) {}
        String[] acts = {"android.settings.WIRELESS_SETTINGS", "android.settings.WIFI_SETTINGS", "android.settings.SETTINGS"};
        for (String a : acts) {
            try { c.startActivity(new Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (Exception ignored) {}
        }
    }
}
