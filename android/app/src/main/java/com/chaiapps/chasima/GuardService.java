package com.chaiapps.chasima;

import android.accessibilityservice.AccessibilityService;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Vibrator;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** השומר: רץ כל הזמן ברקע, מקבל פקודות מההורה וחוסם אפליקציות. */
public class GuardService extends AccessibilityService {

    static volatile GuardService instance;

    /** אחרי שינוי מקומי בנגן: לבדוק מחדש מיד ולנסות לשלוח לשרת. */
    static void localChanged() {
        GuardService g = instance;
        if (g == null) return;
        g.main.post(g::recheck);
        try { g.io.execute(() -> Cfg.flushPending(g)); } catch (Exception ignored) {}
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicBoolean stop = new AtomicBoolean(false);
    private ExecutorService io;
    private volatile Set<String> launchable = new HashSet<>();
    private volatile Set<String> exempt = new HashSet<>();
    private volatile String current = "";
    private volatile String currentCls = "";
    private long lastAcct = 0;
    private String acctPkg = "";
    private long lastBlockAt = 0;
    private String lastBlockPkg = "";
    private int settingsTaps = 0;
    private long settingsTapsAt = 0;
    private long lastBeat = 0;
    private volatile Ringtone alarmRt;

    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            main.postDelayed(() -> {
                refreshLists();
                io.execute(() -> Apps.report(GuardService.this));
            }, 1500);
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (stop.get()) return;
            account();
            if (cleanerGuard(current)) { main.postDelayed(this, 6000); return; }
            check(current);
            // גיבוי: מושכים את ההגדרות וההודעות מההורה כל 6 שניות, גם אם ההאזנה החיה נקטעה
            io.execute(() -> pullCfg("d/" + Cfg.deviceId(GuardService.this) + "/cfg"));
            io.execute(GuardService.this::pollChat);
            if (++sulN % 5 == 0) io.execute(GuardService.this::sulamTick);
            if (sulN % 300 == 1) io.execute(GuardService.this::updTick);   // כל ~30 דקות
            maybeAutoUpdate();
            Outbox.flush(GuardService.this, false);
            if (Cfg.setupDone(GuardService.this)) Ptt.start(GuardService.this, Cfg.deviceId(GuardService.this), "k", () -> !Wake.holyNow(GuardService.this));
            Trail.tick(GuardService.this);
            // 📍 מיקום תמיד דולק (אם אבא ביקש) / הדלקה שחיכתה לפתיחת המסך
            try {
                if (!Loc.enabled(GuardService.this) && screenOn() && !locFixing()) {
                    android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
                    boolean unlocked = km == null || !km.isKeyguardLocked();
                    if (unlocked && (locFixPending || Cfg.cfg(GuardService.this).optBoolean("locAlways", false)) && System.currentTimeMillis() - lastLocFix > 60000)
                        fixLocation(locFixPending);
                }
            } catch (Exception ignored) {}
            sessScreen();
            if (chatUnseen > 0 && current.equals(getPackageName()) && currentCls.contains("SulamMain")) { chatUnseen = 0; main.post(GuardService.this::hideChatBubbleSafe); }
            if (System.currentTimeMillis() - lastBeat > 45000 || (!current.equals(beatPkg) && System.currentTimeMillis() - lastBeat > 2500)) beat();
            main.postDelayed(this, 6000);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        stop.set(false);
        io = Executors.newCachedThreadPool();
        refreshLists();

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addDataScheme("package");
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(pkgReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(pkgReceiver, f);
        }

        io.execute(this::syncLoop);
        io.execute(this::chatLoop);
        io.execute(() -> Apps.report(this));
        io.execute(() -> pullCfg("d/" + Cfg.deviceId(this) + "/cfg"));
        main.postDelayed(tick, 3000);
        main.postDelayed(pillTick, 2000);
        beat();
    }

    private void refreshLists() {
        launchable = Apps.launchable(this);
        exempt = Apps.exempt(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e != null && e.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED) { onClick(e); return; }
        if (e != null && e.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            // 📲 קובץ שמתקבל בבלוטות' – מההתראה של "שיתוף Bluetooth"
            try {
                if (e.getPackageName() != null && e.getPackageName().toString().toLowerCase(java.util.Locale.US).contains("bluetooth")) {
                    StringBuilder t = new StringBuilder();
                    for (CharSequence cs : e.getText()) t.append(' ').append(cs);
                    android.os.Parcelable pd = e.getParcelableData();
                    if (pd instanceof android.app.Notification) {
                        android.os.Bundle ex = ((android.app.Notification) pd).extras;
                        if (ex != null) for (String k : new String[]{"android.title", "android.text", "android.bigText", "android.subText"}) { Object v = ex.get(k); if (v != null) t.append(' ').append(v); }
                    }
                    btCheck(t.toString());
                }
            } catch (Exception ignored) {}
            return;
        }
        if (e == null || e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        if (exempt.contains(pkg) && !pkg.equals(getPackageName())) {
            // מקלדת/שורת מצב לא נחשבות "אפליקציה פתוחה", חוץ ממסך הבית
            if (!isHome(pkg)) return;
        }
        maybePrank();
        maybeBug();
        if (pkg.toLowerCase(java.util.Locale.US).contains("bluetooth")) main.postDelayed(() -> { try { btCheck(screenText()); } catch (Exception ignored) {} }, 350);
        boolean changed = !pkg.equals(current);
        // 📖 מאיפה הגיע חלון ההתקנה (ברסלב פרו פותח אותו בעצמו כשהוא מתעדכן)
        if (changed && Rules.isInstaller(pkg) && !Rules.isInstaller(current)) { instFrom = current; instAt = System.currentTimeMillis(); }
        if (changed) sessSwitch(pkg);
        account();
        current = pkg;
        if (pkg.startsWith(BP_PREFIX)) bpAt = System.currentTimeMillis();
        if (launchable.contains(pkg) && !pkg.equals(getPackageName()) && !pkg.equals(Rules.SETTINGS) && !Rules.isInstaller(pkg) && !isHome(pkg)) updSrcAt = System.currentTimeMillis();
        currentCls = e.getClassName() == null ? "" : e.getClassName().toString();
        try { StringBuilder wt = new StringBuilder(); for (CharSequence cs : e.getText()) wt.append(' ').append(cs); lastWinText = wt.toString(); } catch (Exception ignored) { lastWinText = ""; }
        // מסכי בלוטות' בהגדרות – מותרים (מזהים לפי שם המסך או הכותרת)
        if (pkg.equals(Rules.SETTINGS)) {
            StringBuilder t = new StringBuilder(currentCls);
            try { for (CharSequence cs : e.getText()) t.append(' ').append(cs); } catch (Exception ignored) {}
            if (e.getContentDescription() != null) t.append(' ').append(e.getContentDescription());
            // בלוטות': מסך בלוטות' פותח "חלון בלוטות'" של 4 דקות – כל מסכי ההתאמה/החיבור בתוכו מותרים,
            // חוץ מהמסך הראשי של ההגדרות
            long nowBt = System.currentTimeMillis();
            boolean home = Rules.isSettingsHome(currentCls, t.toString());
            if (Rules.isBtScreen(t.toString())) { btUntil = nowBt + 4 * 60000L; currentCls = currentCls + "|bt"; }
            else if (!home && nowBt < btUntil) { btUntil = nowBt + 4 * 60000L; currentCls = currentCls + "|bt"; }
            else if (home) btUntil = 0;
        }
        if (pkg.equals(Rules.SETTINGS)) {
            // 🧱 מסך של חסימה חכמה בהגדרות – חוסמים מיד (לפני שאפשר ללחוץ "הסרת התקנה"), ואז שוב אחרי הטעינה
            if (!uninstAllowed() && Cfg.localSettingsUntil(this) <= System.currentTimeMillis() && !narrowPass(pkg) && screenHas(SELF) && guardedScreen() && !scrPassOk(lastGuardTitle)) {
                guardAlert(lastGuardTitle); blockScr = lastGuardTitle;
                block(Rules.SETTINGS, "🔒 המסך הזה מוגן – רק אבא יכול לפתוח אותו. אבא קיבל הודעה.");
                return;
            }
            main.removeCallbacks(setWatch); main.postDelayed(setWatch, 800);
            // בהגדרות: מחכים רגע שהמסך יטען, ובודקים לפי מה שכתוב בו אם זה מסך בלוטות'
            final String cls0 = currentCls;
            main.postDelayed(() -> {
                if (!Rules.SETTINGS.equals(current)) return;
                int v = btByContent();
                if (v > 0 && !currentCls.endsWith("|bt")) { btUntil = System.currentTimeMillis() + 4 * 60000L; currentCls = cls0 + "|bt"; }
                else if (v < 0 && currentCls.endsWith("|bt")) currentCls = cls0;
                // 📶 מסך בלוטות'/וויפיי אמיתי (לפי התוכן, בלי שום מילה מסוכנת) – לעולם לא נחסם כ"מסך מוגן"
                if (v <= 0 && !narrowPass(Rules.SETTINGS) && guardedScreen()
                        && !scrPassOk(lastGuardTitle)) {
                    if (lastGuardTitle.startsWith("חסימה חכמה") || lastGuardTitle.contains("נגישות") || lastGuardTitle.contains("מנהל")) Trail.start(this, "guard");
                    guardAlert(lastGuardTitle);
                    blockScr = lastGuardTitle;
                    block(Rules.SETTINGS, "🔒 המסך הזה מוגן – רק אבא יכול לפתוח אותו. אבא קיבל הודעה.");
                    return;
                }
                check(Rules.SETTINGS);
            }, 350);
        } else if (Rules.isSettingsSearch(pkg) && Cfg.setupDone(this) && Cfg.localSettingsUntil(this) <= System.currentTimeMillis()) {
            guardAlert("חיפוש בהגדרות");
            block(pkg, "🔒 החיפוש בהגדרות נעול. אבא קיבל הודעה.");
        } else if (Rules.isInstaller(pkg)) {
            // 🧱 מחיקה של חסימה חכמה – בודקים מיד, ושוב כמה פעמים (החלון נטען בהדרגה)
            if (selfUninstallGuard(pkg)) return;
            main.postDelayed(() -> {
                if (!Rules.isInstaller(current) || selfUninstallGuard(current)) return;
                // החלון עוד לא טען את שם האפליקציה? מחכים עוד רגע לפני שמחליטים (עדכונים של ברסלב פרו ושל אפליקציות מותקנות)
                if (narrowPass(current)) return;
                main.postDelayed(() -> { if (Rules.isInstaller(current) && !selfUninstallGuard(current)) check(current); }, 700);
            }, 250);
            main.postDelayed(() -> { if (Rules.isInstaller(current)) selfUninstallGuard(current); }, 900);
        } else {
            check(pkg);
            if (cleanerApp(pkg)) {
                main.postDelayed(() -> { if (pkg.equals(current)) cleanerGuard(pkg); }, 400);
                main.postDelayed(() -> { if (pkg.equals(current)) cleanerGuard(pkg); }, 1500);
            }
        }
        if (changed && System.currentTimeMillis() - lastBeat > 5000) beat();
    }

    // ---------- 🧱 שומר צמוד בזמן שההגדרות פתוחות ----------
    // מעבר בין מסכים בתוך ההגדרות (או חזרה דרך "אפליקציות אחרונות") לא תמיד מודיע – בודקים כל 0.8 שנ'
    private final Runnable setWatch = new Runnable() {
        @Override public void run() {
            if (!Rules.SETTINGS.equals(current) || stop.get()) return;
            try {
                if (!uninstAllowed() && Cfg.localSettingsUntil(GuardService.this) <= System.currentTimeMillis() && !narrowPass(Rules.SETTINGS)
                        && screenHas(SELF) && guardedScreen() && !scrPassOk(lastGuardTitle)) {
                    guardAlert(lastGuardTitle); blockScr = lastGuardTitle;
                    block(Rules.SETTINGS, "🔒 המסך הזה מוגן – רק אבא יכול לפתוח אותו. אבא קיבל הודעה.");
                    return;
                }
            } catch (Exception ignored) {}
            main.postDelayed(this, 800);
        }
    };

    // ---------- 🧱 לחיצה על "הסרת התקנה" / "עצירה בכפייה" / "ניקוי נתונים" כשמדובר בחסימה חכמה ----------
    private static final String[] DANGER_BTN = {"הסרת התקנה", "הסר התקנה", "הסרת ההתקנה", "uninstall", "עצירה בכפייה", "עצור בכפייה",
            "force stop", "השבתה", "השבת", "disable", "ניקוי נתונים", "ניקוי אחסון", "מחיקת נתונים", "נקה נתונים", "clear storage", "clear data",
            "ביטול הפעלה", "deactivate"};

    private void onClick(AccessibilityEvent e) {
        try {
            if (e.getPackageName() == null) return;
            String pkg = e.getPackageName().toString();
            if (!pkg.equals(Rules.SETTINGS) && !Rules.isInstaller(pkg) && !cleanerApp(pkg)) return;
            StringBuilder t = new StringBuilder();
            for (CharSequence cs : e.getText()) t.append(' ').append(cs);
            if (e.getContentDescription() != null) t.append(' ').append(e.getContentDescription());
            String s = t.toString().toLowerCase(java.util.Locale.US);
            boolean danger = false;
            for (String w : DANGER_BTN) if (s.contains(w.toLowerCase(java.util.Locale.US))) { danger = true; break; }
            if (!danger || uninstAllowed()) return;
            if (!screenHas(SELF)) return;
            Trail.start(this, "uninstall");
            uninstAlert(pkg, true);
            performGlobalAction(GLOBAL_ACTION_BACK);
            performGlobalAction(GLOBAL_ACTION_BACK);
            block(pkg, "🧱 אי אפשר למחוק או לעצור את חסימה חכמה. אבא קיבל הודעה.");
        } catch (Exception ignored) {}
    }

    // ---------- 🧱 חומת אש נגד מחיקה של חסימה חכמה ----------
    // מחיקה מותרת רק כשאבא לחץ בנגן (עם הקוד) "🗑️ הסרת ההגנה מהנגן" – לא סתם כי ההגדרות פתוחות.
    private static final String[] CLEAN_WORDS = {"להסיר", "הסרת", "למחוק", "מחיקת", "uninstall", "delete", "remove",
            "לא בשימוש", "unused", "פינוי מקום", "פנה מקום", "free up"};

    private boolean uninstAllowed() {
        return Cfg.p(this).getLong("uninstOk", 0) > System.currentTimeMillis() || !Cfg.paired(this);
    }

    /** חלון ההסרה של אנדרואיד מציג את חסימה חכמה → חוסמים. true = נחסם */
    private boolean selfUninstallGuard(String pkg) {
        if (uninstAllowed()) return false;
        if (!screenHas(SELF)) return false;
        boolean strong = currentCls.toLowerCase(java.util.Locale.US).contains("uninstall");
        if (!(strong || screenHas(UNINST))) return false;
        Trail.start(this, "uninstall");
        uninstAlert(pkg, strong);
        performGlobalAction(GLOBAL_ACTION_BACK);
        block(pkg, "🧱 אי אפשר למחוק את חסימה חכמה. אבא קיבל הודעה.");
        return true;
    }

    /** מנהלי קבצים / "פינוי מקום" / חנות – מוחקים אפליקציות בלי חלון ההסרה הרגיל. אם מופיעה שם חסימה חכמה ליד מחיקה → חוסמים */
    private boolean cleanerApp(String pkg) {
        String p = pkg.toLowerCase(java.util.Locale.US);
        return p.contains("files") || p.contains("clean") || p.contains("storage") || p.contains("booster") || p.contains("filemanager")
                || p.contains("file.manager") || p.contains("explorer") || p.equals("com.android.vending") || p.contains("nbu")
                || p.contains("deviceoptim") || p.contains("smartmanager") || p.contains("phonemanager") || p.contains("securitycenter");
    }

    private boolean cleanerGuard(String pkg) {
        if (pkg == null || pkg.equals(getPackageName()) || uninstAllowed()) return false;
        if (!cleanerApp(pkg) && !pkg.equals(Rules.SETTINGS)) return false;
        if (pkg.equals(Rules.SETTINGS)) {
            // בזמן ההגדרה הראשונה, ובמסך הפעלת "מנהל מכשיר" (שכתוב בו "מחיקת נתונים") – לא חוסמים
            if (!Cfg.setupDone(this)) return false;
            String c = currentCls.toLowerCase(java.util.Locale.US);
            if (c.contains("deviceadminadd") || c.contains("deviceadmin")) return false;
        }
        if (!screenHas(SELF) || !screenHas(CLEAN_WORDS)) return false;
        uninstAlert(pkg, false);   // רק "היה במסך מסוכן" – חוסמים את המסך, בלי עונש ובלי מתיחה
        block(pkg, "🧱 אי אפשר למחוק או לנקות את חסימה חכמה. אבא קיבל הודעה.");
        return true;
    }

    private long uninstAlertAt = 0;
    /** strong = ניסיון מחיקה ודאי (חלון ההסרה של אנדרואיד / לחיצה על "הסרת התקנה" בדף של חסימה חכמה).
     *  לא ודאי (רק היה במסך שמופיעים בו חסימה חכמה ומילים של מחיקה) = חוסמים את המסך בלבד, בלי עונש ובלי מתיחה. */
    private void uninstAlert(String pkg, boolean strong) {
        long now = System.currentTimeMillis();
        if (now - uninstAlertAt < 60000) return;
        uninstAlertAt = now;
        final String w = Apps.label(this, pkg) + " · " + currentCls.replaceAll(".*\\.", "");
        if (!strong) { Outbox.event(this, "uninstall|" + w + "|soft"); return; }
        // 😤 עונש: הנגן נחסם לשעה (נשמר בנגן – עובד גם בלי אינטרנט)
        boolean pun = Cfg.cfg(this).optBoolean("punish", true);
        boolean prk = Cfg.cfg(this).optBoolean("punishPrank", true);   // 😱 מתיחת "הנגן נמחק" על ניסיון מחיקה
        if (pun) Cfg.p(this).edit().putLong("punishUntil", now + 60 * 60000L).apply();
        if (prk) {
            Cfg.p(this).edit().putBoolean("prankPend", true).apply();
            main.postDelayed(this::maybePrank, 900);
        } else if (pun) main.postDelayed(this::showLost, 900);
        // 📮 ההודעה לאבא נשמרת בתיבת היציאה – נשלחת מיד, או ברגע שהנגן מתחבר לאינטרנט
        Outbox.event(this, "uninstall|" + w + (pun ? "|p" : ""));
        if (pun) io.execute(() -> { try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", "{\"punUntil\":" + (now + 60 * 60000L) + "}"); } catch (Exception ignored) {} });
    }

