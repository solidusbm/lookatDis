package net.sastx.lookatdis;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** One full-screen WebView showing lookatDis's /dis/[screenId] page on a Fire TV Stick (2026-12-19).
 *  Why an app and not the Silk browser: a web page cannot hold a Fire TV awake (the shop's sticks slept or ran the
 *  screensaver mid-service), and a browser neither starts at boot nor stays in front. The window's KEEP_SCREEN_ON flag is a
 *  real wake lock the OS honours, BootReceiver brings the sign up after a power cycle, and HomeGuardService covers the Fire
 *  TV home screen whenever it shows.
 *  The screen id is remembered in prefs. Set it from the remote (Menu key → setup page) or over adb:
 *      adb shell am start -n net.sastx.lookatdis/.MainActivity --es screen front-counter [--es base https://host]
 *  Pages: the live /dis page; assets/setup.html when no screen is set, the screen is unknown (HTTP 404) or Menu is pressed;
 *  assets/offline.html while the server cannot be reached (retried every 20 s). The live page is reloaded every 6 h to shed
 *  whatever the WebView accumulates over days of crossfades. */
public class MainActivity extends Activity {
    static final String DEFAULT_BASE = "https://lookatdis.sastx.net";
    static final long RETRY_MS = 20_000, REFRESH_MS = 6 * 60 * 60_000L;
    static volatile MainActivity front;

    WebView web; SharedPreferences prefs; final Handler h = new Handler(Looper.getMainLooper());
    enum Page { DISPLAY, SETUP, OFFLINE }
    Page page = Page.SETUP; String setupError = null;
    final Runnable retry = this::show;
    final Runnable refresh = () -> { if (page == Page.DISPLAY) web.reload(); scheduleRefresh(); };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("lookatdis", MODE_PRIVATE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);   // the point of the whole app
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT); s.setLoadWithOverviewMode(true); s.setUseWideViewPort(true);
        web.addJavascriptInterface(new Bridge(), "lookatdis");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl(); String host = Uri.parse(base()).getHost();
                return !("file".equals(u.getScheme()) || (host != null && host.equals(u.getHost())));  // stay on our server
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame() && page == Page.DISPLAY) offline();
            }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
                if (page != Page.DISPLAY) return;
                String path = r.getUrl().getPath() == null ? "" : r.getUrl().getPath();
                // /dis/<id> itself answers 200 for any id; only the page's own fetch of /api/display/<id> says 404
                if (!r.isForMainFrame() && path.startsWith("/api/display/") && e.getStatusCode() == 404)
                    setup("No screen called “" + screen() + "” on " + base() + ". Check the id under Screens in /admin.");
                else if (r.isForMainFrame() && e.getStatusCode() >= 500) offline();
            }
        });
        setContentView(web);
        handleIntent(getIntent());
        scheduleRefresh();
    }

    String base() { return prefs.getString("base", DEFAULT_BASE); }
    String screen() { return prefs.getString("screen", ""); }

    void handleIntent(Intent i) {
        if (i != null) {
            SharedPreferences.Editor e = prefs.edit(); boolean changed = false;
            String base = i.getStringExtra("base"), screen = i.getStringExtra("screen"), url = i.getStringExtra("url");
            if (base != null) { e.putString("base", base.replaceAll("/+$", "")); changed = true; }
            if (screen != null) { e.putString("screen", screen.trim()); changed = true; }
            if (url != null) {                                   // a full …/dis/<id> link splits into base + screen
                Uri u = Uri.parse(url); int at = url.indexOf("/dis/");
                if (at > 0) { e.putString("base", url.substring(0, at)); e.putString("screen", url.substring(at + 5).replaceAll("[/?#].*$", "")); changed = true; }
            }
            if (changed) e.apply();
        }
        show();
    }

    /** The live page, or the setup page when no screen is chosen yet. */
    void show() {
        h.removeCallbacks(retry);
        if (screen().isEmpty()) { setup(null); return; }
        page = Page.DISPLAY; setupError = null;
        web.loadUrl(base() + "/dis/" + Uri.encode(screen()));
    }
    void setup(String error) { page = Page.SETUP; setupError = error; h.removeCallbacks(retry); web.loadUrl("file:///android_asset/setup.html"); }
    void offline() { page = Page.OFFLINE; web.loadUrl("file:///android_asset/offline.html"); h.removeCallbacks(retry); h.postDelayed(retry, RETRY_MS); }
    void scheduleRefresh() { h.removeCallbacks(refresh); h.postDelayed(refresh, REFRESH_MS); }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handleIntent(i); }
    @Override protected void onResume() {
        super.onResume(); front = this;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        if (page == Page.OFFLINE) show();                      // try the server again whenever we come back
    }
    @Override protected void onPause() { if (front == this) front = null; super.onPause(); }
    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); web.destroy(); super.onDestroy(); }

    /** Menu (the ≡ key) opens the setup page; Back leaves it again. Back on the sign itself does nothing: there is nothing
     *  behind it that a shop TV should ever show. */
    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU) { if (page == Page.SETUP && !screen().isEmpty()) show(); else setup(null); return true; }
        if (code == KeyEvent.KEYCODE_BACK) { if (page == Page.SETUP && !screen().isEmpty()) show(); return true; }
        return super.onKeyDown(code, e);
    }

    /** window.lookatdis, used by setup.html and offline.html. */
    class Bridge {
        @JavascriptInterface public String base() { return MainActivity.this.base(); }
        @JavascriptInterface public String screen() { return MainActivity.this.screen(); }
        @JavascriptInterface public String error() { return setupError == null ? "" : setupError; }
        @JavascriptInterface public String version() { return "0.1"; }
        @JavascriptInterface public boolean guardOn() { return HomeGuardService.running; }
        @JavascriptInterface public long guardPausedFor() { return Math.max(0, HomeGuardService.pausedUntil - System.currentTimeMillis()); }
        @JavascriptInterface public void setScreen(String id) {
            prefs.edit().putString("screen", id == null ? "" : id.trim()).apply(); runOnUiThread(MainActivity.this::show);
        }
        @JavascriptInterface public void setBase(String url) {
            if (url == null || url.trim().isEmpty()) url = DEFAULT_BASE;
            prefs.edit().putString("base", url.trim().replaceAll("/+$", "")).apply(); runOnUiThread(MainActivity.this::show);
        }
        @JavascriptInterface public void reload() { runOnUiThread(MainActivity.this::show); }
        /** Let the Fire TV home screen through for a while (Settings, Wi-Fi, updates), then go there. */
        @JavascriptInterface public void pauseGuard(int minutes) {
            HomeGuardService.pausedUntil = System.currentTimeMillis() + minutes * 60_000L;
            runOnUiThread(() -> {
                try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (Exception ex) { }
            });
        }
        @JavascriptInterface public void settings() {
            HomeGuardService.pausedUntil = System.currentTimeMillis() + 10 * 60_000L;
            runOnUiThread(() -> { try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ex) { } });
        }
    }
}
