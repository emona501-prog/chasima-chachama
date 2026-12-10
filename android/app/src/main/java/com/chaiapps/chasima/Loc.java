package com.chaiapps.chasima;

import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;

import org.json.JSONObject;

/** מיקום הנגן (לאיתור אם אבד או נגנב). */
final class Loc {
    private Loc() {}

    static boolean allowed(Context c) {
        return c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** האם מותר מיקום גם כשהאפליקציה ברקע ("לאפשר כל הזמן") */
    static boolean bgAllowed(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 29) return allowed(c);
        return c.checkSelfPermission("android.permission.ACCESS_BACKGROUND_LOCATION") == PackageManager.PERMISSION_GRANTED;
    }

    static boolean enabled(Context c) {
        try {
            LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            return lm != null && (android.os.Build.VERSION.SDK_INT < 28 || lm.isLocationEnabled());
        } catch (Exception e) { return false; }
    }

    /** המיקום האחרון הידוע, או null. */
    static JSONObject last(Context c) {
        if (!allowed(c)) return null;
        try {
            LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return null;
            Location best = null;
            for (String p : lm.getAllProviders()) {
                try {
                    Location l = lm.getLastKnownLocation(p);
                    if (l == null) continue;
                    if (best == null || l.getTime() > best.getTime()) best = l;
                } catch (SecurityException ignored) {}
            }
            if (best == null) return null;
            JSONObject o = new JSONObject();
            o.put("lat", best.getLatitude());
            o.put("lng", best.getLongitude());
            o.put("acc", Math.round(best.getAccuracy()));
            o.put("t", best.getTime());
            o.put("stale", true); o.put("pr", String.valueOf(best.getProvider()));
            if (isMock(best)) o.put("mock", true);
            return o;
        } catch (Exception e) {
            return null;
        }
    }

    interface Cb { void done(JSONObject loc, String err); }

    /** 🕵️ מיקום מזויף (אפליקציית Fake GPS) */
    static boolean isMock(Location l) {
        try { return android.os.Build.VERSION.SDK_INT >= 31 ? l.isMock() : l.isFromMockProvider(); } catch (Throwable t) { return false; }
    }

    private static JSONObject toJson(Location l) {
        try {
            JSONObject o = new JSONObject();
            o.put("lat", l.getLatitude());
            o.put("lng", l.getLongitude());
            o.put("acc", Math.round(l.getAccuracy()));
            o.put("t", System.currentTimeMillis());
            o.put("pr", String.valueOf(l.getProvider()));
            if (isMock(l)) o.put("mock", true);
            // מיקום ששמור בזיכרון של הנגן מלפני יותר מ-10 דק' – לא "עכשיו"
            long age = System.currentTimeMillis() - l.getTime();
            if (l.getTime() > 0 && age > 10 * 60000L) { o.put("t", l.getTime()); o.put("stale", true); }
            return o;
        } catch (Exception e) { return null; }
    }