    /** 😱 מתיחה חד-פעמית – מופיעה ברגע שנחמן משתמש בנגן (מסך דולק ולא נעול) */
    private void maybePrank() {
        try {
            android.content.SharedPreferences sp = Cfg.p(this);
            // אחרי עדכון של הנגן – זוכרים מתי (כדי שהמתיחה תתחיל ישר, בלי שוב "עדכן מהר")
            if (sp.getInt("lastVc", 0) != BuildConfig.VERSION_CODE) {
                if (sp.getInt("lastVc", 0) != 0) sp.edit().putLong("updatedAt", System.currentTimeMillis()).apply();
                sp.edit().putInt("lastVc", BuildConfig.VERSION_CODE).apply();
            }
            boolean justUpd = System.currentTimeMillis() - sp.getLong("updatedAt", 0) < 15 * 60000L;
            boolean pend = sp.getBoolean("prankPend", false), upd = sp.getBoolean("prankUpdPend", false), after = sp.getBoolean("prankAfterUpd", false);
            // 🔁 המתיחה נקטעה באמצע (כיבה את הנגן / יצא) – מתחילה שוב
            if (sp.getBoolean("prankActive", false) && !PrankActivity.running) {
                // בטיחות: לא יותר מ-3 פעמים ולא אחרי חצי שעה – שלא ייתקע בלולאה
                if (sp.getInt("prankRuns", 0) < 3 && System.currentTimeMillis() - sp.getLong("prankStart", 0) < 30 * 60000L) pend = true;
                else sp.edit().putBoolean("prankActive", false).apply();
            }
            if (PrankActivity.running) return;
            if (!pend && !upd && !(after && justUpd)) return;
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (pm == null || !pm.isInteractive() || (km != null && km.isKeyguardLocked())) return;
            if (upd && !justUpd) {
                // 😱 שלב א': "עדכן את הנגן מהר לפני שיימחק!"
                sp.edit().putBoolean("prankUpdPend", false).putBoolean("prankPend", false).putBoolean("prankAfterUpd", true).apply();
                startActivity(new Intent(this, ScareUpdActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            } else {
                sp.edit().putBoolean("prankPend", false).putBoolean("prankUpdPend", false).putBoolean("prankAfterUpd", false).apply();
                startActivity(new Intent(this, PrankActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            }
            final long t = System.currentTimeMillis();
            io.execute(() -> { try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", "{\"prankAt\":" + t + "}"); } catch (Exception ignored) {} });
        } catch (Exception ignored) {}
    }

    /** 🌀 מתיחת הבאג: מחכה עד שהילד משתמש בנגן (עד 3 שעות מהלחיצה של אבא) */
    private void maybeBug() {
        try {
            android.content.SharedPreferences sp = Cfg.p(this);
            long now = System.currentTimeMillis(), pend = sp.getLong("bugPend", 0), talk = sp.getLong("bugTalk", 0);
            if (pend != 0 && now - pend > 3 * 3600000L) { sp.edit().putLong("bugPend", 0).apply(); pend = 0; }
            if (talk != 0 && now - talk > 10 * 60000L) { sp.edit().putLong("bugTalk", 0).apply(); talk = 0; }
            boolean free = Cfg.setupDone(this) && Bug.awake(this) && !Bug.running() && !PrankActivity.running && !Bug.inCall(this)
                    && !punished(this) && !Pin.locked(this) && !Rules.isPhone(current);
            JSONObject lost = Cfg.cfg(this).optJSONObject("lost");
            if (!free || (lost != null && lost.optBoolean("on", false))) return;
            if (talk != 0) { Bug.talk(this); return; }
            if (pend != 0) {
                sp.edit().putLong("bugPend", 0).apply();
                java.util.List<String> games = new java.util.ArrayList<>();
                for (String p : launchable) if (games.size() < 5 && !p.equals(getPackageName()) && Apps.isGame(this, p)
                        && Rules.check(this, p, "", launchable, exempt) == null) games.add(p);
                java.util.Collections.shuffle(games);
                Bug.go(this, games);
                return;
            }
            // 🎤 אחרי עדכון: אם המיקרופון לא מאושר – מסך אחד עם כפתור "אשר" (פעם אחת לכל גרסה)
            if (sp.getInt("micAskVc", 0) != BuildConfig.VERSION_CODE
                    && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                sp.edit().putInt("micAskVc", BuildConfig.VERSION_CODE).apply();
                startActivity(new Intent(this, MicActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        } catch (Exception ignored) {}
    }

    static boolean punished(android.content.Context c) {
        return Cfg.p(c).getLong("punishUntil", 0) > System.currentTimeMillis();
    }

    // ---------- 📖 ברסלב פרו: התקנה ועדכון תמיד מותרים ----------
    static final String BP_PREFIX = "com.chaiproductions.breslovpro";
    private static final String[] BP_WORDS = {"ברסלב", "breslov", "Breslov", "BRESLOV"};
    private long bpAt = 0;

    /**
     * מותר: חלון ההתקנה/העדכון של ברסלב פרו (שמו כתוב בחלון), ומסך "התקנת אפליקציות לא מוכרות"
     * של ברסלב פרו כשהגיעו אליו ישר מברסלב פרו (תוך 3 דקות). אף פעם לא כשמדובר בחסימה חכמה.
     */
    private String instFrom = "";
    private long instAt = 0;

    private boolean bpInstallOk(String pkg) {
        // חלון ההתקנה, או דף ברסלב פרו בחנות Play (רק הדף שלו – לא כל החנות)
        boolean inst = Rules.isInstaller(pkg) || pkg.equals("com.android.vending");
        boolean set = pkg.equals(Rules.SETTINGS);
        if (!inst && !set) return false;
        // 📖 חלון ההתקנה נפתח ישר מתוך ברסלב פרו (העדכון שלו) – מותר, גם לפני שהשם שלו נטען בחלון
        if (inst && Rules.isInstaller(pkg) && instFrom.startsWith(BP_PREFIX) && System.currentTimeMillis() - instAt < 10 * 60000L)
            return !screenHas(SELF) && !screenHas(UNINST);
        if (set && System.currentTimeMillis() - bpAt > 3 * 60000L) return false;
        if (set) {
            String c = currentCls.toLowerCase(java.util.Locale.US);
            String t = (lastWinText + " " + c).toLowerCase(java.util.Locale.US);
            if (!(c.contains("externalsource") || c.contains("unknown") || c.contains("appinfo") || t.contains("לא מוכרות") || t.contains("unknown") || t.contains("ממקור זה")))
                return false;
        }
        if (!screenHas(BP_WORDS) || screenHas(SELF) || screenHas(UNINST)) return false;
        return true;
    }

    // ---------- 🔄 עדכונים של אפליקציות שכבר מותקנות: תמיד מותרים ----------
    // כל אפליקציה בנגן כבר עברה את האישור של אבא, לכן עדכון שלה מותר. התקנה של אפליקציה חדשה נשארת חסומה.
    private static final String[] UPD_WORDS = {"לעדכן", "עדכון", "מעדכן", "עודכנה", "update", "Update", "UPDATE"};
    private static final String[] NEW_WORDS = {"להתקין את האפליקציה", "להתקין אפליקציה", "install this app", "Install this app"};
    private long updSrcAt = 0, updPass = 0;

    private boolean updOk(String pkg) {
        long now = System.currentTimeMillis();
        if (screenHas(SELF) || screenHas(UNINST)) return false;
        if (Rules.isInstaller(pkg)) {
            if (screenHas(UPD_WORDS)) { updPass = now + 3 * 60000L; return true; }
            // אחרי אישור העדכון: מסכי ההתקדמות והסיום של אותו עדכון (לא שאלה על התקנה חדשה)
            return now < updPass && !screenHas(NEW_WORDS);
        }
        if (pkg.equals(Rules.SETTINGS)) {
            // "התקנה ממקור זה" – רק כשהגיעו אליו ישר מאפליקציה מותקנת (תוך 3 דק'). זה לבד לא מאפשר התקנה חדשה.
            if (now - updSrcAt > 3 * 60000L) return false;
            String c = currentCls.toLowerCase(java.util.Locale.US);
            String t = (lastWinText + " " + c).toLowerCase(java.util.Locale.US);
            return c.contains("externalsource") || t.contains("לא מוכרות") || t.contains("ממקור זה") || t.contains("unknown");
        }
        return false;
    }

    private JSONObject dnsState() { return Dns.state(this); }

    /** 📲 אחרי שנחמן לחץ "התקן" על קובץ מאבא (15 דק'): רק חלון ההתקנה ומסך "התקנה ממקור זה" */
    /** 🔄 עדכון של חסימה חכמה עצמה: רק חלון ההתקנה שלה ומסך "התקנה ממקור זה" – לא שאר ההגדרות */
    private boolean selfUpdOk(String pkg) {
        if (System.currentTimeMillis() > Updater.selfPassUntil) return false;
        if (Rules.isInstaller(pkg)) return screenHas(SELF) && !screenHas(UNINST);
        if (!pkg.equals(Rules.SETTINGS)) return false;
        String c = currentCls.toLowerCase(java.util.Locale.US);
        String t = (lastWinText + " " + c).toLowerCase(java.util.Locale.US);
        boolean unk = c.contains("externalsource") || t.contains("לא מוכרות") || t.contains("unknown") || t.contains("ממקור זה");
        return unk && !screenHas(UNINST);
    }

    /** מעברים צרים שמותרים (עדכון ברסלב פרו / קובץ מאבא / עדכון אפליקציה / עדכון חסימה חכמה) */
    private boolean narrowPass(String pkg) {
        return bpInstallOk(pkg) || dadApkOk(pkg) || updOk(pkg) || selfUpdOk(pkg) || dadLinkOk(pkg);
    }

    /** 🔗 אבא שלח בצ'אט קישור לאפליקציה בחנות Play – החנות וחלון ההתקנה פתוחים ל-15 דק' (לא בשביל חסימה חכמה). */
    static volatile long dadPlayUntil = 0;
    private boolean dadLinkOk(String pkg) {
        if (System.currentTimeMillis() > dadPlayUntil) return false;
        if (!(pkg.equals("com.android.vending") || Rules.isInstaller(pkg))) return false;
        return !screenHas(SELF) && !screenHas(UNINST);
    }

    private boolean dadApkOk(String pkg) {
        if (System.currentTimeMillis() > DadApk.passUntil) return false;
        if (Rules.isInstaller(pkg)) return !screenHas(UNINST);
        if (!pkg.equals(Rules.SETTINGS)) return false;
        String c = currentCls.toLowerCase(java.util.Locale.US);
        String t = (lastWinText + " " + c).toLowerCase(java.util.Locale.US);
        boolean unk = c.contains("externalsource") || t.contains("לא מוכרות") || t.contains("unknown") || t.contains("ממקור זה");
        return unk && !screenHas(UNINST);
    }

    // ---------- ⚙️ פתיחת מסך הגדרות אחד בלבד (אבא אישר בקשה) ----------
    private String blockScr = "";

    /** מפתח קבוע למסך (לפי הכותרת שלו) – אותו מפתח בנגן ובאפליקציית ההורים */
    static String scrKey(String title) {
        String t = title == null ? "" : title.trim().toLowerCase(java.util.Locale.US).replaceAll("[.#$\\[\\]/\\s]+", "_");
        return t.length() > 60 ? t.substring(0, 60) : t;
    }

    private boolean anyScrPass() {
        JSONObject p = Cfg.cfg(this).optJSONObject("scrPass");
        if (p == null) return false;
        long now = System.currentTimeMillis();
        java.util.Iterator<String> it = p.keys();
        while (it.hasNext()) if (p.optLong(it.next(), 0) > now) return true;
        return false;
    }

    private boolean scrPassOk(String title) {
        String k = scrKey(title);
        if (k.isEmpty()) return false;
        JSONObject p = Cfg.cfg(this).optJSONObject("scrPass");
        return p != null && p.optLong(k, 0) > System.currentTimeMillis();
    }

    private static final String[] SELF = {"חסימה חכמה", "com.chaiapps.chasima", "חסימה חכמה – שומר"};
    private static final String[] UNINST = {"להסיר", "הסרת ההתקנה", "הסרת התקנה", "למחוק", "uninstall"};
    // כותרות של מסכים מסוכנים (נבדקת רק הכותרת של המסך – לא כל מה שכתוב בו, כדי לא לחסום את הדף הראשי)
    private static final String[] GUARDED_TITLES = {"נגישות", "accessibility", "מנהל מכשיר", "מנהלי מכשיר", "ניהול המכשיר",
            "device admin", "איפוס", "reset", "אפשרויות מפתח", "אפשרויות למפתחים", "developer", "משתמשים", "users",
            "multiple users", "תאריך ושעה", "date & time", "date and time", "מצב בטוח", "safe mode", "גישה מיוחדת", "special app access",
            "מנהל ההרשאות", "permission manager", "התקנת אפליקציות לא מוכרות", "install unknown apps",
            "dns פרטי", "private dns"};   // 🛡️ חוסם הפרסומות
    private String lastWinText = "", lastGuardTitle = "";
    private long lastGuardAlert = 0;

    private boolean smartSettings() { return Cfg.cfg(this).optBoolean("smartSettings", false); }

    /**
     * 🔓 הגדרות חכמות: ההגדרות פתוחות לנחמן, אבל מסכים שבהם אפשר לכבות/למחוק את ההגנה – נעולים.
     * גם כשאבא אישר הגדרות מרחוק. כשאבא פתח בעצמו בנגן עם הקוד – הכל פתוח.
     */
    private boolean guardedScreen() {
        lastGuardTitle = "";
        if (locFixing()) return false;
        if (!Cfg.setupDone(this)) return false;
        if (Cfg.localSettingsUntil(this) > System.currentTimeMillis()) return false;
        String c = currentCls.toLowerCase(java.util.Locale.US);
        if (c.contains("search")) { lastGuardTitle = "חיפוש בהגדרות"; return true; }
        if (c.contains("deviceadmin") || c.contains("accessibility") || c.contains("resetdashboard") || c.contains("development")
                || c.contains("datetime") || c.contains("usersettings")) { lastGuardTitle = currentCls.replaceAll(".*\\.", ""); return true; }
        if (screenHas(SELF)) { lastGuardTitle = "חסימה חכמה (במסך אפליקציות/הרשאות)"; return true; }
        String t = (screenTitle() + " | " + lastWinText).toLowerCase(java.util.Locale.US);
        for (String w : GUARDED_TITLES) if (t.contains(w.toLowerCase(java.util.Locale.US))) { lastGuardTitle = w; return true; }
        return false;
    }

    /** הכותרת של מסך ההגדרות (שורת הכותרת למעלה) */
    private String screenTitle() {
        android.view.accessibility.AccessibilityNodeInfo root;
        try { root = getRootInActiveWindow(); } catch (Exception e) { return ""; }
        if (root == null) return "";
        java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        java.util.ArrayDeque<Boolean> inBar = new java.util.ArrayDeque<>();
        q.add(root); inBar.add(false);
        int n = 0;
        while (!q.isEmpty() && n < 300) {
            android.view.accessibility.AccessibilityNodeInfo x = q.poll();
            boolean bar = inBar.poll();
            n++;
            if (x == null) continue;
            String id = x.getViewIdResourceName() == null ? "" : x.getViewIdResourceName().toLowerCase(java.util.Locale.US);
            boolean b2 = bar || id.contains("toolbar") || id.contains("action_bar") || id.contains("app_bar") || id.contains("collapsing");
            if (b2 && x.getText() != null && x.getText().length() > 0) return x.getText().toString();
            for (int i = 0; i < x.getChildCount(); i++) { try { q.add(x.getChild(i)); inBar.add(b2); } catch (Exception ignored) {} }
        }
        return "";
    }

    /** 🚨 התראה לאבא: נחמן ניסה להיכנס למסך מוגן */
    private void guardAlert(String what) {
        long now = System.currentTimeMillis();
        if (now - lastGuardAlert < 90000) return;
        lastGuardAlert = now;
        final String msg = "⚠️ " + Cfg.kid(this) + " ניסה להיכנס להגדרות מוגנות: " + what + " · "
                + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date(now));
        io.execute(() -> { try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("alert", msg).toString()); } catch (Exception ignored) {} });
    }

    // ---------- 📲 קבצים שמתקבלים בבלוטות' ----------
    private static final java.util.regex.Pattern BT_FILE = java.util.regex.Pattern.compile(
            "([^\\s/\\\\:\"'״׳]{1,120}\\.(mp4|mkv|avi|mov|3gp|webm|m4v|wmv|flv|mpg|mpeg|ts|vob|mp3|m4a|wav|ogg|aac|flac|amr|opus|apk|xapk|jpg|jpeg|png|gif|webp|pdf|zip|rar|7z|doc|docx|txt))\\b",
            java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final java.util.regex.Pattern BT_SIZE = java.util.regex.Pattern.compile(
            "(\\d+(?:[.,]\\d+)?)\\s*(GB|MB|KB|ג'?יגה|גיגה|מגה|קילו|ג\"ב|מ\"ב|ק\"ב|ג״ב|מ״ב|ק״ב)", java.util.regex.Pattern.CASE_INSENSITIVE);
    private static final String[] BT_VIDEO = {"mp4", "mkv", "avi", "mov", "3gp", "webm", "m4v", "wmv", "flv", "mpg", "mpeg", "ts", "vob"};
    private final java.util.LinkedHashMap<String, Long> btSeen = new java.util.LinkedHashMap<>();

    private void btCheck(String t) {
        if (t == null || t.isEmpty()) return;
        java.util.regex.Matcher fm = BT_FILE.matcher(t);
        String name = fm.find() ? fm.group(1) : "";
        String ext = name.isEmpty() ? "" : name.substring(name.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.US);
        double mb = -1; String szTxt = "";
        java.util.regex.Matcher sm = BT_SIZE.matcher(t);
        if (sm.find()) {
            try {
                double v = Double.parseDouble(sm.group(1).replace(',', '.'));
                String u = sm.group(2).toLowerCase(java.util.Locale.US);
                mb = u.startsWith("g") || u.startsWith("ג") ? v * 1024 : u.startsWith("k") || u.startsWith("ק") ? v / 1024 : v;
                szTxt = sm.group(0);
            } catch (Exception ignored) {}
        }
        if (name.isEmpty() && mb < 0) return;
        String key = name.isEmpty() ? szTxt : name;
        long now = System.currentTimeMillis();
        Long prev = btSeen.get(key);
        if (prev != null && now - prev < 30 * 60000L) return;          // כבר טופל (ההתראה מתעדכנת תוך כדי ההעברה)
        btSeen.put(key, now);
        if (btSeen.size() > 40) { java.util.Iterator<String> it = btSeen.keySet().iterator(); it.next(); it.remove(); }
        boolean video = false;
        for (String v : BT_VIDEO) if (v.equals(ext)) { video = true; break; }
        boolean apk = ext.equals("apk") || ext.equals("xapk");
        boolean big = !apk && mb >= 100;                               // קובץ גדול (לא תוכנה) – כנראה סרט/פרק
        final String nm = name, sz = szTxt;
        final boolean warn = video || big;
        // 📮 לאבא: כל קובץ נרשם ביומן; סרטון/קובץ גדול – גם התראה מיידית
        io.execute(() -> {
            try {
                JSONObject o = new JSONObject().put("n", nm).put("sz", sz).put("t", now).put("w", warn);
                Fb.post("d/" + Cfg.deviceId(this) + "/btlog", o.toString());
            } catch (Exception ignored) {}
        });
        if (!warn) return;
        Outbox.event(this, "bt|" + (nm.isEmpty() ? "קובץ" : nm) + "|" + sz);
        main.post(() -> {
            try {
                startActivity(new Intent(this, BannerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("txt", "" + Cfg.kid(this) + " הצדיק, אתה בטוח שבא לך להיחשף לשטויות של העולם הזה?\nעדיף לדבר עם אבא לפני כן.\nאוהב אותך! ❤️"));
            } catch (Exception ignored) {}
        });
    }

    private String screenText() {
        android.view.accessibility.AccessibilityNodeInfo root;
        try { root = getRootInActiveWindow(); } catch (Exception e) { return ""; }
        if (root == null) return "";
        StringBuilder sb = new StringBuilder();
        java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root);
        int n = 0;
        while (!q.isEmpty() && n < 400) {
            android.view.accessibility.AccessibilityNodeInfo x = q.poll();
            n++;
            if (x == null) continue;
            if (x.getText() != null) sb.append(' ').append(x.getText());
            for (int i = 0; i < x.getChildCount(); i++) { try { q.add(x.getChild(i)); } catch (Exception ignored) {} }
        }
        return sb.toString();
    }

    private boolean screenHas(String[] words) {
        android.view.accessibility.AccessibilityNodeInfo root;
        try { root = getRootInActiveWindow(); } catch (Exception e) { return false; }
        if (root == null) return false;
        StringBuilder sb = new StringBuilder();
        java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root);
        int n = 0;
        while (!q.isEmpty() && n < 500) {
            android.view.accessibility.AccessibilityNodeInfo x = q.poll();
            n++;
            if (x == null) continue;
            if (x.getText() != null) sb.append(' ').append(x.getText());
            if (x.getContentDescription() != null) sb.append(' ').append(x.getContentDescription());
            for (int i = 0; i < x.getChildCount(); i++) { try { q.add(x.getChild(i)); } catch (Exception ignored) {} }
        }
        String t = sb.toString().toLowerCase(java.util.Locale.US);
        for (String w : words) if (t.contains(w.toLowerCase(java.util.Locale.US))) return true;
        return false;
    }

    /** 1 = מסך בלוטות' בטוח, -1 = מסך מסוכן (נגישות/אפליקציות/מנהל מכשיר...), 0 = לא ידוע. */
    private int btByContent() {
        android.view.accessibility.AccessibilityNodeInfo root;
        try { root = getRootInActiveWindow(); } catch (Exception e) { return 0; }
        if (root == null) return 0;
        StringBuilder sb = new StringBuilder();
        java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root);
        int n = 0;
        while (!q.isEmpty() && n < 500) {
            android.view.accessibility.AccessibilityNodeInfo x = q.poll();
            n++;
            if (x == null) continue;
            if (x.getText() != null) sb.append(' ').append(x.getText());
            if (x.getContentDescription() != null) sb.append(' ').append(x.getContentDescription());
            for (int i = 0; i < x.getChildCount(); i++) { try { q.add(x.getChild(i)); } catch (Exception ignored) {} }
        }
        String t = sb.toString().toLowerCase(java.util.Locale.US);
        String[] danger = {"נגישות", "accessibility", "אפליקציות", "apps", "מנהל", "admin", "אבטחה", "security",
                "פרטיות", "privacy", "מערכת", "system", "איפוס", "reset", "משתמש", "user", "חסימה חכמה", "מפתח", "developer",
                "סוללה", "battery", "אחסון", "storage", "הרשאות", "permission", "חשבונות", "accounts", "google",
                "dns", "vpn"};
        for (String d : danger) if (t.contains(d)) return -1;
        return Rules.isBtScreen(t) ? 1 : 0;
    }

    private boolean isHome(String pkg) {
        return !pkg.equals("com.android.systemui") && !pkg.equals("android") && launchableHome(pkg);
    }

    private boolean launchableHome(String pkg) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        home.setPackage(pkg);
        return !getPackageManager().queryIntentActivities(home, 0).isEmpty();
    }

    void recheck() {
        main.post(() -> check(current));
    }

    /** ספירת זמן מסך: כמה שניות האפליקציה הנוכחית הייתה פתוחה (רק כשהמסך דולק). */
    private void account() {
        long now = System.currentTimeMillis();
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        boolean on = pm != null && pm.isInteractive();
        if (lastAcct > 0 && on && Rules.counts(this, acctPkg, launchable)) {
            long sec = (now - lastAcct) / 1000;
            if (sec > 0 && sec <= 120) Cfg.addUsed(this, (int) sec);
        }
        // 🎮 זמן משחקים (נפרד) + אזהרה 5 דקות לפני הסוף
        if (lastAcct > 0 && on && acctPkg != null && !acctPkg.isEmpty() && launchable.contains(acctPkg) && Apps.isGame(this, acctPkg)) {
            long sec = (now - lastAcct) / 1000;
            if (sec > 0 && sec <= 120) {
                int before = Cfg.gameSec(this);
                Cfg.addGame(this, (int) sec);
                int gm = Cfg.gameAllowedMin(Cfg.cfg(this));
                if (gm > 5 && before < (gm - 5) * 60 && Cfg.gameSec(this) >= (gm - 5) * 60)
                    Notify.sulam(this, 1201, "🎮 נשארו 5 דקות משחק", "עוד 5 דקות נגמר זמן המשחקים להיום – תסיים בנחת 😊");
            }
        }
        lastAcct = now;
        acctPkg = on ? current : "";
    }

    private long lastPinLockAt = 0;

    private void check(String pkg) {
        if (locFixing() && (pkg.equals(Rules.SETTINGS) || pkg.contains("gms") || pkg.contains("google"))) return;   // השומר מדליק מיקום
        // 💬 הצ'אט עם אבא תמיד פתוח – גם בנעילה (הסולם נפתח אז במצב "רק צ'אט")
        boolean chat = pkg.equals(getPackageName()) && (currentCls.contains("SulamMain") || currentCls.contains("ChatActivity"));
        if (Pin.locked(this) && !chat && !Rules.isPhone(pkg) && !currentCls.contains("PinLockActivity")) {
            long now = System.currentTimeMillis();
            if (now - lastPinLockAt > 1500) {
                lastPinLockAt = now;
                performGlobalAction(GLOBAL_ACTION_HOME);
                main.postDelayed(() -> Pin.show(this), 120);
            }
            return;
        }
        if (bpInstallOk(pkg)) return;   // 📖 התקנה/עדכון של ברסלב פרו – חופשי
        if (dadApkOk(pkg)) return;      // 📲 קובץ התקנה שאבא שלח בצ'אט
        if (dadLinkOk(pkg)) return;     // 🔗 קישור לחנות Play שאבא שלח בצ'אט
        if (selfUpdOk(pkg)) return;     // 🔄 עדכון של חסימה חכמה עצמה
        if (updOk(pkg)) return;         // 🔄 עדכון של אפליקציה שכבר מותקנת
        if (Cfg.setupDone(this)) {
            JSONObject lost = Cfg.cfg(this).optJSONObject("lost");
            if (lost != null && lost.optBoolean("on", false)) {
                if (!Trail.on(this)) Trail.start(this, "lost");
                if (chat) return;
                showLost();
                return;
            }
            if (punished(this)) {   // 😤 עונש על ניסיון מחיקה
                if (chat || PrankActivity.running || pkg.startsWith(BP_PREFIX)) return;   // 📖 ברסלב PRO והסולם תמיד פתוחים
                showLost();
                return;
            }
        }
        String reason = Rules.check(this, pkg, pkg.equals(current) ? currentCls : "", launchable, exempt);
        if (reason == null) return;
        if (pkg.equals(Rules.SETTINGS) && pkg.equals(current)) {
            // ⚙️ ההגדרות נעולות – אולי אבא פתח בדיוק את המסך הזה
            String st = screenTitle();
            if (!st.isEmpty() && scrPassOk(st)) return;
            // כשאבא פתח מסך מסוים – אפשר להגיע אליו דרך מסכים רגילים, אבל לא לשום מסך מוגן אחר
            if (anyScrPass() && !guardedScreen()) return;
            blockScr = st;
        }
        block(pkg, reason);
    }

    private void block(String pkg, String reason) {
        long now = System.currentTimeMillis();
        // מניעת כפילות רק כשמסך החסימה עדיין למעלה – אם חזרו לאפליקציה (למשל דרך "אחרונות") חוסמים שוב מיד
        if (pkg.equals(lastBlockPkg) && now - lastBlockAt < 1200 && !pkg.equals(current)) return;
        if (pkg.equals(lastBlockPkg) && now - lastBlockAt < 300) return;
        lastBlockPkg = pkg;
        lastBlockAt = now;
        final String bn = Apps.label(this, pkg), br = reason;
        io.execute(() -> {
            try {
                JSONObject bl = new JSONObject().put("n", bn).put("why", br)
                        .put("t", new JSONObject().put(".sv", "timestamp"));
                Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("blk", bl).toString());
            } catch (Exception ignored) {}
        });
        if (pkg.equals(Rules.SETTINGS)) {
            // סוגרים את המסכים הפנימיים של ההגדרות, כדי שחזרה דרך "אחרונות" לא תחזיר למסך המוגן
            performGlobalAction(GLOBAL_ACTION_BACK);
            performGlobalAction(GLOBAL_ACTION_BACK);
        }
        performGlobalAction(GLOBAL_ACTION_HOME);
        final String scr = pkg.equals(Rules.SETTINGS) ? blockScr : "";
        blockScr = "";
        Intent i = new Intent(this, BlockActivity.class)
                .putExtra("scr", scr == null ? "" : scr)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra("pkg", pkg)
                .putExtra("name", Apps.label(this, pkg))
                .putExtra("reason", reason);
        main.postDelayed(() -> startActivity(i), 150);
    }

