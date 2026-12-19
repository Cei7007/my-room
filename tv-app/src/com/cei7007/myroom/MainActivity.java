package com.cei7007.myroom;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

/**
 * My Room: a full-screen home screen for Google TV.
 * Shows the 3D room page and opens the real TV apps when a tile is picked.
 */
public class MainActivity extends Activity {

    static final String ROOM_URL = "https://cei7007.github.io/my-room/";
    static final String ROOM_HOST = "cei7007.github.io";

    // website host -> Google TV app package
    static final String[][] APPS = {
        {"youtube.com",  "com.google.android.youtube.tv"},
        {"youtu.be",     "com.google.android.youtube.tv"},
        {"netflix.com",  "com.netflix.ninja"},
        {"hulu.com",     "com.hulu.livingroomplus"},
        {"spotify.com",  "com.spotify.tv.android"},
    };

    // Runs on every page load: sends link clicks and window.open to the app instead of the browser.
    static final String SHIM =
        "(function(){if(window.__myRoomShim)return;window.__myRoomShim=1;" +
        "document.documentElement.dataset.device='tv-app';" +
        "document.addEventListener('click',function(e){" +
        "var a=e.target&&e.target.closest&&e.target.closest('a[href]');" +
        "if(!a)return;var h=a.href||'';" +
        "if(/^https?:/i.test(h)&&h.indexOf(location.origin)!==0){e.preventDefault();e.stopImmediatePropagation();MyRoomTV.open(h);}" +
        "},true);" +
        "window.open=function(u){if(u)MyRoomTV.open(String(u));return null;};" +
        "})();";

    WebView web;
    final Handler ui = new Handler(Looper.getMainLooper());
    boolean offline = false;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0b0f17"));
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // keeps settings and tasks between visits
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(false);    // target=_blank stays in this view
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUserAgentString(s.getUserAgentString() + " MyRoomTV/1.0");

        web.addJavascriptInterface(new Bridge(), "MyRoomTV");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return handleUrl(req.getUrl().toString());
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(SHIM, null);
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame()) showOffline();
            }
        });

        setContentView(web);
        hideBars();
        web.loadUrl(ROOM_URL);
        web.requestFocus();
    }

    /** Returns true when the URL was handled here (an app was opened). */
    boolean handleUrl(String url) {
        Uri u = Uri.parse(url);
        String scheme = u.getScheme() == null ? "" : u.getScheme();
        if (scheme.equals("intent") || scheme.equals("market")) {
            try {
                startActivity(scheme.equals("intent")
                    ? Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                    : new Intent(Intent.ACTION_VIEW, u));
            } catch (Exception e) { toast("Can't open that"); }
            return true;
        }
        String host = u.getHost() == null ? "" : u.getHost().toLowerCase();
        if (host.equals(ROOM_HOST)) return false;
        for (String[] app : APPS) {
            if (host.equals(app[0]) || host.endsWith("." + app[0])) {
                openApp(app[1]);
                return true;
            }
        }
        return false; // anything else (weather, news) opens here; Back returns to the room
    }

    void openApp(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        }
        toast("That app isn't installed yet. Opening the Play Store.");
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) { toast("Play Store not found"); }
    }

    void showOffline() {
        offline = true;
        String html = "<html><body style='margin:0;background:#0b0f17;color:#dfe6f3;font-family:sans-serif;"
            + "display:flex;align-items:center;justify-content:center;height:100vh;text-align:center'>"
            + "<div><div style='font-size:34px;margin-bottom:12px'>My Room</div>"
            + "<div style='opacity:.7;font-size:20px'>Waiting for the internet&hellip; trying again.</div></div></body></html>";
        web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (offline) { offline = false; web.loadUrl(ROOM_URL); }
            }
        }, 8000);
    }

    void goHome() {
        String cur = web.getUrl();
        if (cur == null || !cur.startsWith(ROOM_URL)) web.loadUrl(ROOM_URL);
        web.requestFocus();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        goHome(); // Home pressed while My Room is the home screen
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) {
                String cur = web.getUrl();
                if (cur != null && cur.startsWith(ROOM_URL)) {
                    // on the room: Back acts like Escape (leaves the tour, closes panels)
                    web.evaluateJavascript("dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}))", null);
                } else if (web.canGoBack()) web.goBack();
                else goHome();
            }
            return true; // a home screen never closes on Back
        }
        // Menu or Settings key on the remote opens Google TV settings
        if ((e.getKeyCode() == KeyEvent.KEYCODE_MENU || e.getKeyCode() == KeyEvent.KEYCODE_SETTINGS)
                && e.getAction() == KeyEvent.ACTION_UP) {
            openSettings();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    void openSettings() {
        try { startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception ex) { toast("Can't open Settings"); }
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        web.resumeTimers();
        hideBars();
        web.requestFocus();
    }

    @Override
    protected void onPause() {
        // stop the 3D scene while another app is on screen
        web.onPause();
        web.pauseTimers();
        super.onPause();
    }

    @SuppressWarnings("deprecation")
    void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    void toast(final String msg) {
        ui.post(new Runnable() { @Override public void run() {
            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
        }});
    }

    /** What the room page can call as window.MyRoomTV */
    class Bridge {
        @JavascriptInterface public void open(final String url) {
            ui.post(new Runnable() { @Override public void run() {
                if (!handleUrl(url)) web.loadUrl(url);
            }});
        }
        @JavascriptInterface public void openApp(final String pkg) {
            ui.post(new Runnable() { @Override public void run() { MainActivity.this.openApp(pkg); }});
        }
        @JavascriptInterface public void openSettings() {
            ui.post(new Runnable() { @Override public void run() { MainActivity.this.openSettings(); }});
        }
        @JavascriptInterface public String version() { return "1.0"; }
    }
}
