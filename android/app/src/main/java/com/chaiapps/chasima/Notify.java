package com.chaiapps.chasima;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** התראות בנגן (הודעה חדשה מאבא). */
final class Notify {
    private Notify() {}

    static final String CH = "chat";

    /** התראה של "הסולם שלי" – לחיצה פותחת את הסולם. */
    static void sulam(Context c, int id, String title, String txt) { sulam(c, id, title, txt, ""); }

    /** ic = תמונה מתוך sulam/ (למשל img/hitbo.png) – מוצגת בהתראה, גדולה כשפותחים אותה */
    static void sulam(Context c, int id, String title, String txt, String ic) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("sulam", "הסולם שלי", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }
        Intent i = new Intent(c, SulamMain.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 2, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "sulam") : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.star_on)
                .setContentTitle(title)
                .setContentText(txt)
                .setStyle(new Notification.BigTextStyle().bigText(txt))
                .setAutoCancel(true)
                .setContentIntent(pi);
        pic(c, b, ic, txt);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        try { nm.notify(id, b.build()); } catch (Exception ignored) {}
    }

    /** תזכורת ליעד – לחיצה פותחת ישר את ברסלב PRO במקום של היום (ואם אין – את הסולם). */
    static void sulamBp(Context c, int id, String title, String txt, String act) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("sulam", "הסולם שלי", NotificationManager.IMPORTANCE_HIGH));
        Intent i = null;
        String pkg = SulamMain.bpPkgOf(c);
        if (!pkg.isEmpty() && act != null && act.matches("[a-z:0-9]+")) {
            i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) i.putExtra("wact", act);
        }
        if (i == null) i = new Intent(c, SulamMain.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "sulam") : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.star_on)
                .setContentTitle(title)
                .setContentText(txt)
                .setStyle(new Notification.BigTextStyle().bigText(txt))
                .setAutoCancel(true)
                .setContentIntent(pi);
        pic(c, b, "img/limud.jpg", txt);   // 📖 נחמן לומד
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        try { nm.notify(id, b.build()); } catch (Exception ignored) {}
    }

    /** תמונה מתוך sulam/ בהתראה – עיגול קטן, וגדולה כשפותחים */
    static void pic(Context c, Notification.Builder b, String ic, String txt) {
        if (ic == null || ic.isEmpty()) return;
        android.graphics.Bitmap bm = null;
        for (String f : new String[]{ic, "img/av_kid.png"}) {
            try (java.io.InputStream in = c.getAssets().open("sulam/" + f)) { bm = android.graphics.BitmapFactory.decodeStream(in); } catch (Exception ignored) {}
            if (bm != null) break;
        }
        if (bm == null) return;
        b.setLargeIcon(bm);
        b.setStyle(new Notification.BigPictureStyle().bigPicture(bm).bigLargeIcon((android.graphics.Bitmap) null).setSummaryText(txt));
    }

    /** יש גרסה חדשה – לחיצה מעדכנת מיד. */
    static void update(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel("upd", "עדכוני גרסה", NotificationManager.IMPORTANCE_HIGH));
        Intent i = new Intent(c, UpdateActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 3, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "upd") : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("🆕 יש גרסה חדשה!")
                .setContentText("לחץ כאן כדי לעדכן עכשיו")
                .setAutoCancel(true)
                .setContentIntent(pi);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        try { nm.notify(1201, b.build()); } catch (Exception ignored) {}
    }

    static void chat(Context c, String txt) { chat(c, false, null, txt); }

    /** quiet = 🌙 הודעה שקטה: ערוץ בלי צליל/רטט/קפיצה – רק מופיעה בשורת ההתראות */
    static void chat(Context c, boolean quiet, String title, String txt) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "הודעות מאבא", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
            NotificationChannel q = new NotificationChannel("chatq", "הודעות שקטות מאבא", NotificationManager.IMPORTANCE_LOW);
            q.setSound(null, null); q.enableVibration(false);
            nm.createNotificationChannel(q);
        }
        Intent i = new Intent(c, SulamMain.class).putExtra("view", "chat").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, quiet ? "chatq" : CH) : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(title != null ? title : quiet ? "🌙 יש לך הודעה מאבא" : "💬 הודעה מאבא")
                .setContentText(txt)
                .setStyle(new Notification.BigTextStyle().bigText(txt))
                .setAutoCancel(true)
                .setContentIntent(pi);
        if (Build.VERSION.SDK_INT < 26) { if (quiet) b.setPriority(Notification.PRIORITY_LOW); else b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL); }
        if (quiet && Build.VERSION.SDK_INT >= 24) b.setOnlyAlertOnce(true);
        try {
            nm.notify(1001, b.build());
        } catch (Exception ignored) {}
    }
}
