package akt.studio.tiktok;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public final class PlayerActivity extends Activity {
    private WebView player;
    private TextView status;
    private ClipLink link;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        link = ClipLink.parse(getIntent().getStringExtra("url"));
        if (link == null || !link.canEmbed()) {
            finish();
            return;
        }
        AktUi ui = new AktUi(this, new AppPrefs(this).dark(this));
        LinearLayout root = ui.column();
        root.setBackgroundColor(ui.background);
        ui.pad(root, 12);
        LinearLayout controls = ui.row();
        ui.shareRow(controls, ui.button("Назад", false, this::finish), 0);
        ui.shareRow(controls, ui.button("Открыть в TikTok", true, () -> openInTikTok(this, link)), 8);
        ui.stack(root, controls, 0);
        status = ui.text("Загружается плеер TikTok…", 14, ui.secondary);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.stack(root, status, 8);
        setContentView(root);
        try {
            player = new WebView(this);
        } catch (RuntimeException error) {
            status.setText("Плеер требует Android System WebView. Пост можно открыть в TikTok.");
            return;
        }
        player.setBackgroundColor(0xff181411);
        LinearLayout.LayoutParams viewport = new LinearLayout.LayoutParams(-1, 0, 1);
        viewport.topMargin = ui.dp(8);
        root.addView(player, viewport);
        configurePlayer();
        player.loadUrl(link.playerUrl());
    }

    private void configurePlayer() {
        WebSettings settings = player.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportMultipleWindows(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        player.setWebChromeClient(new WebChromeClient());
        player.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                Uri url = request.getUrl();
                if (link.playerUrl().equals(url.toString())) return false;
                ClipLink destination = ClipLink.parse(url.toString());
                if (request.hasGesture() && destination != null) openInTikTok(PlayerActivity.this, destination);
                return true;
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (!link.playerUrl().equals(url)) return;
                if (status.getText().toString().startsWith("Загружается")) status.setText("Публичный пост TikTok");
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) showPlaybackError();
            }

            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse error) {
                if (request.isForMainFrame()) showPlaybackError();
            }
        });
    }

    private void showPlaybackError() {
        status.setText("Пост не загрузился. Можно открыть его в TikTok.");
    }

    static void openInTikTok(Context context, ClipLink link) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link.url)));
        } catch (ActivityNotFoundException error) {
            Toast.makeText(context, "На этом устройстве нет приложения для открытия ссылки.", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onPause() {
        super.onPause();
        if (player != null) player.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (player != null) player.onResume();
    }

    @Override protected void onDestroy() {
        if (player != null) {
            player.stopLoading();
            ((ViewGroup) player.getParent()).removeView(player);
            player.destroy();
            player = null;
        }
        super.onDestroy();
    }
}
