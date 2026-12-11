package akt.studio.tiktok;

import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

final class LegacyMigration {
    private static final String OLD_ORIGIN = "https://akt.local/index.html";
    private static final String MARKER = "legacy-imported";
    private final MainActivity activity;
    private final AppPrefs prefs;
    private final ClipStore store;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView web;
    private final Runnable timeout = this::close;

    LegacyMigration(MainActivity activity, AppPrefs prefs, ClipStore store) {
        this.activity = activity;
        this.prefs = prefs;
        this.store = store;
    }

    void start(IntConsumer migrated) {
        if (prefs.data.getBoolean(MARKER, false)) return;
        File legacyWebView = new File(activity.getApplicationInfo().dataDir, "app_webview");
        if (!legacyWebView.isDirectory()) {
            markImported();
            return;
        }
        try {
            web = new WebView(activity);
        } catch (RuntimeException error) {
            activity.message("Для переноса старой коллекции нужен Android System WebView.");
            return;
        }
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setBlockNetworkLoads(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                if (web != view || !OLD_ORIGIN.equals(url)) return;
                view.evaluateJavascript("localStorage.getItem('akt-clips')", value -> {
                    if (web != view) return;
                    try {
                        int count = store.importUnique(decode(value));
                        markImported();
                        migrated.accept(count);
                    } catch (JSONException | android.database.sqlite.SQLiteException error) {
                        activity.message("Старую коллекцию перенести не удалось.");
                    } finally {
                        close();
                    }
                });
            }
        });
        handler.postDelayed(timeout, 7000L);
        web.loadDataWithBaseURL(OLD_ORIGIN, "<!doctype html><meta charset=utf-8>", "text/html", "UTF-8", OLD_ORIGIN);
    }

    private void markImported() {
        prefs.data.edit().putBoolean(MARKER, true).apply();
    }

    private static List<Clip> decode(String wrapped) throws JSONException {
        List<Clip> clips = new ArrayList<>();
        if (wrapped == null || "null".equals(wrapped)) return clips;
        Object value = new JSONTokener(wrapped).nextValue();
        if (!(value instanceof String)) throw new JSONException("Unexpected storage response");
        JSONArray legacy = new JSONArray((String) value);
        if (legacy.length() > ClipStore.CAPACITY) throw new JSONException("Invalid collection size");
        long now = System.currentTimeMillis();
        for (int i = 0; i < legacy.length(); i++) {
            JSONObject item = legacy.optJSONObject(i);
            if (item == null) continue;
            ClipLink link = ClipLink.parse(item.optString("url"));
            if (link != null) clips.add(new Clip(link, "", item.optString("note"), "", false, false, now - i, now - i));
        }
        return clips;
    }

    void close() {
        handler.removeCallbacks(timeout);
        if (web != null) {
            WebView disposed = web;
            web = null;
            disposed.stopLoading();
            disposed.destroy();
        }
    }
}