    private long lastLostAt = 0;

    private void showLost() {
        long now = System.currentTimeMillis();
        if (now - lastLostAt < 1500) return;
        lastLostAt = now;
        performGlobalAction(GLOBAL_ACTION_HOME);
        main.postDelayed(() -> startActivity(new Intent(this, LostActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)), 120);
    }

    /** פקודה חדשה מההורה? נשמר בזיכרון קבוע, כך שלא תלוי בשעון של הנגן ולא חוזר אחרי הפעלה מחדש. */
    private boolean fresh(String name, long v) {
        if (v <= 0) return false;
        android.content.SharedPreferences sp = Cfg.p(this);
        String k = "cmd_" + name;
        if (v <= sp.getLong(k, 0)) return false;
        sp.edit().putLong(k, v).apply();
        return true;
    }

    /** בהפעלה הראשונה של הגרסה: מסמנים פקודות ישנות כ"טופלו" כדי שלא יקפצו שוב. */
    private void initCmds() {
        android.content.SharedPreferences sp = Cfg.p(this);
        if (sp.getBoolean("cmdInit", false)) return;
        JSONObject cfg = Cfg.cfg(this);
        JSONObject b = cfg.optJSONObject("banner");
        sp.edit().putLong("cmd_alarm", cfg.optLong("alarm", 0))
                .putLong("cmd_photo", cfg.optLong("photoReq", 0))
                .putLong("cmd_banner", b == null ? 0 : b.optLong("t", 0))
                .putLong("cmd_upd", cfg.optLong("updateReq", 0))
                .putLong("cmd_loc", cfg.optLong("locateReq", 0))
                .putBoolean("cmdInit", true).apply();
    }

