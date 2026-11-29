package com.chaiapps.chasima;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

/**
 * 🔑 בקשת הרשאות "ישר לעניין": אם אפשר – מקפיץ את חלון האישור,
 * ואם המשתמש כבר סירב לתמיד – פותח ישר את מסך ההרשאות של האפליקציה בהגדרות.
 */
final class Perm {
    private Perm() {}

    static String perm(String name) {
        switch (name) {
            case "mic": return android.Manifest.permission.RECORD_AUDIO;
            case "camera": return android.Manifest.permission.CAMERA;
            case "location": return android.Manifest.permission.ACCESS_FINE_LOCATION;
            case "notif": return Build.VERSION.SDK_INT >= 33 ? "android.permission.POST_NOTIFICATIONS" : null;
            default: return null;
        }
    }

    private static SharedPreferences sp(Activity a) { return a.getSharedPreferences("perm", 0); }

    static boolean granted(Activity a, String name) {
        if ("write".equals(name)) return android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.System.canWrite(a);
        if ("notif".equals(name)) {
            try {
                android.app.NotificationManager nm = (android.app.NotificationManager) a.getSystemService(Activity.NOTIFICATION_SERVICE);
                if (nm != null && !nm.areNotificationsEnabled()) return false;
            } catch (Exception ignored) {}
        }
        String p = perm(name);
        return p == null || a.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    /** granted / ask (יקפוץ חלון) / blocked (רק דרך ההגדרות) */
    static String state(Activity a, String name) {
        if (granted(a, name)) return "granted";
        String p = perm(name);
        if (p == null) return "blocked";
        if (!sp(a).getBoolean(p, false)) return "ask";
        return a.shouldShowRequestPermissionRationale(p) ? "ask" : "blocked";
    }

    /** מבקש. מחזיר true אם נפתח חלון אישור (התשובה תגיע ל-onRequestPermissionsResult) */
    static boolean ask(Activity a, String name, int req) {
        String st = state(a, name);
        if ("granted".equals(st)) return false;
        if ("blocked".equals(st)) { openSettings(a, name); return false; }
        String p = perm(name);
        sp(a).edit().putBoolean(p, true).apply();
        a.requestPermissions(new String[]{p}, req);
        return true;
    }

    /** אחרי תשובה שלילית "לתמיד" – ישר להגדרות */
    static void afterResult(Activity a, String name) {
        if (!granted(a, name) && "blocked".equals(state(a, name))) openSettings(a, name);
    }

    static void openSettings(Activity a, String name) {
        try {
            Intent i;
            if ("write".equals(name) && Build.VERSION.SDK_INT >= 23) {
                i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.getPackageName()));
            } else if ("notif".equals(name) && Build.VERSION.SDK_INT >= 26) {
                i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName());
            } else {
                i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()));
            }
            a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            String what = "write".equals(name) ? "שינוי הגדרות מערכת" : "mic".equals(name) ? "מיקרופון" : "camera".equals(name) ? "מצלמה" : "location".equals(name) ? "מיקום" : "התראות";
            android.widget.Toast.makeText(a, "write".equals(name) ? "🔑 מדליקים \"לאפשר שינוי הגדרות מערכת\" וחוזרים"
                    : "🔑 לוחצים \"הרשאות\" ← " + what + " ← \"אפשר\"", android.widget.Toast.LENGTH_LONG).show();
        } catch (Exception ignored) {}
    }
}