    /** מבקש מיקום טרי מכל מקור זמין (GPS / רשת), עד 60 שניות. */
    /** מיקום משוער לפי האינטרנט (עיר/שכונה) – כשאין GPS. */
    static JSONObject byIp() {
        try {
            java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL("https://ipwho.is/?lang=he").openConnection();
            h.setConnectTimeout(10000); h.setReadTimeout(10000);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            try (java.io.InputStream in = h.getInputStream()) { byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0) bo.write(b, 0, n); }
            JSONObject r = new JSONObject(bo.toString("UTF-8"));
            if (!r.optBoolean("success", false)) return null;
            JSONObject o = new JSONObject();
            o.put("lat", r.getDouble("latitude")); o.put("lng", r.getDouble("longitude"));
            o.put("acc", 5000); o.put("approx", true); o.put("city", r.optString("city", ""));
            o.put("t", System.currentTimeMillis());
            return o;
        } catch (Exception e) { return null; }
    }

    /**
     * 📡 מיקום לפי רשתות ה-WiFi שהנגן רואה (בלי GPS) – דיוק של עשרות מטרים בעיר.
     * שולח רק כתובות רשתות (BSSID) לשירות הפתוח BeaconDB.
     */
    static JSONObject byWifi(Context c) {
        try {
            if (!allowed(c)) return null;
            android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return null;
            try { wm.startScan(); Thread.sleep(4000); } catch (Exception ignored) {}
            java.util.List<android.net.wifi.ScanResult> rs = wm.getScanResults();
            if (rs == null || rs.size() < 2) return null;
            org.json.JSONArray aps = new org.json.JSONArray();
            for (android.net.wifi.ScanResult r : rs) {
                if (r.BSSID == null || (r.SSID != null && r.SSID.endsWith("_nomap"))) continue;
                aps.put(new JSONObject().put("macAddress", r.BSSID).put("signalStrength", r.level));
                if (aps.length() >= 20) break;
            }
            if (aps.length() < 2) return null;
            String body = new JSONObject().put("considerIp", false).put("wifiAccessPoints", aps).toString();
            java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL("https://api.beacondb.net/v1/geolocate").openConnection();
            h.setConnectTimeout(10000); h.setReadTimeout(10000);
            h.setRequestMethod("POST"); h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            h.setRequestProperty("User-Agent", "ChasimaChachama/1.0 (chaiapps)");
            try (java.io.OutputStream o = h.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
            if (h.getResponseCode() != 200) return null;
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            try (java.io.InputStream in = h.getInputStream()) { byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0) bo.write(b, 0, n); }
            JSONObject r = new JSONObject(bo.toString("UTF-8"));
            JSONObject l = r.getJSONObject("location");
            JSONObject o = new JSONObject();
            o.put("lat", l.getDouble("lat")); o.put("lng", l.getDouble("lng"));
            o.put("acc", Math.round(r.optDouble("accuracy", 100))); o.put("wifi", true);
            o.put("t", System.currentTimeMillis());
            return o;
        } catch (Exception e) { return null; }
    }

    /** 📍 קודם המיקום המדויק של גוגל (משלב GPS + WiFi + אנטנות); אם אין שירותי גוגל – השיטה הרגילה */
    static void fresh(Context c, Cb cb0) {
        if (!allowed(c)) { cb0.done(null, "הרשאת מיקום כבויה בנגן"); return; }
        boolean gms = false;
        try { gms = com.google.android.gms.common.GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(c) == com.google.android.gms.common.ConnectionResult.SUCCESS; } catch (Throwable ignored) {}
        if (!gms) { freshLm(c, cb0); return; }
        final boolean[] done = {false};
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        h.post(() -> {
            try {
                com.google.android.gms.location.FusedLocationProviderClient f = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(c);
                com.google.android.gms.location.CurrentLocationRequest rq = new com.google.android.gms.location.CurrentLocationRequest.Builder()
                        .setPriority(com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY)
                        .setDurationMillis(40000).setMaxUpdateAgeMillis(15000).build();
                f.getCurrentLocation(rq, null)
                        .addOnSuccessListener(loc -> {
                            if (done[0]) return; done[0] = true;
                            if (loc != null && loc.getAccuracy() <= 150) cb0.done(toJson(loc), "");
                            else freshLm(c, (l2, e2) -> {
                                // מה שיותר מדויק מבין השניים
                                if (loc != null && (l2 == null || l2.optDouble("acc", 99999) > loc.getAccuracy())) cb0.done(toJson(loc), "");
                                else cb0.done(l2, e2);
                            });
                        })
                        .addOnFailureListener(e -> { if (done[0]) return; done[0] = true; freshLm(c, cb0); });
                h.postDelayed(() -> { if (done[0]) return; done[0] = true; freshLm(c, cb0); }, 45000);
            } catch (Throwable t) { if (!done[0]) { done[0] = true; freshLm(c, cb0); } }
        });
    }

    /** השיטה הרגילה (בלי שירותי גוגל): אוספים עד 25 שנ' ובוחרים את המיקום הכי מדויק – לא את הראשון שמגיע */
    static void freshLm(Context c, Cb cb0) {
        final Cb cb = (loc, err) -> {
            if (loc != null) { cb0.done(loc, err); return; }
            new Thread(() -> {
                JSONObject wf = byWifi(c);
                if (wf != null && wf.optLong("acc", 99999) <= 500) { cb0.done(wf, "📡 מיקום לפי רשתות WiFi באזור (דיוק ~" + wf.optLong("acc") + " מ׳)"); return; }
                JSONObject ip = byIp();
                if (ip != null) cb0.done(ip, "📶 מיקום משוער לפי האינטרנט" + (ip.optString("city").isEmpty() ? "" : " (" + ip.optString("city") + ")") + " · " + err);
                else cb0.done(loc, err);
            }).start();
        };
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        h.post(() -> {
            if (!allowed(c)) { cb.done(null, "הרשאת מיקום כבויה בנגן"); return; }
            LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) { cb.done(null, "אין שירות מיקום בנגן"); return; }
            if (android.os.Build.VERSION.SDK_INT >= 28 && !lm.isLocationEnabled()) {
                cb.done(last(c), "המיקום כבוי בנגן (צריך להדליק 'מיקום' בהגדרות הנגן)");
                return;
            }
            final boolean[] fin = {false};
            final Location[] best = {null};
            final java.util.List<android.location.LocationListener> ls = new java.util.ArrayList<>();
            Runnable stopAll = () -> { for (android.location.LocationListener x : ls) try { lm.removeUpdates(x); } catch (Exception ignored) {} };
            // אחרי 25 שנ' – מוסרים את הכי טוב שנאסף (אם יש)
            h.postDelayed(() -> {
                if (fin[0] || best[0] == null) return;
                fin[0] = true; stopAll.run();
                cb.done(toJson(best[0]), "");
            }, 25000);
            int used = 0;
            for (String p : lm.getProviders(true)) {
                if (p.equals(LocationManager.PASSIVE_PROVIDER)) continue;
                android.location.LocationListener l = new android.location.LocationListener() {
                    @Override public void onLocationChanged(Location loc) {
                        if (fin[0] || loc == null) return;
                        if (best[0] == null || loc.getAccuracy() < best[0].getAccuracy()) best[0] = loc;
                        if (best[0].getAccuracy() <= 25) { fin[0] = true; stopAll.run(); cb.done(toJson(best[0]), ""); }   // GPS מדויק – מספיק
                    }
                    @Override public void onStatusChanged(String a, int b, android.os.Bundle e) {}
                    @Override public void onProviderEnabled(String a) {}
                    @Override public void onProviderDisabled(String a) {}
                };
                try { lm.requestLocationUpdates(p, 0, 0, l, android.os.Looper.getMainLooper()); ls.add(l); used++; }
                catch (Exception ignored) {}
            }
            if (used == 0) { cb.done(last(c), "אין מקור מיקום זמין בנגן (GPS/רשת)"); return; }
            h.postDelayed(() -> {
                if (fin[0]) return;
                fin[0] = true; stopAll.run();
                JSONObject old = last(c);
                String why = !bgAllowed(c) ? " · חסרה הרשאת 'מיקום – לאפשר כל הזמן' (תפריט הורה בנגן ← 📍)" : "";
                cb.done(old, (old == null ? "הנגן לא הצליח למצוא מיקום (נסה ליד חלון / עם WiFi)" : "מיקום טרי לא נמצא – מוצג המיקום האחרון") + why);
            }, 60000);
        });
    }
}
