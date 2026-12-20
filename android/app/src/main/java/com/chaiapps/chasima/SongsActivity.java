package com.chaiapps.chasima;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Locale;

/**
 * 🎵 "השירים של אבא" – מעטפת אישית שמנגנת רק את השירים מהערוץ של אבא ביוטיוב.
 * אין חיפוש, אין דף בית, אין יציאה לסרטונים/ערוצים אחרים.
 * אבא מתחבר פעם אחת (עם הקוד שלו) לחשבון יוטיוב – כך אין פרסומות.
 */
public class SongsActivity extends Activity {

    private WebView web;
    private FrameLayout root, fullHolder;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullCb;
    private boolean loginMode = false;
    private String page;

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        page = BuildConfig.SITE + "songs.html";
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0b1020"));
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        fullHolder = new FrameLayout(this);
        fullHolder.setBackgroundColor(Color.BLACK);
        fullHolder.setVisibility(View.GONE);
        root.addView(fullHolder, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(true);           // חלונות חדשים (לוגו יוטיוב, "צפה ביוטיוב") – נחסמים ב-onCreateWindow
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        // 🔑 כמו כרום רגיל – כדי שגוגל תאפשר להתחבר
        String ua = s.getUserAgentString().replace("; wv)", ")").replaceAll("Version/[0-9.]+ ", "");
        s.setUserAgentString(ua);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);  // החשבון בתשלום עובד גם בנגן המוטמע

        web.addJavascriptInterface(new Bridge(), "YTB");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;          // בתוך נגן יוטיוב – מותר (רק השירים שלנו, נבדק בדף)
                return !allowTop(r.getUrl().toString());
            }
            @Override
            public void onPageFinished(WebView v, String url) {
                CookieManager.getInstance().flush();
                // סיום התחברות: הגענו ליוטיוב → חוזרים למעטפת
                if (loginMode && isYoutubeHome(url)) { loginMode = false; v.loadUrl(page); }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView v, boolean dialog, boolean user, Message m) { return false; } // ❌ אין חלונות חדשים
            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                fullView = view; fullCb = cb;
                fullHolder.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullHolder.setVisibility(View.VISIBLE);
            }
            @Override
            public void onHideCustomView() { exitFull(); }
        });
        web.loadUrl(page);
    }

    private void exitFull() {
        if (fullView != null) { fullHolder.removeView(fullView); fullView = null; }
        fullHolder.setVisibility(View.GONE);
        if (fullCb != null) { try { fullCb.onCustomViewHidden(); } catch (Exception ignored) {} fullCb = null; }
    }

    private static String host(String url) {
        try { String h = Uri.parse(url).getHost(); return h == null ? "" : h.toLowerCase(Locale.US); } catch (Exception e) { return ""; }
    }

    private boolean isYoutubeHome(String url) {
        String h = host(url);
        if (!(h.equals("youtube.com") || h.endsWith(".youtube.com"))) return false;
        String p = Uri.parse(url).getPath();
        return p == null || !(p.startsWith("/signin") || p.startsWith("/embed"));
    }

    /** מה מותר לפתוח במסך הראשי */
    private boolean allowTop(String url) {
        if (url.startsWith(page)) return true;
        if (!loginMode) return false;
        String h = host(url);
        // בזמן התחברות בלבד: דפי ההתחברות של גוגל, וחזרה ליוטיוב (מיד חוזרים למעטפת)
        return h.equals("accounts.google.com") || h.equals("accounts.youtube.com") || h.equals("accounts.google.co.il")
            || h.equals("www.google.com") && Uri.parse(url).getPath() != null && Uri.parse(url).getPath().startsWith("/accounts")
            || h.equals("youtube.com") || h.equals("www.youtube.com") || h.equals("m.youtube.com");
    }

    private boolean signedIn() {
        String c = CookieManager.getInstance().getCookie("https://www.youtube.com");
        return c != null && (c.contains("SAPISID=") || c.contains("LOGIN_INFO="));
    }

    private void askPin(Runnable ok) {
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        Pin.noAutofill(e);
        new android.app.AlertDialog.Builder(this)
            .setTitle("🔒 רק אבא – הקוד של חסימה חכמה")
            .setView(e)
            .setPositiveButton("אישור", (d, w) -> {
                if (Pin.check(this, e.getText().toString())) ok.run();
                else if (Pin.locked(this)) Pin.show(this);
                else android.widget.Toast.makeText(this, "קוד שגוי", android.widget.Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("ביטול", null)
            .show();
    }

    class Bridge {
        @JavascriptInterface public boolean signed() { return signedIn(); }

        /** 🔑 אבא מתחבר לחשבון (פעם אחת) – אחרי הקוד */
        @JavascriptInterface public void login() {
            runOnUiThread(() -> askPin(() -> {
                loginMode = true;
                String back = "https://www.youtube.com/signin?action_handle_signin=true&app=m&next=%2F";
                try { web.loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&hl=he&passive=true&continue=" + URLEncoder.encode(back, "UTF-8")); } catch (Exception ignored) {}
            }));
        }

        /** 🚪 התנתקות – גם רק עם הקוד */
        @JavascriptInterface public void logout() {
            runOnUiThread(() -> askPin(() -> {
                CookieManager.getInstance().removeAllCookies(v -> { CookieManager.getInstance().flush(); web.loadUrl(page); });
            }));
        }

        /** שמות השירים (oEmbed של יוטיוב – בלי מפתח). מחזיר ל-window.gotTitles({id:title}) */
        @JavascriptInterface public void titles(final String idsJson) {
            new Thread(() -> {
                JSONObject out = new JSONObject();
                try {
                    JSONArray a = new JSONArray(idsJson);
                    for (int i = 0; i < a.length(); i++) {
                        String id = a.optString(i, "");
                        if (!id.matches("[A-Za-z0-9_-]{6,20}")) continue;
                        try {
                            HttpURLConnection c = (HttpURLConnection) new URL("https://www.youtube.com/oembed?format=json&url=" +
                                URLEncoder.encode("https://www.youtube.com/watch?v=" + id, "UTF-8")).openConnection();
                            c.setConnectTimeout(8000); c.setReadTimeout(8000);
                            if (c.getResponseCode() == 200) {
                                StringBuilder sb = new StringBuilder();
                                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) { String l; while ((l = r.readLine()) != null) sb.append(l); }
                                out.put(id, new JSONObject(sb.toString()).optString("title", ""));
                            }
                            c.disconnect();
                        } catch (Exception ignored) {}
                        if ((i + 1) % 10 == 0 || i == a.length() - 1) {
                            final String js = out.toString();
                            runOnUiThread(() -> web.evaluateJavascript("window.gotTitles&&gotTitles(" + js + ")", null));
                        }
                    }
                } catch (Exception ignored) {}
            }).start();
        }

        @JavascriptInterface public void close() { runOnUiThread(SongsActivity.this::finish); }
    }

    @Override
    public void onBackPressed() {
        if (fullView != null) { exitFull(); return; }
        if (loginMode) { loginMode = false; web.loadUrl(page); return; }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        try { web.destroy(); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
