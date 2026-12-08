package com.promusic.android;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.lang.ref.WeakReference;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String START_URL = "https://promusic-six.vercel.app";
    private static final int FILE_PICKER_REQUEST = 4102;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 4103;

    private WebView webView;
    private ValueCallbackHolder fileCallback;
    private static WeakReference<WebView> activeWebView = new WeakReference<>(null);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(android.graphics.Color.rgb(5, 11, 24));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(5, 11, 24));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);

        FrameLayout root = new FrameLayout(this);
        webView = new WebView(this);
        webView.setBackgroundColor(android.graphics.Color.rgb(5, 11, 24));
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        configureWebView();
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));

        TextView splash = new TextView(this);
        splash.setText("PROMUSIC");
        splash.setTextColor(android.graphics.Color.WHITE);
        splash.setTextSize(27);
        splash.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        splash.setLetterSpacing(0.22f);
        splash.setGravity(Gravity.CENTER);
        splash.setBackgroundColor(android.graphics.Color.rgb(5, 11, 24));
        root.addView(splash, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        activeWebView = new WeakReference<>(webView);
        requestNotificationPermissionIfNeeded();

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                injectPlaybackBridge(view);
                splash.animate().alpha(0f).setDuration(180).withEndAction(() -> root.removeView(splash)).start();
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                if ("https".equals(scheme) || "http".equals(scheme)) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) { }
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, android.webkit.ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) fileCallback.callback.onReceiveValue(null);
                fileCallback = new ValueCallbackHolder(callback);
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(intent, FILE_PICKER_REQUEST);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(START_URL);
        }
    }

    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setLoadsImagesAutomatically(true);
        settings.setBlockNetworkImage(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setDefaultTextEncodingName("UTF-8");
        settings.set offscreenPreRaster(false);
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);
        webView.addJavascriptInterface(new MusicBridge(this), "AndroidPlayback");
        if (Build.VERSION.SDK_INT >= 26) {
            webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true);
        }
    }

    private void injectPlaybackBridge(WebView view) {
        String script = "(function(){"
            + "document.documentElement.classList.add('android-performance','promusic-native');"
            + "var a=document.getElementById('audioPlayer');if(!a||a.dataset.nativeBridge==='1')return;"
            + "a.dataset.nativeBridge='1';"
            + "function meta(){var t=document.getElementById('trackTitle');var r=document.getElementById('trackArtist');"
            + "return {title:t?(t.textContent||'PROMUSIC'):'PROMUSIC',artist:r?(r.textContent||''):''};}"
            + "function send(p){var m=meta();try{AndroidPlayback.onPlaybackChanged(m.title,m.artist,!!p);}catch(e){}}"
            + "a.addEventListener('play',function(){send(true);});"
            + "a.addEventListener('pause',function(){send(false);});"
            + "a.addEventListener('ended',function(){send(false);});"
            + "var target=document.getElementById('trackTitle');if(target&&window.MutationObserver){"
            + "new MutationObserver(function(){if(!a.paused)send(true);}).observe(target,{childList:true,subtree:true,characterData:true});}"
            + "if(!a.paused)send(true);"
            + "})();";
        view.evaluateJavascript(script, null);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION_REQUEST);
        }
    }

    static void dispatchPlaybackCommand(String command) {
        WebView view = activeWebView.get();
        if (view == null) return;
        String js;
        switch (command) {
            case "play":
                js = "document.getElementById('playBtn')?.click()";
                break;
            case "pause":
                js = "document.getElementById('playBtn')?.click()";
                break;
            case "next":
                js = "document.getElementById('nextBtn')?.click()";
                break;
            case "previous":
                js = "document.getElementById('prevBtn')?.click()";
                break;
            default:
                return;
        }
        view.post(() -> view.evaluateJavascript(js, null));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_PICKER_REQUEST && fileCallback != null) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    results = new Uri[count];
                    for (int i = 0; i < count; i++) results[i] = data.getClipData().getItemAt(i).getUri();
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            fileCallback.callback.onReceiveValue(results);
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else moveTaskToBack(true);
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) activeWebView = new WeakReference<>(null);
        if (fileCallback != null) {
            fileCallback.callback.onReceiveValue(null);
            fileCallback = null;
        }
        super.onDestroy();
    }

    private static class ValueCallbackHolder {
        final android.webkit.ValueCallback<Uri[]> callback;
        ValueCallbackHolder(android.webkit.ValueCallback<Uri[]> callback) { this.callback = callback; }
    }

    public static class MusicBridge {
        private final WeakReference<MainActivity> activity;
        MusicBridge(MainActivity activity) { this.activity = new WeakReference<>(activity); }

        @JavascriptInterface
        public void onPlaybackChanged(String title, String artist, boolean playing) {
            MainActivity owner = activity.get();
            if (owner == null) return;
            Intent intent = new Intent(owner, PlaybackService.class);
            intent.setAction(PlaybackService.ACTION_UPDATE);
            intent.putExtra(PlaybackService.EXTRA_TITLE, title);
            intent.putExtra(PlaybackService.EXTRA_ARTIST, artist);
            intent.putExtra(PlaybackService.EXTRA_PLAYING, playing);
            ContextCompat.startForegroundService(owner, intent);
        }
    }
}