    /** פקודות מיידיות מההורה: אזעקה, צילום, איתור, הודעה, עדכון. */
    private void handleCmds() {
        initCmds();
        JSONObject cfg = Cfg.cfg(this);
        long a = cfg.optLong("alarm", 0);
        if (fresh("alarm", a)) main.post(this::startAlarm);
        else if (a == 0 && ((alarmMp != null) || (alarmRt != null && alarmRt.isPlaying()))) main.post(this::stopAlarm);
        if (fresh("pinUnlock", cfg.optLong("pinUnlock", 0))) {
            Pin.unlock(this);
            try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", "{\"pinLock\":0,\"alert\":\"\"}"); } catch (Exception ignored) {}
        }
        if (fresh("prank2", cfg.optLong("prank2", 0))) { Cfg.p(this).edit().putBoolean("prankPend", true).apply(); main.post(this::maybePrank); }
        if (fresh("prankUpd", cfg.optLong("prankUpd", 0))) { Cfg.p(this).edit().putBoolean("prankUpdPend", true).apply(); main.post(this::maybePrank); }
        if (fresh("bug", cfg.optLong("bug", 0))) { Cfg.p(this).edit().putLong("bugPend", System.currentTimeMillis()).apply(); main.post(this::maybeBug); }
        if (fresh("bugStop", cfg.optLong("bugStop", 0))) Bug.stop(this, "⏹ נעצרה");
        if (fresh("punOff", cfg.optLong("punOff", 0))) {
            Bug.stop(this, "⏹ נעצרה");
            // 🔓 שחרור מלא: עונש + מתיחה (גם אם נתקעה)
            Cfg.p(this).edit().putLong("punishUntil", 0).putBoolean("prankActive", false).putBoolean("prankPend", false)
                    .putBoolean("prankUpdPend", false).putBoolean("prankAfterUpd", false).apply();
            Siren.stop();
            try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", "{\"punUntil\":0}"); } catch (Exception ignored) {}
        }
        if (fresh("trailGo", cfg.optLong("trailReq", 0))) Trail.start(this, "dad");
        if (fresh("trailStop", cfg.optLong("trailStop", 0))) { Trail.stop(this); Trail.upload(this, true); }
        if (fresh("photo", cfg.optLong("photoReq", 0))) { final String fc = cfg.optString("photoCam", "front"); main.post(() -> CamActivity.snap(this, "parent", fc)); }
        JSONObject banner = cfg.optJSONObject("banner");
        if (banner != null && fresh("banner", banner.optLong("t", 0))) {
            final String txt = banner.optString("txt", "");
            final boolean hasImg = banner.optLong("img", 0) > 0;
            io.execute(() -> {
                // 🖼️ תמונה מאבא על כל המסך – מורידים אותה לפני שפותחים
                String path = null;
                if (hasImg) try {
                    String js = Fb.get("d/" + Cfg.deviceId(this) + "/bannerImg");
                    if (js != null && js.length() > 10 && !"null".equals(js)) {
                        String b64 = new org.json.JSONTokener(js).nextValue().toString();
                        byte[] bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                        java.io.File f = new java.io.File(getCacheDir(), "banner.jpg");
                        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(bytes); }
                        path = f.getAbsolutePath();
                    }
                } catch (Exception ignored) {}
                final String img = path;
                main.post(() -> {
                    try {
                        Intent bi = new Intent(this, BannerActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                .putExtra("txt", txt);
                        if (img != null) bi.putExtra("img", img);
                        startActivity(bi);
                    } catch (Exception ignored) {}
                });
            });
        }
        if (fresh("upd", cfg.optLong("updateReq", 0))) {
            main.post(() -> Updater.run(this, msg -> io.execute(() -> {
                try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", "{\"upd\":" + JSONObject.quote(msg) + "}"); }
                catch (Exception ignored) {}
            })));
        }
        if (fresh("loc", cfg.optLong("locateReq", 0))) {
            io.execute(() -> { try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", "{\"locMsg\":\"⏳ מחפש מיקום…\"}"); } catch (Exception ignored) {} });
            if (!Loc.enabled(this)) main.post(() -> fixLocation(true));
            Loc.fresh(this, (lc, err) -> io.execute(() -> {
                try {
                    if (lc != null) Fb.patch("d/" + Cfg.deviceId(this) + "/loc", lc.toString());
                    Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("locMsg", err).toString());
                } catch (Exception ignored) {}
            }));
        }
    }

    // 📍 הדלקת מיקום מרחוק: אנדרואיד לא נותן לאפליקציות להדליק מיקום ישירות,
    // אז השומר (נגישות) פותח את מסך המיקום ולוחץ בעצמו על המתג.
    private volatile long locFixUntil = 0, lastLocFix = 0;
    private boolean locFixPending = false;

    boolean locFixing() { return System.currentTimeMillis() < locFixUntil; }

    private void locMsg(String m) { io.execute(() -> { try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("locMsg", m).toString()); } catch (Exception ignored) {} }); }

    void fixLocation(boolean fromDad) {
        if (Loc.enabled(this)) { locFixPending = false; return; }
        long now = System.currentTimeMillis();
        if (now - lastLocFix < 20000) return;
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (pm != null && !pm.isInteractive()) {
            try { pm.newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK | android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP, "chasima:loc").acquire(15000); } catch (Exception ignored) {}
        }
        if (km != null && km.isKeyguardLocked()) {
            locFixPending = true;
            if (fromDad) locMsg("🔒 המסך של הנגן נעול – המיקום יידלק ברגע ש" + Cfg.kid(this) + " יפתח את הנגן");
            return;
        }
        lastLocFix = now; locFixUntil = now + 20000; locFixPending = false;
        if (fromDad) locMsg("📍 מדליק את המיקום בנגן…");
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (Exception e) { locFixUntil = 0; return; }
        locTry(0);
    }

    private void locTry(int n) {
        main.postDelayed(() -> {
            if (Loc.enabled(this)) {
                locFixUntil = 0;
                performGlobalAction(GLOBAL_ACTION_HOME);
                locMsg("✅ המיקום הודלק בנגן – מחפש מיקום…");
                Loc.fresh(this, (lc, err) -> io.execute(() -> {
                    try {
                        if (lc != null) Fb.patch("d/" + Cfg.deviceId(this) + "/loc", lc.toString());
                        Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("locMsg", err).put("locOn", true).toString());
                    } catch (Exception ignored) {}
                }));
                return;
            }
            if (n >= 14 || !locFixing()) { locFixUntil = 0; performGlobalAction(GLOBAL_ACTION_HOME); locMsg("⚠️ לא הצלחתי להדליק את המיקום אוטומטית – צריך להדליק ידנית בנגן"); return; }
            try {
                android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root != null) {
                    // חלון "שיפור דיוק" / הסכמה של גוגל
                    for (String w : new String[]{"אישור", "מסכים", "אני מסכים", "הפעל", "Agree", "OK", "Turn on", "AGREE"}) {
                        java.util.List<android.view.accessibility.AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByText(w);
                        for (android.view.accessibility.AccessibilityNodeInfo x : l) if (x.isClickable() && x.isEnabled() && "android.widget.Button".contentEquals(x.getClassName() == null ? "" : x.getClassName())) { x.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK); locTry(n + 1); return; }
                    }
                    android.view.accessibility.AccessibilityNodeInfo sw = findSwitch(root);
                    if (sw != null) {
                        android.view.accessibility.AccessibilityNodeInfo t = sw;
                        while (t != null && !t.isClickable()) t = t.getParent();
                        (t != null ? t : sw).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
                    }
                }
            } catch (Exception ignored) {}
            locTry(n + 1);
        }, n == 0 ? 1200 : 800);
    }

    /** המתג הראשי במסך המיקום (הראשון שכבוי) */
    private android.view.accessibility.AccessibilityNodeInfo findSwitch(android.view.accessibility.AccessibilityNodeInfo root) {
        java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root); int k = 0;
        while (!q.isEmpty() && k++ < 400) {
            android.view.accessibility.AccessibilityNodeInfo x = q.poll();
            if (x == null) continue;
            CharSequence cl = x.getClassName();
            if (x.isCheckable() && !x.isChecked() && cl != null && (cl.toString().contains("Switch") || cl.toString().contains("Toggle") || cl.toString().contains("CheckBox"))) return x;
            for (int i = 0; i < x.getChildCount(); i++) { try { q.add(x.getChild(i)); } catch (Exception ignored) {} }
        }
        return null;
    }

    private android.media.MediaPlayer alarmMp;

    /** 🔊 אזעקה: צליל סירנה מתוך האפליקציה (לא תלוי בצלצולים של הנגן), בעוצמה מלאה, 60 שניות. */
    private void startAlarm() {
        String err = "";
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                for (int st : new int[]{AudioManager.STREAM_ALARM, AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING})
                    try { am.setStreamVolume(st, am.getStreamMaxVolume(st), 0); } catch (Exception ignored) {}
            }
            if (alarmMp != null && alarmMp.isPlaying()) return;
            alarmMp = new android.media.MediaPlayer();
            alarmMp.setAudioAttributes(new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            java.io.File cust = new java.io.File(getFilesDir(), "alarm_custom");
            JSONObject as = Cfg.cfg(this).optJSONObject("alarmSnd");
            if (as != null && "custom".equals(as.optString("k")) && cust.exists() && cust.length() > 0) {
                alarmMp.setDataSource(cust.getAbsolutePath());   // 🎙️ ההקלטה של אבא
            } else {
                android.content.res.AssetFileDescriptor fd = getResources().openRawResourceFd(R.raw.siren);
                alarmMp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
                fd.close();
            }
            alarmMp.setLooping(true);
            alarmMp.setVolume(1f, 1f);
            alarmMp.prepare();
            alarmMp.start();
        } catch (Exception e) {
            err = String.valueOf(e.getMessage());
            // גיבוי: צליל של הנגן
            try {
                Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                alarmRt = RingtoneManager.getRingtone(this, u);
                if (alarmRt != null) { alarmRt.setStreamType(AudioManager.STREAM_ALARM); alarmRt.play(); err = ""; }
            } catch (Exception ignored) {}
        }
        try {
            Vibrator vb = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vb != null) vb.vibrate(new long[]{0, 600, 400}, 0);
        } catch (Exception ignored) {}
        final String msg = err.isEmpty() ? "🔊 האזעקה מצלצלת בנגן (עד דקה)" : "❌ האזעקה לא הצליחה: " + err;
        io.execute(() -> { try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("alarmMsg", msg).toString()); } catch (Exception ignored) {} });
        main.removeCallbacks(alarmStop);
        main.postDelayed(alarmStop, 60000);
    }

    private final Runnable alarmStop = this::stopAlarm;

    private void stopAlarm() {
        try { if (alarmMp != null) { alarmMp.stop(); alarmMp.release(); } } catch (Exception ignored) {}
        alarmMp = null;
        try { if (alarmRt != null) alarmRt.stop(); } catch (Exception ignored) {}
        try {
            Vibrator vb = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vb != null) vb.cancel();
        } catch (Exception ignored) {}
        io.execute(() -> { try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", "{\"alarmMsg\":\"האזעקה כבויה\"}"); } catch (Exception ignored) {} });
    }

    /** האזנה חיה להגדרות שההורה משנה. */
    private void syncLoop() {
        String path = "d/" + Cfg.deviceId(this) + "/cfg";
        long wait = 3000;
        while (!stop.get()) {
            try {
                Fb.stream(path, (event, data) -> {
                    if (event.equals("put") || event.equals("patch")) {
                        pullCfg(path);
                    }
                }, stop);
                wait = 3000;
            } catch (Exception ex) {
                try { Thread.sleep(wait); } catch (InterruptedException ie) { return; }
                wait = Math.min(wait * 2, 60000);
            }
        }
    }

    /** האזנה להודעות מאבא – מציג התראה בנגן. */
    private void chatLoop() {
        String url = Fb.url("d/" + Cfg.deviceId(this) + "/chat") + Fb.lastQ(1);
        long wait = 3000;
        while (!stop.get()) {
            try {
                Fb.streamUrl(url, (event, data) -> {
                    if (!event.equals("put") && !event.equals("patch")) return;
                    try {
                        JSONObject ev = new JSONObject(data);
                        String path = ev.optString("path", "/");
                        Object d = ev.opt("data");
                        if (path.equals("/") && d instanceof JSONObject) {
                            JSONObject all = (JSONObject) d;
                            java.util.Iterator<String> it = all.keys();
                            while (it.hasNext()) {
                                String k = it.next();
                                gotChat(k, all.optJSONObject(k));
                            }
                        } else if (d instanceof JSONObject) {
                            gotChat(path.replace("/", ""), (JSONObject) d);
                        }
                    } catch (Exception ignored) {}
                }, stop);
                wait = 3000;
            } catch (Exception ex) {
                try { Thread.sleep(wait); } catch (InterruptedException ie) { return; }
                wait = Math.min(wait * 2, 60000);
            }
        }
    }

    private int sulN = 0;
    private long btUntil = 0;

    /** 🆕 יש גרסה חדשה בגיטהאב? – התראה שלחיצה עליה מעדכנת מיד (פעם אחת לכל גרסה). */
    private void updTick() {
        try {
            int latest = Updater.latestBuild();
            if (latest <= 0) return;
            android.content.SharedPreferences sp = Cfg.p(this);
            sp.edit().putInt("updAvail", latest).apply();
            if (latest > BuildConfig.VERSION_CODE && sp.getInt("updNotified", 0) != latest) {
                sp.edit().putInt("updNotified", latest).apply();
                Notify.update(this);
            }
        } catch (Exception ignored) {}
    }

    /** 🪜 הסולם: התראה על הודעה/הצעה חדשה מאבא, ותזכורת יומית אם עוד לא סימן כלום. */
    private void sulamTick() {
        android.content.SharedPreferences sp = Cfg.p(this);
        try {
            String json = Fb.last("d/" + Cfg.deviceId(this) + "/s/msg", 1);
            if (json != null && !json.equals("null")) {
                JSONObject all = new JSONObject(json);
                java.util.Iterator<String> it = all.keys();
                if (it.hasNext()) {
                    String k = it.next();
                    String seen = sp.getString("sulMsg", "");
                    if (k.compareTo(seen) > 0) {
                        sp.edit().putString("sulMsg", k).apply();
                        JSONObject m = all.optJSONObject(k);
                        if (!seen.isEmpty() && m != null && m.optLong("seen", 0) == 0) {
                            boolean deal = m.optJSONObject("deal") != null;
                            Notify.sulam(this, 1101, deal ? "🎯 לאבא יש הצעה בשבילך!" : "💌 אבא שלח לך הודעה", m.optString("txt", ""));
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        // 🎯 אתגרי בונוס – התראה כשנפתח אתגר
        try {
            String notes = sp.getString("sulNotes", "");
            if (!notes.isEmpty()) {
                String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
                String now = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date());
                String noted = sp.getString("sulNoted", "");
                org.json.JSONArray arr = new org.json.JSONArray(notes);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject n = arr.optJSONObject(i);
                    if (n == null || !today.equals(n.optString("d")) || now.compareTo(n.optString("at", "99")) < 0) continue;
                    String key = n.optString("d") + n.optString("id");
                    if (noted.contains("|" + key)) continue;
                    // לא מתריעים על אתגר שעבר זמנו ביותר משעתיים (למשל כשהנגן היה כבוי)
                    String[] hm = n.optString("at").split(":");
                    int atMin = Integer.parseInt(hm[0]) * 60 + Integer.parseInt(hm[1]);
                    String[] nw = now.split(":");
                    int nowMin = Integer.parseInt(nw[0]) * 60 + Integer.parseInt(nw[1]);
                    noted = noted + "|" + key;
                    if (noted.length() > 3000) noted = noted.substring(noted.length() - 2000);
                    sp.edit().putString("sulNoted", noted).apply();
                    if (nowMin - atMin <= 120) Notify.sulam(this, 1103 + (key.hashCode() & 0xff), n.optString("t"), n.optString("x"), n.optString("ic", ""));
                    break;
                }
            }
        } catch (Exception ignored) {}
        // 📣 הודעות ומשימות מתוזמנות מאבא (cfg/dch) – קופצות בזמן שנקבע, גם בלי אינטרנט
        try {
            JSONObject dch = Cfg.cfg(this).optJSONObject("dch");
            if (dch != null) {
                long nowMs = System.currentTimeMillis();
                String done = sp.getString("dchNoted", "");
                java.util.Iterator<String> it = dch.keys();
                while (it.hasNext()) {
                    String key = it.next();
                    JSONObject o = dch.optJSONObject(key);
                    if (o == null) continue;
                    long at = o.optLong("at", 0);
                    if (at > nowMs || done.contains("|" + key)) continue;
                    done = done + "|" + key;
                    if (done.length() > 2000) done = done.substring(done.length() - 1500);
                    sp.edit().putString("dchNoted", done).apply();
                    if (nowMs - at > 3 * 3600000L) continue;             // ישן מדי (הנגן היה כבוי)
                    int p = o.optInt("p", 0), n = o.optInt("n", 1);
                    String title = p > 0 ? "🎯 משימה מאבא – " + p + " נקודות" + (n > 1 ? " × " + n : "") : "📣 הודעה מאבא";
                    Notify.sulam(this, 1200 + (key.hashCode() & 0xff), title, o.optString("txt"), "img/av_dad.png");
                    break;
                }
            }
        } catch (Exception ignored) {}
        // ⏰ תזכורות ליעדים – לחיצה פותחת ישר את ברסלב PRO במקום של היום
        try {
            String gr = sp.getString("sulGoalRem", "");
            if (!gr.isEmpty()) {
                String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
                String now = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date());
                String done = sp.getString("sulGoalRemDone", "");
                if (!done.startsWith(today)) done = today;
                org.json.JSONArray arr = new org.json.JSONArray(gr);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject n = arr.optJSONObject(i);
                    if (n == null) continue;
                    String at = n.optString("at", "99"), id = n.optString("id");
                    if (now.compareTo(at) < 0 || done.contains("|" + id + "|")) continue;
                    done = done + "|" + id + "|";
                    sp.edit().putString("sulGoalRemDone", done).apply();
                    String[] hm = at.split(":"), nw = now.split(":");
                    int late = Integer.parseInt(nw[0]) * 60 + Integer.parseInt(nw[1]) - Integer.parseInt(hm[0]) * 60 - Integer.parseInt(hm[1]);
                    if (late <= 120) Notify.sulamBp(this, 1300 + (id.hashCode() & 0xff), n.optString("t"), n.optString("x"), n.optString("act"));
                }
            }
        } catch (Exception ignored) {}
        // תזכורת יומית
        try {
            String rem = sp.getString("sulRem", "");
            if (rem.matches("\\d{2}:\\d{2}")) {
                String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
                String now = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date());
                if (now.compareTo(rem) >= 0 && !today.equals(sp.getString("sulRemDone", "")) ) {
                    sp.edit().putString("sulRemDone", today).apply();
                    if (!today.equals(sp.getString("sulDay", "")))
                        Notify.sulam(this, 1102, "🪜 הסולם מחכה לך!", "עוד לא סימנת היום – כמה לחיצות ואתה מטפס. קדימה אלוף! 💪", "img/top.jpg");
                }
            }
        } catch (Exception ignored) {}
    }

    /** גיבוי להתראות צ'אט: מושך את ההודעה האחרונה ומתריע אם היא מאבא. */
    private void pollChat() {
        try {
            String json = Fb.last("d/" + Cfg.deviceId(this) + "/chat", 1);
            if (json == null || json.equals("null")) return;
            JSONObject all = new JSONObject(json);
            java.util.Iterator<String> it = all.keys();
            while (it.hasNext()) {
                String k = it.next();
                gotChat(k, all.optJSONObject(k));
            }
        } catch (Exception ignored) {}
    }

    /** בדיקת עדכון אוטומטית כל 6 שעות. */
    private void maybeAutoUpdate() {
        long now = System.currentTimeMillis();
        long last = Cfg.p(this).getLong("updCheck", 0);
        if (now - last < 6 * 3600000L) return;
        Cfg.p(this).edit().putLong("updCheck", now).apply();
        Updater.checkAndUpdate(this, msg -> io.execute(() -> {
            try { Fb.patch("d/" + Cfg.deviceId(this) + "/st", "{\"upd\":" + JSONObject.quote(msg) + "}"); }
            catch (Exception ignored) {}
        }), true);
    }

    private void gotChat(String key, JSONObject m) {
        if (m == null || key.isEmpty()) return;
        String last = Cfg.p(this).getString("chatSeen", "");
        if (key.compareTo(last) <= 0) return;
        Cfg.p(this).edit().putString("chatSeen", key).apply();
        // ✓✓ "נמסר" – ההודעה של אבא הגיעה לנגן (גם אם עוד לא נקראה)
        final boolean mom = "m".equals(m.optString("from"));             // 👩 הודעה מאמא (מהאייפון שלה)
        final boolean sib = "s".equals(m.optString("from"));             // 👨‍👦‍👦 אח/אחות כתבו בקבוצה
        final String grp = sib ? "👨‍👦‍👦 " + m.optString("sn", "") + ": " : m.optInt("g", 0) == 1 ? "👨‍👦‍👦 קבוצה: " : "";
        if ("p".equals(m.optString("from")) || mom || sib) io.execute(() -> { try { Fb.put("d/" + Cfg.deviceId(this) + "/chatSeen/kd", JSONObject.quote(key)); } catch (Exception ignored) {} });
        if (last.isEmpty()) return; // הפעם הראשונה – רק מסמנים
        if (!"p".equals(m.optString("from")) && !mom && !sib) return;
        final boolean quiet = m.optInt("q", 0) == 1 && !m.has("ptt");   // 🌙 הודעה שקטה מאבא
        Notify.chat(this, quiet, sib ? "👨‍👦‍👦 הודעה חדשה בקבוצה" : null, grp + (mom ? "👩 אמא: " : "") + (m.optInt("once", 0) == 1 ? "👁️ הודעה לצפייה אחת מאבא" : (m.has("ptt") ? "📻 מכשיר קשר" : m.optString("txt", "").isEmpty() && m.optJSONObject("f") != null ? (m.optJSONObject("f").optInt("v", 0) == 1 ? "🎤 הודעה קולית" : String.valueOf(m.optJSONObject("f").optString("m", "")).startsWith("image/") ? "📷 תמונה" : "📎 קובץ") : m.optString("txt", ""))));
        // 💬 לא חוטפים אותו מהמשחק! רק בועה צפה עדינה – הילד נכנס רק אם הוא רוצה.
        if (getPackageName().equals(current) && currentCls.contains("SulamMain")) return;  // כבר בצ'אט
        if (quiet) return;                                                                    // 🌙 בלי בועה – רק ההתראה השקטה
        chatUnseen++;
        main.post(() -> { try { updateChatBubble(); } catch (Exception ignored) {} });
    }

    // ---------- 💬 בועת הודעה צפה (מעל המשחק, בלי להפריע) ----------
    private int chatUnseen = 0;
    private android.widget.FrameLayout chatBubble;
    private android.view.WindowManager.LayoutParams bubLp;
    private android.graphics.Bitmap dadBmp;

    private void updateChatBubble() {
        android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) return;
        if (chatUnseen <= 0) { hideChatBubble(); return; }
        float dn = getResources().getDisplayMetrics().density;
        if (chatBubble == null) {
            if (dadBmp == null) { try { dadBmp = android.graphics.BitmapFactory.decodeStream(getAssets().open("sulam/img/av_dad.png")); } catch (Exception ignored) {} }
            chatBubble = new android.widget.FrameLayout(this);
            int sz = (int) (58 * dn);
            // עיגול הדמות של אבא
            android.widget.ImageView av = new android.widget.ImageView(this);
            if (dadBmp != null) av.setImageBitmap(dadBmp); 
            av.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
            ring.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            ring.setColor(0xFF2a2470); ring.setStroke((int) (2 * dn), 0xFFfbbf24);
            av.setBackground(ring); av.setClipToOutline(true);
            av.setOutlineProvider(new android.view.ViewOutlineProvider() {
                public void getOutline(android.view.View v, android.graphics.Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
            });
            android.widget.FrameLayout.LayoutParams alp = new android.widget.FrameLayout.LayoutParams((int) (50 * dn), (int) (50 * dn));
            alp.gravity = android.view.Gravity.CENTER; chatBubble.addView(av, alp);
            // באדג' מונה
            android.widget.TextView badge = new android.widget.TextView(this);
            badge.setId(0x7c01); badge.setTextColor(0xFFFFFFFF); badge.setTextSize(11);
            badge.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            badge.setGravity(android.view.Gravity.CENTER);
            android.graphics.drawable.GradientDrawable bd = new android.graphics.drawable.GradientDrawable();
            bd.setShape(android.graphics.drawable.GradientDrawable.OVAL); bd.setColor(0xFFef4444);
            badge.setBackground(bd);
            android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams((int) (20 * dn), (int) (20 * dn));
            blp.gravity = android.view.Gravity.TOP | android.view.Gravity.RIGHT; chatBubble.addView(badge, blp);
            // כפתור × לסגירה
            android.widget.TextView x = new android.widget.TextView(this);
            x.setText("✕"); x.setTextColor(0xFFFFFFFF); x.setTextSize(11); x.setGravity(android.view.Gravity.CENTER);
            android.graphics.drawable.GradientDrawable xd = new android.graphics.drawable.GradientDrawable();
            xd.setShape(android.graphics.drawable.GradientDrawable.OVAL); xd.setColor(0xCC000000);
            x.setBackground(xd);
            android.widget.FrameLayout.LayoutParams xlp = new android.widget.FrameLayout.LayoutParams((int) (20 * dn), (int) (20 * dn));
            xlp.gravity = android.view.Gravity.TOP | android.view.Gravity.LEFT; chatBubble.addView(x, xlp);

            bubLp = new android.view.WindowManager.LayoutParams(sz, sz,
                    android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    android.graphics.PixelFormat.TRANSLUCENT);
            bubLp.gravity = android.view.Gravity.TOP | android.view.Gravity.LEFT;
            android.content.SharedPreferences sp = Cfg.p(this);
            bubLp.x = sp.getInt("bubX", getResources().getDisplayMetrics().widthPixels - (int) (70 * dn));
            bubLp.y = sp.getInt("bubY", (int) (120 * dn));
            final float[] d = new float[4]; final boolean[] moved = {false}; final boolean[] onX = {false};
            final int xZone = (int) (26 * dn);
            chatBubble.setOnTouchListener((v, e) -> {
                switch (e.getAction()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        d[0] = e.getRawX(); d[1] = e.getRawY(); d[2] = bubLp.x; d[3] = bubLp.y; moved[0] = false;
                        onX[0] = e.getX() < xZone && e.getY() < xZone;   // נגעו ב-×
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        float dx = e.getRawX() - d[0], dy = e.getRawY() - d[1];
                        if (Math.abs(dx) + Math.abs(dy) > 12 * dn) moved[0] = true;
                        bubLp.x = Math.max(0, (int) (d[2] + dx)); bubLp.y = Math.max(0, (int) (d[3] + dy));
                        try { wm.updateViewLayout(chatBubble, bubLp); } catch (Exception ignored) {}
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_UP:
                        if (moved[0]) { Cfg.p(this).edit().putInt("bubX", bubLp.x).putInt("bubY", bubLp.y).apply(); return true; }
                        if (onX[0]) { chatUnseen = 0; hideChatBubble(); return true; }   // × = סוגר בלי להיכנס
                        // לחיצה על הדמות = הילד בוחר להיכנס לצ'אט
                        chatUnseen = 0; hideChatBubble();
                        try { startActivity(new Intent(this, SulamMain.class).putExtra("view", "chat")
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)); } catch (Exception ignored) {}
                        return true;
                }
                return false;
            });
            try { wm.addView(chatBubble, bubLp); } catch (Exception e) { chatBubble = null; return; }
        }
        android.widget.TextView badge = chatBubble.findViewById(0x7c01);
        if (badge != null) badge.setText(chatUnseen > 9 ? "9+" : String.valueOf(chatUnseen));
    }

    private void hideChatBubbleSafe() { try { hideChatBubble(); } catch (Exception ignored) {} }
    private void hideChatBubble() {
        if (chatBubble == null) return;
        android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
        try { if (wm != null) wm.removeView(chatBubble); } catch (Exception ignored) {}
        chatBubble = null;
    }

    private void pullCfg(String path) {
        try {
            Cfg.flushPending(this);
            String json = Fb.get(path);
            String old = Cfg.p(this).getString("cfg", "");
            Cfg.saveCfg(this, json);
            WifiNets.apply(this);
            Cfg.p(this).edit().putLong("cfgAt", System.currentTimeMillis()).putString("cfgErr", "").apply();
            if (!old.equals(json)) recheck();
            applyIcon();
            KidIcon.apply(this);
            syncAlarmSound();
            syncWake();
            syncDev();
            dnsAuto();
            MomPush.test(this);
            handleCmds();
        } catch (Exception ex) {
            Cfg.p(this).edit().putString("cfgErr", String.valueOf(ex.getMessage())).apply();
        }
    }

    // ================= 🛡️ החלפת הסינון (DNS פרטי) מרחוק – בלי שנחמן יעשה כלום =================
    private long dnsFixUntil = 0;
    private int dnsTries = 0;
    private long dnsWaitGo = 0;
    private void dnsAuto() {
        try {
            JSONObject cfg = Cfg.cfg(this);
            long go = cfg.optLong("dnsGo", 0);
            if (go == 0 || go <= Cfg.p(this).getLong("dnsGoV", 0) || dnsFixUntil > System.currentTimeMillis()) return;
            final String want = Dns.host(this);
            JSONObject stt = Dns.state(this);
            if (stt.optBoolean("on") && want.equals(stt.optString("host"))) { Cfg.p(this).edit().putLong("dnsGoV", go).apply(); dnsReport("✅ הסינון בנגן כבר " + want); return; }
            if (Dns.autoSet(this)) { Cfg.p(this).edit().putLong("dnsGoV", go).apply(); dnsReport("✅ הסינון הוחלף אוטומטית"); return; }
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) { if (dnsWaitGo != go) { dnsWaitGo = go; dnsReport("⏳ מחכה שהמסך של הנגן יידלק – ואז הסינון יוחלף לבד"); } return; }  // ננסה שוב בפעם הבאה
            Cfg.p(this).edit().putLong("dnsGoV", go).apply();
            dnsFixUntil = System.currentTimeMillis() + 75000L; dnsTries = 0; dnsAway = 0; dnsBack = 0;
            Cfg.setLocalSettingsUntil(this, dnsFixUntil + 5000L);
            dnsReport("🔄 מחליף את הסינון בנגן…");
            main.post(() -> { dnsOpen(); main.postDelayed(dnsTick, 1500); });
        } catch (Exception ignored) {}
    }
    private int dnsAway = 0, dnsBack = 0;
    private void dnsOpen() {
        try { android.widget.Toast.makeText(this, "🛡️ אבא מעדכן את הסינון – המסך יזוז לבד. לא לגעת בערך דקה 🙏", android.widget.Toast.LENGTH_LONG).show(); } catch (Exception ignored) {}
        try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)); }
        catch (Exception e) { try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {} }
    }
    private void dnsEnd(boolean inSet, String m) {
        dnsFixUntil = 0; Cfg.setLocalSettingsUntil(this, 0);
        if (inSet) performGlobalAction(GLOBAL_ACTION_HOME);   // אם כבר עברו לאפליקציה אחרת – לא זורקים אותה
        dnsReport(m);
    }
    private void dnsReport(String m) {
        final String id = Cfg.deviceId(this);
        io.execute(() -> { try { Fb.patch("d/" + id + "/st", new JSONObject().put("dnsMsg", m).put("dns", Dns.state(this)).toString()); } catch (Exception ignored) {} });
    }
    private android.view.accessibility.AccessibilityNodeInfo dnsFind(android.view.accessibility.AccessibilityNodeInfo root, String cls, String... words) {
        java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            android.view.accessibility.AccessibilityNodeInfo x = q.poll();
            if (x == null) continue;
            if (cls != null && x.getClassName() != null && x.getClassName().toString().endsWith(cls)) return x;
            if (words.length > 0 && x.getText() != null) {
                String t = x.getText().toString().trim();
                for (String w : words) if (t.equalsIgnoreCase(w) || (w.length() > 6 && t.contains(w))) return x;
            }
            for (int i = 0; i < x.getChildCount(); i++) q.add(x.getChild(i));
        }
        return null;
    }
    private boolean dnsClick(android.view.accessibility.AccessibilityNodeInfo n) {
        for (int i = 0; n != null && i < 6; i++, n = n.getParent()) if (n.isClickable()) return n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
        return false;
    }
    private final Runnable dnsTick = new Runnable() {
        @Override public void run() {
            try {
                String want = Dns.host(GuardService.this);
                JSONObject stt = Dns.state(GuardService.this);
                android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
                // ⚠️ לוחצים וכותבים רק בתוך ההגדרות של אנדרואיד – אף פעם לא באפליקציה אחרת
                boolean inSet = root != null && root.getPackageName() != null && Rules.SETTINGS.contentEquals(root.getPackageName());
                if (stt.optBoolean("on") && want.equals(stt.optString("host"))) { dnsEnd(inSet, "✅ הסינון הוחלף לבד: " + want); return; }
                if (System.currentTimeMillis() > dnsFixUntil) { dnsEnd(inSet, "⚠️ לא הצלחתי להחליף לבד – אפשר ללחוץ שוב, או להחליף ידנית בנגן"); return; }
                if (root != null && !inSet) {
                    if (++dnsAway >= 4) {
                        dnsAway = 0;
                        if (++dnsBack > 2) { dnsEnd(false, "⚠️ נגעו בנגן באמצע ההחלפה – ללחוץ שוב \"החלף עכשיו\" ולא לגעת בנגן דקה"); return; }
                        dnsOpen();
                    }
                    main.postDelayed(this, 900);
                    return;
                }
                dnsAway = 0;
                if (root != null && ++dnsTries < 60) {
                    android.view.accessibility.AccessibilityNodeInfo edit = dnsFind(root, "EditText");
                    if (edit != null && dnsFind(root, null, "שם מארח של ספק DNS פרטי", "Private DNS provider hostname", "שם מארח של ספק DNS", "hostname", "DNS פרטי", "Private DNS") != null) {
                        // החלון של DNS פרטי פתוח: בוחרים "שם מארח", כותבים את הכתובת ושומרים
                        android.view.accessibility.AccessibilityNodeInfo rb = dnsFind(root, null, "שם מארח של ספק DNS פרטי", "Private DNS provider hostname", "שם מארח של ספק DNS", "hostname");
                        if (rb != null && !rb.isChecked()) dnsClick(rb);
                        String cur = edit.getText() == null ? "" : edit.getText().toString();
                        if (!want.equals(cur)) {
                            android.os.Bundle b = new android.os.Bundle();
                            b.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, want);
                            edit.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                        } else {
                            android.view.accessibility.AccessibilityNodeInfo sv = dnsFind(root, null, "שמירה", "שמור", "Save", "SAVE");
                            if (sv != null) dnsClick(sv);
                        }
                    } else {
                        android.view.accessibility.AccessibilityNodeInfo n = dnsFind(root, null, "DNS פרטי", "Private DNS");
                        if (n == null) n = dnsFind(root, null, "עוד הגדרות חיבור", "More connection settings", "רשת ואינטרנט", "Network & internet", "חיבורים", "Connections", "מתקדם", "Advanced");
                        if (n != null) dnsClick(n);
                        else {
                            android.view.accessibility.AccessibilityNodeInfo sc = null;
                            java.util.ArrayDeque<android.view.accessibility.AccessibilityNodeInfo> q = new java.util.ArrayDeque<>(); q.add(root);
                            while (!q.isEmpty() && sc == null) { android.view.accessibility.AccessibilityNodeInfo x = q.poll(); if (x == null) continue; if (x.isScrollable()) sc = x; for (int i = 0; i < x.getChildCount(); i++) q.add(x.getChild(i)); }
                            if (sc != null) sc.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                        }
                    }
                }
            } catch (Exception ignored) {}
            main.postDelayed(this, 900);
        }
    };

    /** 🎛️ הגדרות הנגן שאבא שינה מרחוק */
    private void syncDev() {
        try {
            JSONObject cfg = Cfg.cfg(this);
            JSONObject d = cfg.optJSONObject("dev");
            if (d != null && d.optLong("v", 0) > Cfg.p(this).getLong("devV", 0)) {
                Cfg.p(this).edit().putLong("devV", d.optLong("v")).apply();
                final JSONObject dd = d;
                final String[] err = {""};
                java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
                main.post(() -> { err[0] = DevCtl.apply(this, dd); l.countDown(); });
                l.await(3, java.util.concurrent.TimeUnit.SECONDS);
                Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("devMsg", err[0].isEmpty() ? "✅ ההגדרות הוחלו בנגן" : "⚠️ " + err[0])
                        .put("dev", DevCtl.state(this)).toString());
            }
            JSONObject su = cfg.optJSONObject("sul");
            if (su != null && su.optLong("v", 0) > Cfg.p(this).getLong("sulV", 0)) {
                Cfg.p(this).edit().putLong("sulV", su.optLong("v")).apply();
                DevCtl.applySul(this, su);
                SulamMain.remoteSet();
            }
        } catch (Exception ignored) {}
    }

    /** ⏰ שעון מעורר: מתזמנים מחדש כשאבא משנה, ומורידים את הקלטת ההשכמה */
    private String wakeSig = null;
    private void syncWake() {
        try {
            JSONObject cfg = Cfg.cfg(this);
            String sig = String.valueOf(cfg.opt("wake")) + "|" + cfg.opt("wakeSkip");
            if (!sig.equals(wakeSig)) {
                wakeSig = sig;
                Wake.schedule(this);
                long nx = Cfg.p(this).getLong("wakeNext", 0);
                Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("wakeNext", nx).toString());
            }
            long v = cfg.optLong("wakeRec", 0);
            if (v != 0 && v != Cfg.p(this).getLong("wakeRecV", 0)) {
                JSONObject o = new JSONObject(Fb.get("d/" + Cfg.deviceId(this) + "/wsnd"));
                if (o.optLong("v", 0) == v) {
                    byte[] b = android.util.Base64.decode(o.getString("b64"), android.util.Base64.DEFAULT);
                    java.io.File tmp = new java.io.File(getFilesDir(), "wake_custom.tmp");
                    try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) { out.write(b); }
                    tmp.renameTo(new java.io.File(getFilesDir(), "wake_custom"));
                    Cfg.p(this).edit().putLong("wakeRecV", v).apply();
                    Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("wakeRecV", v).toString());
                }
            }
        } catch (Exception ignored) {}
    }

    /** 🎙️ צליל אזעקה שאבא הקליט – יורד פעם אחת ונשמר בנגן (עובד גם בלי אינטרנט) */
    private void syncAlarmSound() {
        try {
            JSONObject as = Cfg.cfg(this).optJSONObject("alarmSnd");
            if (as == null || !"custom".equals(as.optString("k"))) return;
            long v = as.optLong("v", 0);
            if (v == 0 || v == Cfg.p(this).getLong("asndV", 0)) return;
            String js = Fb.get("d/" + Cfg.deviceId(this) + "/asnd");
            JSONObject o = new JSONObject(js);
            if (o.optLong("v", 0) != v) return;
            byte[] b = android.util.Base64.decode(o.getString("b64"), android.util.Base64.DEFAULT);
            java.io.File tmp = new java.io.File(getFilesDir(), "alarm_custom.tmp");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) { out.write(b); }
            tmp.renameTo(new java.io.File(getFilesDir(), "alarm_custom"));
            Cfg.p(this).edit().putLong("asndV", v).apply();
            Fb.patch("d/" + Cfg.deviceId(this) + "/st", new JSONObject().put("asndV", v).put("alarmMsg", "🎙️ ההקלטה נשמרה בנגן").toString());
        } catch (Exception ignored) {}
    }

    /** 🙈 אבא מסתיר/מציג את האייקון מהטלפון שלו */
    private void applyIcon() {
        try {
            JSONObject cfg = Cfg.cfg(this);
            if (!cfg.has("hideIcon")) return;
            boolean want = cfg.optBoolean("hideIcon", false);
            if (want != Cfg.p(this).getBoolean("iconHidden", false)) MainActivity.setIconHidden(this, want);
        } catch (Exception ignored) {}
        if (Cfg.setupDone(this)) Owner.lock(this);
    }

    /** דיווח להורה: הנגן מחובר, מה פתוח עכשיו, סוללה. */
    // 👀 מה נחמן עושה עכשיו + יומן שימוש לאבא
    private volatile String beatPkg = "", sessPkg = "";
    private volatile long sessStart = 0;

    private boolean screenOn() {
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isInteractive();
    }

    private void sessSwitch(String pkg) {
        long now = System.currentTimeMillis();
        sessEnd(now);
        if (pkg != null && launchable.contains(pkg) && !isHome(pkg) && screenOn()) { sessPkg = pkg; sessStart = now; }
    }

    /** המסך כבה – סוגרים את הסשן; נדלק – פותחים מחדש */
    private void sessScreen() {
        boolean on = screenOn();
        if (!on && !sessPkg.isEmpty()) sessEnd(System.currentTimeMillis());
        else if (on && sessPkg.isEmpty() && launchable.contains(current) && !isHome(current)) { sessPkg = current; sessStart = System.currentTimeMillis(); }
    }

    private void sessEnd(long now) {
        final String p = sessPkg; final long s0 = sessStart;
        sessPkg = ""; sessStart = 0;
        if (p.isEmpty() || now - s0 < 15000) return;
        io.execute(() -> {
            try {
                JSONObject a = new JSONObject().put("p", p).put("n", Apps.label(this, p)).put("s", s0).put("e", now);
                if (Apps.isGame(this, p)) a.put("g", 1);
                a.put("day", new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(s0)));
                // 📴 נשמר קודם בנגן – נשלח מיד, ואם אין אינטרנט – ברגע שיתחבר
                java.io.File f = new java.io.File(actDir(), s0 + "_" + Math.abs(p.hashCode()) + ".json");
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(a.toString().getBytes("UTF-8")); }
            } catch (Exception ignored) {}
            flushAct();
        });
    }

    private java.io.File actDir() { java.io.File d = new java.io.File(getFilesDir(), "actq"); if (!d.exists()) d.mkdirs(); return d; }

    /** 📮 שולח את כל הפעילות שנשמרה בנגן (גם מזמן שלא היה אינטרנט). מפתח קבוע – בלי כפילויות. */
    private void flushAct() {
        try {
            java.io.File[] fs = actDir().listFiles();
            if (fs == null || fs.length == 0) return;
            java.util.Arrays.sort(fs);
            for (java.io.File f : fs) {
                byte[] b = new byte[(int) f.length()];
                try (java.io.FileInputStream in = new java.io.FileInputStream(f)) { int r = 0; while (r < b.length) { int k = in.read(b, r, b.length - r); if (k < 0) break; r += k; } }
                JSONObject a = new JSONObject(new String(b, "UTF-8"));
                String day = a.optString("day", Cfg.today()); a.remove("day");
                if (System.currentTimeMillis() - a.optLong("s", 0) > 7 * 864e5) { f.delete(); continue; }   // ישן מדי
                try { Fb.put("d/" + Cfg.deviceId(this) + "/act/" + day + "/" + f.getName().replace(".json", ""), a.toString()); }
                catch (Exception e) { return; }   // עדיין אין אינטרנט – ננסה בפעם הבאה
                f.delete();
            }
        } catch (Exception ignored) {}
    }

    private void beat() {
        lastBeat = System.currentTimeMillis();
        final String pkg = current;
        beatPkg = pkg;
        io.execute(() -> {
            try {
                JSONObject st = new JSONObject();
                st.put("seen", new JSONObject().put(".sv", "timestamp"));
                st.put("app", pkg);
                st.put("an", pkg.isEmpty() ? "" : Apps.label(this, pkg));
                st.put("since", sessPkg.equals(pkg) ? sessStart : 0);
                st.put("scr", screenOn());
                st.put("game", !pkg.isEmpty() && Apps.isGame(this, pkg));
                st.put("guard", true);
                flushAct();
                st.put("punUntil", punished(this) ? Cfg.p(this).getLong("punishUntil", 0) : 0);   // 😤 עונש פעיל – שאבא יראה ויוכל לשחרר
                st.put("mic", checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED);
                st.put("prankOn", Cfg.p(this).getBoolean("prankActive", false));
                DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
                st.put("admin", dpm.isAdminActive(AdminReceiver.name(this)));
                st.put("owner", Owner.is(this));
                JSONObject dns = dnsState();
                st.put("dns", dns);
                boolean dOn = dns.optBoolean("on", false), was = Cfg.p(this).getBoolean("dnsOn", false);
                if (was != dOn) {
                    Cfg.p(this).edit().putBoolean("dnsOn", dOn).apply();
                    if (was && Cfg.localSettingsUntil(this) <= System.currentTimeMillis())
                        st.put("alert", "⚠️ חוסם הפרסומות בנגן כבה · " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date()));
                }
                st.put("hidden", Cfg.p(this).getBoolean("iconHidden", false));
                BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
                st.put("bat", bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY));
                st.put("v", BuildConfig.VERSION_NAME);
                st.put("used", Cfg.usedSec(this) / 60);
                st.put("gameUsed", Cfg.gameSec(this) / 60);
                st.put("dev", DevCtl.state(this));
                st.put("cfgAt", Cfg.p(this).getLong("cfgAt", 0));
                JSONObject rl = Cfg.cfg(this).optJSONObject("rules");
                st.put("rules", rl == null ? 0 : rl.length());
                st.put("err", Cfg.p(this).getString("cfgErr", ""));
                st.put("day", Cfg.today());
                st.put("now", System.currentTimeMillis());
                st.put("loc", Loc.allowed(this));
                st.put("locBg", Loc.bgAllowed(this));
                st.put("locOn", Loc.enabled(this));
                st.put("cam", checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED);
                JSONObject lc = Loc.last(this);
                if (lc != null) Fb.patch("d/" + Cfg.deviceId(this) + "/loc", lc.toString());
                st.put("alert", "");
                Fb.patch("d/" + Cfg.deviceId(this) + "/st", st.toString());
            } catch (Exception ignored) {}
        });
    }

    @Override
    public void onInterrupt() {}

    /* ---------- בועת טיימר קטנה למעלה במסך ---------- */
    private android.widget.TextView pill;
    private final Runnable pillTick = new Runnable() {
        @Override public void run() {
            try { updatePill(); } catch (Exception ignored) {}
            if (!stop.get()) main.postDelayed(this, 1000);
        }
    };

    private android.view.WindowManager.LayoutParams pillLp;
    private boolean pillBig = false;

    /** בועת הטיימר: עיגול קטן שאפשר לגרור לכל מקום; לחיצה מגדילה (עם כל הפרטים) ולחיצה נוספת מקטינה. */
    private void updatePill() {
        Timer.State st = Cfg.p(this).getBoolean("pillOff", false) ? null : Timer.get(this, false);
        android.view.WindowManager wm = (android.view.WindowManager) getSystemService(WINDOW_SERVICE);
        if (st == null) {
            if (pill != null) { try { wm.removeView(pill); } catch (Exception ignored) {} pill = null; }
            return;
        }
        final float dn = getResources().getDisplayMetrics().density;
        if (pill == null) {
            pill = new android.widget.TextView(this);
            pill.setTextColor(0xFFFFFFFF);
            pill.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            pill.setGravity(android.view.Gravity.CENTER);
            pillLp = new android.view.WindowManager.LayoutParams(
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                    android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    android.graphics.PixelFormat.TRANSLUCENT);
            pillLp.gravity = android.view.Gravity.TOP | android.view.Gravity.LEFT;
            android.content.SharedPreferences sp = Cfg.p(this);
            pillLp.x = sp.getInt("pillX", (int) (8 * dn));
            pillLp.y = sp.getInt("pillY", (int) (60 * dn));
            final float[] down = new float[4];
            final boolean[] moved = {false};
            pill.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        down[0] = e.getRawX(); down[1] = e.getRawY(); down[2] = pillLp.x; down[3] = pillLp.y; moved[0] = false;
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
                        if (Math.abs(dx) > 10 * dn || Math.abs(dy) > 10 * dn) moved[0] = true;
                        if (moved[0]) {
                            pillLp.x = Math.max(0, (int) (down[2] + dx));
                            pillLp.y = Math.max(0, (int) (down[3] + dy));
                            try { wm.updateViewLayout(pill, pillLp); } catch (Exception ignored) {}
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                        if (moved[0]) Cfg.p(this).edit().putInt("pillX", pillLp.x).putInt("pillY", pillLp.y).apply();
                        else { pillBig = !pillBig; updatePill(); }
                        return true;
                }
                return false;
            });
            try { wm.addView(pill, pillLp); } catch (Exception e) { pill = null; return; }
        }
        long left = st.end - System.currentTimeMillis();
        int color = st.locked ? 0xEEDC2626 : (left < 5 * 60000 ? 0xEEF59E0B : 0xEE16A34A);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(color);
        bg.setStroke((int) (2 * dn), 0x88FFFFFF);
        if (pillBig) {
            bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            bg.setCornerRadius(60);
            pill.setTextSize(15);
            int pd = (int) (8 * dn);
            pill.setPadding(pd * 2, pd, pd * 2, pd);
            pill.setMinWidth(0); pill.setMaxWidth(Integer.MAX_VALUE); pill.setMinHeight(0); pill.setMaxHeight(Integer.MAX_VALUE);
            pill.setText(st.title + "  " + Timer.left(st.end) + "\n(בשעה " + Timer.clock(st.end) + ")");
        } else {
            bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            String t = Timer.left(st.end);
            pill.setTextSize(t.length() > 5 ? 11 : 13);
            pill.setPadding(0, 0, 0, 0);
            int d = (int) (54 * dn);
            pill.setMinWidth(d); pill.setMinHeight(d); pill.setWidth(d); pill.setHeight(d);
            pill.setText(t);
        }
        pill.setBackground(bg);
    }

    @Override
    public void onDestroy() {
        stop.set(true);
        instance = null;
        stopAlarm();
        try { hideChatBubble(); } catch (Exception ignored) {}
        main.removeCallbacksAndMessages(null);
        try { unregisterReceiver(pkgReceiver); } catch (Exception ignored) {}
        final Context c = getApplicationContext();
        new Thread(() -> {
            try {
                Fb.patch("d/" + Cfg.deviceId(c) + "/st", "{\"guard\":false,\"alert\":\"השומר כובה בנגן\"}");
            } catch (Exception ignored) {}
        }).start();
        if (io != null) io.shutdownNow();
        super.onDestroy();
    }
}
