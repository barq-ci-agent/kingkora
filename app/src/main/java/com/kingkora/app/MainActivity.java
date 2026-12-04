package com.kingkora.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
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
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    static final String SITE = BuildConfig.SITE_URL;
    static final String VERSION_URL = "https://barq-ci-agent.github.io/kingkora/version.json";
    static final int VERSION_CODE = 2;
    static final int GREEN = Color.parseColor("#22c55e");
    static final int GREY = Color.parseColor("#94a3b8");
    static final String[] ROUTES = {"#/", "#/matches", "#/channels", "#/videos", "share"};
    static final String[] LABELS = {"الرئيسية", "المباريات", "القنوات", "الفيديو", "مشاركة"};
    static final String[] ICONS = {"\u2302", "\uD83D\uDCC5", "\uD83D\uDCFA", "\u25B6", "\u2197"};

    WebView web;
    ProgressBar bar;
    LinearLayout offline;
    FrameLayout root;
    LinearLayout nav;
    TextView[] tabs = new TextView[5];
    View customView;
    WebChromeClient.CustomViewCallback customCb;

    static final String INJECT =
        "(function(){if(window.__kk)return;window.__kk=1;"
        + "var s=document.createElement('style');"
        + "s.textContent='.bn{display:none!important}body{padding-bottom:12px!important}.hr .btn{display:none!important}';"
        + "document.head.appendChild(s);"
        + "navigator.share=function(o){o=o||{};KK.share(o.title||'',o.text||'',o.url||location.href);return Promise.resolve()};"
        + "navigator.canShare=function(){return true};"
        + "function r(){try{KK.hash(location.hash||'#/')}catch(e){}}"
        + "window.addEventListener('hashchange',r);r();})();";

    public class Bridge {
        @JavascriptInterface public void share(final String title, final String text, final String url) {
            runOnUiThread(new Runnable() { public void run() {
                StringBuilder sb = new StringBuilder();
                if (title != null && title.length() > 0) sb.append(title).append("\n");
                if (text != null && text.length() > 0) sb.append(text).append("\n");
                sb.append(url == null || url.length() == 0 ? SITE : url);
                sb.append("\n\nحمّل تطبيق كينج كورة: https://barq-ci-agent.github.io/kingkora/kingkora.apk");
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_SUBJECT, "كينج كورة");
                i.putExtra(Intent.EXTRA_TEXT, sb.toString());
                startActivity(Intent.createChooser(i, "مشاركة عبر"));
            } });
        }
        @JavascriptInterface public void hash(final String h) {
            runOnUiThread(new Runnable() { public void run() { select(h); } });
        }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#0b0f17"));
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0b0f17"));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0b0f17"));
        col.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));
        nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Color.parseColor("#141b29"));
        nav.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = (int) (6 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(ICONS[i] + "\n" + LABELS[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(11);
            t.setPadding(0, p, 0, p);
            t.setTextColor(GREY);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (idx == 4) { web.evaluateJavascript("KK.share(document.title,'',location.href)", null); return; }
                    web.loadUrl("javascript:location.hash='" + ROUTES[idx] + "'"); select(ROUTES[idx]); }
            });
            tabs[i] = t;
            nav.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        col.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        root.addView(bar, new FrameLayout.LayoutParams(-1, (int) (3 * getResources().getDisplayMetrics().density)));
        offline = new LinearLayout(this);
        offline.setOrientation(LinearLayout.VERTICAL);
        offline.setGravity(Gravity.CENTER);
        offline.setBackgroundColor(Color.parseColor("#0b0f17"));
        TextView msg = new TextView(this);
        msg.setText("لا يوجد اتصال بالإنترنت\nتأكد من الشبكة ثم حاول مرة أخرى");
        msg.setTextColor(Color.WHITE); msg.setGravity(Gravity.CENTER); msg.setTextSize(17);
        TextView retry = new TextView(this);
        retry.setText("إعادة المحاولة"); retry.setTextColor(Color.parseColor("#0b0f17"));
        retry.setTextSize(16); retry.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(); g.setColor(GREEN); g.setCornerRadius(40);
        retry.setBackground(g); retry.setPadding(80, 28, 80, 28);
        retry.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { offline.setVisibility(View.GONE); web.loadUrl(SITE); } });
        offline.addView(msg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.topMargin = 60;
        offline.addView(retry, lp);
        offline.setVisibility(View.GONE);
        root.addView(offline, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setUserAgentString(s.getUserAgentString().replace("; wv", "") + " KingKora/1.0");
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.addJavascriptInterface(new Bridge(), "KK");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String h = u.getHost() == null ? "" : u.getHost();
                if (h.equals(Uri.parse(SITE).getHost()) || h.endsWith("kingkora-tv.blogspot.com")) return false;
                String sc = u.getScheme() == null ? "" : u.getScheme();
                if (sc.equals("http") || sc.equals("https")) { openOverlay(u.toString()); return true; }
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) {}
                return true;
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap f) { v.evaluateJavascript(INJECT, null); }
            @Override public void onPageFinished(WebView v, String url) { v.evaluateJavascript(INJECT, null); }
            @Override public void onReceivedError(WebView v, android.webkit.WebResourceRequest r, android.webkit.WebResourceError e) {
                if (r.isForMainFrame()) offline.setVisibility(View.VISIBLE);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                bar.setProgress(p); bar.setVisibility(p >= 100 ? View.GONE : View.VISIBLE);
                v.evaluateJavascript(INJECT, null);
            }
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                if (customView != null) { cb.onCustomViewHidden(); return; }
                customView = view; customCb = cb;
                root.addView(view, new FrameLayout.LayoutParams(-1, -1));
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
                setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            }
            @Override public void onHideCustomView() { hideCustom(); }
        });
        web.loadUrl(SITE);
        select("#/");
        checkUpdate();
    }

    LinearLayout overlay;
    WebView ow;

    void openOverlay(String url) {
        if (overlay == null) {
            overlay = new LinearLayout(this);
            overlay.setOrientation(LinearLayout.VERTICAL);
            overlay.setBackgroundColor(Color.parseColor("#0b0f17"));
            overlay.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            LinearLayout top = new LinearLayout(this);
            top.setBackgroundColor(Color.parseColor("#141b29"));
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView x = new TextView(this);
            x.setText("\u2715  رجوع");
            x.setTextColor(Color.WHITE); x.setTextSize(16);
            x.setPadding(40, 32, 40, 32);
            x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeOverlay(); } });
            top.addView(x);
            overlay.addView(top, new LinearLayout.LayoutParams(-1, -2));
            ow = new WebView(this);
            WebSettings s = ow.getSettings();
            s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
            s.setMediaPlaybackRequiresUserGesture(false);
            CookieManager.getInstance().setAcceptThirdPartyCookies(ow, true);
            ow.setWebViewClient(new WebViewClient());
            ow.setWebChromeClient(web.getWebChromeClient());
            overlay.addView(ow, new LinearLayout.LayoutParams(-1, 0, 1f));
            root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        }
        overlay.setVisibility(View.VISIBLE);
        ow.loadUrl(url);
    }

    void closeOverlay() {
        if (overlay != null) { overlay.setVisibility(View.GONE); ow.loadUrl("about:blank"); }
    }

    void hideCustom() {
        if (customView == null) return;
        root.removeView(customView); customView = null;
        if (customCb != null) customCb.onCustomViewHidden();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }

    void select(String h) {
        int sel = -1;
        for (int i = 0; i < ROUTES.length; i++) {
            if (i == 0 ? (h.equals("#/") || h.equals("#") || h.isEmpty()) : h.startsWith(ROUTES[i])) sel = i;
        }
        for (int i = 0; i < 4; i++) tabs[i].setTextColor(i == sel ? GREEN : GREY);
    }

    void checkUpdate() {
        new Thread(new Runnable() { public void run() {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(VERSION_URL + "?t=" + System.currentTimeMillis()).openConnection();
                c.setConnectTimeout(6000); c.setReadTimeout(6000);
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder(); String l;
                while ((l = r.readLine()) != null) sb.append(l);
                org.json.JSONObject j = new org.json.JSONObject(sb.toString());
                final int code = j.getInt("versionCode");
                final String url = j.getString("url");
                if (code > VERSION_CODE) runOnUiThread(new Runnable() { public void run() {
                    if (isFinishing()) return;
                    new AlertDialog.Builder(MainActivity.this)
                        .setTitle("تحديث جديد").setMessage("يتوفر إصدار جديد من كينج كورة. حمّله الآن؟")
                        .setPositiveButton("تحميل", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } })
                        .setNegativeButton("لاحقًا", null).show();
                } });
            } catch (Exception e) { }
        } }).start();
    }

    @Override public void onBackPressed() {
        if (customView != null) { hideCustom(); return; }
        if (overlay != null && overlay.getVisibility() == View.VISIBLE) { if (ow.canGoBack()) ow.goBack(); else closeOverlay(); return; }
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
    @Override protected void onPause() { super.onPause(); web.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
}
