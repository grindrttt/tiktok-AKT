package akt.studio.tiktok;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Collections;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private static final String HOME = "https://akt.local/index.html";
    private static final String PC = "http://127.0.0.1:4178/";
    private static final String CSP = "default-src 'self'; frame-src https://www.tiktok.com; base-uri 'none'; form-action 'self'";
    private WebView web;
    private String pendingShare;
    private boolean loaded;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        pendingShare = sharedText(getIntent());
        web = new WebView(this);
        web.setBackgroundColor(0xfffff0dd);
        setContentView(web);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(false);
        settings.setUserAgentString(settings.getUserAgentString() + " AKT-Android/0.1");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if (!"akt.local".equals(url.getHost())) return null;
                String path = url.getPath();
                String mime = mimeType(path);
                if (!"https".equals(url.getScheme()) || mime == null) return missing();
                try {
                    return new WebResourceResponse(mime, "image/png".equals(mime) ? null : "UTF-8", 200, "OK",
                        Collections.singletonMap("Content-Security-Policy", CSP), getAssets().open(path.substring(1)));
                } catch (IOException error) {
                    return missing();
                }
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                Uri url = request.getUrl();
                if (HOME.equals(url.toString())) return false;
                if (PC.equals(url.toString())) return !request.hasGesture();
                String host = url.getHost();
                if ("https".equals(url.getScheme()) && ("www.tiktok.com".equals(host) || "tiktok.com".equals(host)
                        || "m.tiktok.com".equals(host) || "vm.tiktok.com".equals(host) || "vt.tiktok.com".equals(host))) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, url));
                    } catch (ActivityNotFoundException error) {
                        Toast.makeText(MainActivity.this, "Не найдено приложение для открытия ссылки", Toast.LENGTH_SHORT).show();
                    }
                }
                return true;
            }

            @Override public void onPageStarted(WebView view, String url, Bitmap icon) {
                loaded = false;
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (HOME.equals(url) || PC.equals(url)) {
                    loaded = true;
                    deliverShare();
                }
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && PC.equals(request.getUrl().toString())) {
                    Toast.makeText(MainActivity.this, "Проверьте сервер на ПК и проброс порта через ADB", Toast.LENGTH_LONG).show();
                    view.loadUrl(HOME);
                }
            }
        });
        web.loadUrl(HOME);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        pendingShare = sharedText(intent);
        deliverShare();
    }

    private void deliverShare() {
        if (!loaded || pendingShare == null) return;
        String argument = JSONObject.quote(pendingShare);
        web.evaluateJavascript("if (window.aktShare) window.aktShare(" + argument + "); else window.aktIncoming = " + argument, null);
        pendingShare = null;
    }

    private static String sharedText(Intent intent) {
        if (!Intent.ACTION_SEND.equals(intent.getAction())) return null;
        CharSequence value = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        return value == null ? null : value.subSequence(0, Math.min(8192, value.length())).toString();
    }

    private static String mimeType(String path) {
        if (path == null) return null;
        switch (path) {
            case "/index.html": return "text/html";
            case "/style.css": return "text/css";
            case "/akt.png": return "image/png";
            case "/app.js":
            case "/glyph.js":
            case "/clips.mjs": return "text/javascript";
            default: return null;
        }
    }

    private static WebResourceResponse missing() {
        return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
    }
}
