package akt.studio.tiktok;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;

public final class PlayerActivity extends Activity {
    private static final String EMBED_ORIGIN = "https://www.tiktok.com";
    private static final String LOCAL_ORIGIN = "https://appassets.androidplatform.net";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::poll;
    private WebView player;
    private LinearLayout root, chrome;
    private TextView status;
    private ClipLink link;
    private String author;
    private AktUi ui;
    private ModState state;
    private SegmentControls segments;
    private Button retry;
    private final JSONObject manual = new JSONObject();
    private long position, duration, abStart = -1, abEnd = -1, requestedAt, restorePosition;
    private boolean foreground, ready, restoreApplied, firstPlayback, loggedError;
    private int playerState = -1;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        link = ClipLink.parse(getIntent().getStringExtra("url"));
        if (link == null || !link.canEmbed()) {
            finish();
            return;
        }
        author = author(link);
        state = new ModState(this);
        ui = AktUi.withState(this, state);
        if (saved != null) {
            restorePosition = saved.getLong("position");
            abStart = saved.getLong("abStart", -1);
            abEnd = saved.getLong("abEnd", -1);
            for (String key : new String[]{"layout.clean", "segments.disabled", "network.indicator"}) {
                String value = saved.getString(key);
                if (value != null) ModState.putObj(manual, key, value);
            }
        } else if (active("player.resume") && !privateMode()) restorePosition = history().getLong(link.key, 0);
        root = ui.column();
        root.setBackgroundColor(ui.background);
        ui.pad(root, 12);
        LinearLayout controls = ui.row();
        ui.shareRow(controls, ui.button("Назад", false, this::finish), 0);
        ui.shareRow(controls, ui.button("Быстрые действия", true, this::quick), 6);
        ui.stack(root, controls, 0);
        status = ui.text("", 14, ui.secondary);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.stack(root, status, 5);
        retry = ui.button("Повторить загрузку", false, this::open);
        ui.stack(root, retry, 4);
        retry.setVisibility(View.GONE);
        ui.fitSystemBars(root);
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
        viewport.bottomMargin = ui.dp(4);
        root.addView(player, viewport);
        chrome = ui.column();
        segments = new SegmentControls(ui, state, "tiktok", lastId(link), author, this::seek, () -> {});
        ui.stack(chrome, segments.view, 0);
        LinearLayout localActions = ui.row();
        ui.shareRow(localActions, ui.button("A–B", false, this::ab), 0);
        ui.shareRow(localActions, ui.button("Ссылка и время", false, this::copyTime), 5);
        ui.stack(chrome, localActions, 3);
        android.widget.ScrollView scroll = ui.scroll(chrome);
        scroll.setFillViewport(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, ui.dp(170)));
        visibility();
        configurePlayer();
        open();
    }

    private boolean active(String key) { return "true".equals(state.effective(key, author, manual).value); }
    private boolean privateMode() { return state.enabled("privacy.private"); }
    private SharedPreferences history() { return getSharedPreferences("akt-post-positions", MODE_PRIVATE); }

    private static String lastId(ClipLink link) {
        String path = Uri.parse(link.playerUrl()).getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static String author(ClipLink link) {
        String segment = Uri.parse(link.url).getPathSegments().get(0);
        return segment.startsWith("@") ? segment.substring(1) : null;
    }

    private void open() {
        if (player == null) return;
        if (state.enabled("privacy.pause")) {
            status.setText("Пауза сети AKT · новые открытия плеера остановлены");
            retry.setVisibility(View.VISIBLE);
            return;
        }
        ready = restoreApplied = firstPlayback = loggedError = false;
        playerState = -1;
        duration = position = 0;
        requestedAt = android.os.SystemClock.elapsedRealtime();
        retry.setVisibility(View.GONE);
        status.setText("Открывается публичный пост TikTok…");
        AktJournal.network("запрос на открытие");
        player.loadDataWithBaseURL(LOCAL_ORIGIN + "/akt/player", wrapper(lastId(link)),
            "text/html", "UTF-8", null);
    }

    private static String wrapper(String id) {
        ModState.require(id.matches("[0-9]{1,32}"), "Некорректный ID поста");
        return "<!doctype html><html lang='ru'><head><meta charset='utf-8'>"
            + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>html,body{height:100%;margin:0;background:#181411}iframe{display:block;width:100%;height:100%;border:0}</style>"
            + "</head><body><script>"
            + "const origin='" + EMBED_ORIGIN + "', frame=document.createElement('iframe');"
            + "frame.title='Публичный пост TikTok';frame.allow='fullscreen';"
            + "const playback={ready:false,t:0,d:0,state:-1,error:false};"
            + "function bounded(v){return typeof v==='number'&&Number.isFinite(v)&&v>=0&&v<=86400;}"
            + "window.aktRead=()=>playback;"
            + "window.aktCommand=(type,value)=>{"
            + "if(!['play','pause','seekTo'].includes(type))return;"
            + "frame.contentWindow.postMessage({'x-tiktok-player':true,type,value},origin);};"
            + "window.addEventListener('message',e=>{"
            + "if(e.origin!==origin||e.source!==frame.contentWindow||!e.data||e.data['x-tiktok-player']!==true)return;"
            + "const {type,value}=e.data;"
            + "if(type==='onPlayerReady')playback.ready=true;"
            + "if(type==='onStateChange'&&[-1,0,1,2,3].includes(value))playback.state=value;"
            + "if(type==='onCurrentTime'&&value&&bounded(value.currentTime)&&bounded(value.duration)){"
            + "playback.t=Math.min(value.currentTime,value.duration);playback.d=value.duration;}"
            + "if(type==='onPlayerError'||type==='onError')playback.error=true;"
            + "});frame.src=origin+'/player/v1/" + id + "?rel=0&loop=0';"
            + "document.body.append(frame);</script></body></html>";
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
        CookieManager.getInstance().setAcceptThirdPartyCookies(player, false);
        player.setWebChromeClient(new WebChromeClient());
        player.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) {
                    String scheme = request.getUrl().getScheme();
                    return !"https".equals(scheme) && !"about".equals(scheme);
                }
                ClipLink destination = ClipLink.parse(request.getUrl().toString());
                if (request.hasGesture() && destination != null) openInTikTok(PlayerActivity.this, destination);
                return true;
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (embedDocument(request)) playbackError();
            }

            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse error) {
                if (embedDocument(request)) playbackError();
            }
        });
    }

    private boolean embedDocument(WebResourceRequest request) {
        Uri location = request.getUrl();
        return "www.tiktok.com".equals(location.getHost()) && ("/player/v1/" + lastId(link)).equals(location.getPath());
    }

    private void poll() {
        if (!foreground || player == null) return;
        if (requestedAt > 0 && !ready && !loggedError && android.os.SystemClock.elapsedRealtime() - requestedAt > 15_000L)
            playbackError();
        if (requestedAt > 0) player.evaluateJavascript("window.aktRead?window.aktRead():null", result -> {
            if (!foreground || result == null || result.equals("null")) return;
            try {
                JSONObject playback = new JSONObject(result);
                if (playback.optBoolean("error")) { playbackError(); return; }
                if (!ready && playback.optBoolean("ready")) {
                    ready = true;
                    loggedError = false;
                    retry.setVisibility(View.GONE);
                    status.setText("Публичный пост · Embed Player");
                    AktJournal.network("плеер готов");
                }
                int previous = playerState;
                playerState = playback.optInt("state", -1);
                long length = Math.round(playback.optDouble("d", 0) * 1000);
                if (length > 0) {
                    duration = length;
                    position = Math.round(playback.optDouble("t", 0) * 1000);
                    if (!restoreApplied && active("player.resume") && !privateMode() && restorePosition > 0 && restorePosition < duration) {
                        seek(restorePosition);
                        position = restorePosition;
                        restoreApplied = true;
                        restorePosition = 0;
                    }
                    if (loopActive() && playerState == 1 && position >= abEnd) seek(abStart);
                    if (previous != 0 && playerState == 0 && !active("player.stop")) {
                        if (loopActive()) { seek(abStart); command("play", 0); }
                        else if (active("player.loop")) { seek(0); command("play", 0); }
                    }
                    segments.update(position, duration, loopActive() || active("segments.disabled"), playerState == 1);
                }
                if (playerState == 1 && !firstPlayback) {
                    firstPlayback = true;
                    AktJournal.network("воспроизведение началось через " + (android.os.SystemClock.elapsedRealtime() - requestedAt) + " мс");
                }
            } catch (org.json.JSONException ignored) { /* Wrapper is still loading. */ }
        });
        handler.postDelayed(tick, 160L);
    }

    private void playbackError() {
        if (loggedError) return;
        AktJournal.network("ошибка или тайм-аут готовности");
        loggedError = true;
        status.setText("Плеер не ответил. Можно повторить загрузку или открыть пост в TikTok.");
        retry.setVisibility(View.VISIBLE);
    }

    private void command(String action, double value) {
        if (player != null && ready) player.evaluateJavascript("if(window.aktCommand)window.aktCommand("
            + JSONObject.quote(action) + "," + value + ")", null);
    }

    private void seek(long value) { if (duration > 0) command("seekTo", Math.max(0, Math.min(value, duration)) / 1000.0); }
    private boolean loopActive() { return Engine.range(abStart, abEnd, duration); }

    private void ab() {
        if (duration <= 0) { status.setText("Дождитесь информации о длительности поста."); return; }
        LinearLayout form = ui.column();
        ui.pad(form, 12);
        android.widget.EditText a = ui.input("A в секундах", abStart < 0 ? "0" : Double.toString(abStart / 1000.0), 12, 1);
        android.widget.EditText b = ui.input("B в секундах", abEnd < 0 ? Double.toString(Math.min(duration, 5000) / 1000.0) : Double.toString(abEnd / 1000.0), 12, 1);
        ui.stack(form, a, 3);
        ui.stack(form, b, 3);
        android.app.AlertDialog dialog = ui.alert().setTitle("Повтор A–B").setView(form).setNegativeButton("Отмена", null)
            .setNeutralButton("Выключить", (d, w) -> { abStart = abEnd = -1; })
            .setPositiveButton("Применить", null).show();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                long first = Engine.time(a.getText().toString()), last = Engine.time(b.getText().toString());
                ModState.require(Engine.range(first, last, duration), "A должно быть раньше B в пределах поста");
                abStart = first; abEnd = last;
                seek(first);
                dialog.dismiss();
            } catch (IllegalArgumentException ex) { b.setError(ex.getMessage()); }
        });
    }

    private void visibility() { if (chrome != null) ((View) chrome.getParent()).setVisibility(active("layout.clean") ? View.GONE : View.VISIBLE); }

    private void copyTime() {
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Ссылка и время",
            link.url + "\n" + SegmentControls.seconds(position)));
        status.setText("Ссылка и время скопированы отдельными строками");
    }

    private void quick() {
        java.util.List<String> keys = new java.util.ArrayList<>(), labels = new java.util.ArrayList<>();
        java.util.List<String> known = java.util.Arrays.asList(ModState.DEFAULT_QUICK.split(","));
        for (String key : state.quick().split(",")) if (known.contains(key)) {
            keys.add(key);
            labels.add(ModActivity.QUICK_LABELS[known.indexOf(key)]);
        }
        keys.add("restore");
        labels.add("Показать элементы");
        keys.add("original");
        labels.add("Открыть в TikTok");
        ui.alert().setTitle("Быстрые действия").setItems(labels.toArray(new String[0]), (d, i) -> {
            switch (keys.get(i)) {
                case "profile":
                    String[] profiles = state.profiles().toArray(new String[0]);
                    ui.alert().setTitle("Базовый профиль").setItems(profiles, (pick, choice) -> {
                        state.update("active", profiles[choice]);
                        visibility();
                        status.setText(state.profileSummary());
                    }).show();
                    break;
                case "clean":
                    ModState.putObj(manual, "layout.clean", Boolean.toString(!active("layout.clean")));
                    visibility();
                    break;
                case "speed":
                    status.setText("У Embed Player нет документированной команды скорости.");
                    break;
                case "segments":
                    ModState.putObj(manual, "segments.disabled", Boolean.toString(!active("segments.disabled")));
                    status.setText(active("segments.disabled") ? "Автопропуск приостановлен" : "Автопропуск восстановлен");
                    break;
                case "network":
                    status.setText("Плеер · www.tiktok.com. Домен доставки, качество и повторы недоступны"
                        + (playerState == 3 ? " · буферизация" : ""));
                    break;
                case "restore":
                    ModState.putObj(manual, "layout.clean", "false");
                    visibility();
                    break;
                default: openInTikTok(this, link);
            }
        }).setNegativeButton("Закрыть", null).show();
    }

    static void openInTikTok(Context context, ClipLink link) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link.url)));
        } catch (ActivityNotFoundException error) {
            Toast.makeText(context, "На этом устройстве нет приложения для открытия ссылки.", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("position", position);
        out.putLong("abStart", abStart);
        out.putLong("abEnd", abEnd);
        java.util.Iterator<String> keys = manual.keys();
        while (keys.hasNext()) { String key = keys.next(); out.putString(key, manual.optString(key)); }
    }

    @Override protected void onPause() {
        foreground = false;
        handler.removeCallbacks(tick);
        if (player != null) {
            command("pause", 0);
            player.onPause();
        }
        if (state != null && active("player.resume") && !privateMode() && duration > 0)
            history().edit().putLong(link.key, playerState == 0 ? 0 : position).apply();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        if (player != null) player.onResume();
        handler.post(tick);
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
