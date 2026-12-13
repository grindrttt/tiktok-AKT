package akt.studio.tiktok;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteException;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class MainActivity extends Activity {
    static final String DEFAULT_TABS = "now,collection,add,glyphs,settings";
    private enum Page { NOW, COLLECTION, GLYPHS, SETTINGS }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final FocusTimer timer = new FocusTimer();
    private final CollectionViewState collection = new CollectionViewState();
    private final Runnable tick = this::timerTick;
    private List<Clip> clips = Collections.emptyList();
    private AppPrefs prefs;
    private ClipStore store;
    private LegacyMigration migration;
    private BackupTransfer transfer;
    private AktUi ui;
    private GlyphScreen glyph;
    private Page page = Page.NOW;
    private boolean foreground;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = new AppPrefs(this);
        store = new ClipStore(this);
        migration = new LegacyMigration(this, prefs, store);
        transfer = new BackupTransfer(this);
        if (saved != null) restoreScreen(saved);
        else {
            ModState state = new ModState(this);
            String start = state.value("navigation.start");
            if (start.equals("Коллекция") && state.tabs().contains("collection")) page = Page.COLLECTION;
            if (start.equals("Глифы") && state.tabs().contains("glyphs")) page = Page.GLYPHS;
            if (start.equals("Настройки")) page = Page.SETTINGS;
        }
        if (prefs.data.getInt("timer-boot", -2) == bootCount()) {
            timer.restore(prefs.lastDuration(), prefs.data.getLong("timer-end", 0), SystemClock.elapsedRealtime());
        }
        refreshData();
        applyTheme();
        migration.start(count -> {
            if (count == 0) return;
            refreshData();
            render();
            message("Перенесено из предыдущей версии: " + count);
        });
        if (saved == null) sharedIntent(getIntent());
    }

    private void restoreScreen(Bundle saved) {
        page = Page.values()[saved.getInt("page", Page.NOW.ordinal())];
        collection.filter = CollectionViewState.Filter.values()[saved.getInt("filter", 0)];
        collection.sort = CollectionViewState.Sort.values()[saved.getInt("sort", 0)];
        collection.query = saved.getString("query", "");
        collection.tag = saved.getString("tag", "");
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("page", page.ordinal());
        state.putInt("filter", collection.filter.ordinal());
        state.putInt("sort", collection.sort.ordinal());
        state.putString("query", collection.query);
        state.putString("tag", collection.tag);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        sharedIntent(intent);
    }

    private void sharedIntent(Intent intent) {
        if (!Intent.ACTION_SEND.equals(intent.getAction())) return;
        ClipLink link = ClipLink.fromText(intent.getCharSequenceExtra(Intent.EXTRA_TEXT));
        if (link == null) {
            message("В отправленном тексте нет подходящей ссылки TikTok.");
            return;
        }
        Clip existing = findClip(link.key);
        new ClipEditor(this, ui).show(existing, link);
    }

    void applyTheme() {
        ui = AktUi.withState(this, new ModState(this));
        Window window = getWindow();
        window.setStatusBarColor(ui.background);
        window.setNavigationBarColor(ui.background);
        window.getDecorView().setSystemUiVisibility(ui.dark ? 0
            : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        render();
    }

    private void render() {
        LinearLayout root = ui.column();
        root.setBackgroundColor(ui.background);
        root.setFocusableInTouchMode(true);
        ui.stack(root, brandBar(), 0);
        View screen;
        glyph = null;
        switch (page) {
            case COLLECTION:
                screen = new CollectionScreen(this, ui, collection, clips).view();
                break;
            case GLYPHS:
                glyph = new GlyphScreen(this, ui, prefs, timer);
                screen = glyph.studio();
                break;
            case SETTINGS:
                screen = new SettingsScreen(this, ui, prefs).view();
                break;
            default:
                glyph = new GlyphScreen(this, ui, prefs, timer);
                int queued = 0;
                for (Clip clip : clips) if (!clip.watched) queued++;
                screen = glyph.now(clips.size(), queued);
        }
        root.addView(screen, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout.LayoutParams dock = new LinearLayout.LayoutParams(-1, -2);
        dock.setMargins(ui.dp(10), ui.dp(3), ui.dp(10), ui.dp(8));
        root.addView(dockBar(), dock);
        ui.fitSystemBars(root);
        setContentView(root);
        root.requestFocus();
    }

    private LinearLayout brandBar() {
        LinearLayout bar = ui.row();
        bar.setBackground(ui.brandPanel());
        bar.setPadding(ui.dp(15), ui.dp(7), ui.dp(15), ui.dp(5));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.akt);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setBackground(ui.shape(ui.tint, 0x00000000, 9));
        icon.setClipToOutline(true);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        bar.addView(icon, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        TextView title = ui.heading(getString(R.string.app_name), 18);
        LinearLayout.LayoutParams words = new LinearLayout.LayoutParams(0, -2, 1);
        words.setMarginStart(ui.dp(9));
        bar.addView(title, words);
        TextView counter = ui.mono(getString(R.string.akt_version), ui.secondary);
        counter.setGravity(Gravity.END);
        bar.addView(counter);
        return bar;
    }

    private LinearLayout dockBar() {
        LinearLayout dock = ui.row();
        dock.setBackground(ui.dockPanel());
        ui.pad(dock, 4);
        for (String id : new ModState(this).tabs().split(",")) {
            View destination;
            switch (id) {
                case "now": destination = ui.navigation("Now", AktIcon.Shape.NOW, page == Page.NOW, false, () -> navigate(Page.NOW)); break;
                case "collection": destination = ui.navigation("Коллекция", AktIcon.Shape.COLLECTION, page == Page.COLLECTION, false, this::showCollection); break;
                case "add": destination = ui.navigation("Добавить", AktIcon.Shape.PLUS, false, true, this::addClip); break;
                case "glyphs": destination = ui.navigation("Глифы", AktIcon.Shape.GLYPH, page == Page.GLYPHS, false, this::showGlyphs); break;
                case "settings": destination = ui.navigation("Настройки", AktIcon.Shape.SETTINGS, page == Page.SETTINGS, false, () -> navigate(Page.SETTINGS)); break;
                default: continue;
            }
            ui.shareRow(dock, destination, dock.getChildCount() == 0 ? 0 : 2);
        }
        return dock;
    }

    private void navigate(Page target) {
        if (getCurrentFocus() != null) hideKeyboard(getCurrentFocus());
        page = target;
        render();
    }

    void showCollection() { navigate(Page.COLLECTION); }
    void showGlyphs() { navigate(Page.GLYPHS); }
    void addClip() { new ClipEditor(this, ui).show(null, null); }

    Clip findClip(String key) {
        for (Clip clip : clips) if (clip.link.key.equals(key)) return clip;
        return null;
    }

    private void refreshData() {
        try {
            clips = store.all();
        } catch (SQLiteException error) {
            message("Не удалось прочитать коллекцию AKT.");
        }
    }

    boolean saveClip(Clip clip, boolean added) {
        try {
            store.save(clip, added);
            refreshData();
            render();
            if (added && prefs.pulse() && glyph != null) glyph.animate(GlyphEngine.Signal.SAVED);
            message(added ? "Ролик сохранён." : "Запись обновлена.");
            return true;
        } catch (android.database.sqlite.SQLiteConstraintException error) {
            refreshData();
            message("Эта ссылка уже есть в коллекции.");
            return false;
        } catch (SQLiteException error) {
            message(clips.size() >= ClipStore.CAPACITY ? "Коллекция достигла 5000 записей." : "Сохранение не удалось.");
            return false;
        }
    }

    void showClip(Clip clip) {
        List<String> options = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (clip.link.canEmbed()) addAction(options, actions, "Смотреть в AKT", () -> play(clip));
        addAction(options, actions, "Открыть в TikTok", () -> PlayerActivity.openInTikTok(this, clip.link));
        addAction(options, actions, "Изменить название или заметку", () -> new ClipEditor(this, ui).show(clip, null));
        addAction(options, actions, clip.pinned ? "Убрать из избранного" : "В избранное",
            () -> saveClip(clip.withPinned(!clip.pinned, System.currentTimeMillis()), false));
        addAction(options, actions, clip.watched ? "Вернуть в список просмотра" : "Отметить просмотренным",
            () -> saveClip(clip.withWatched(!clip.watched, System.currentTimeMillis()), false));
        addAction(options, actions, "Скопировать ссылку", () -> copy(clip.link));
        addAction(options, actions, "Поделиться ссылкой", () -> share(clip.link));
        addAction(options, actions, "Убрать из коллекции", () -> confirmRemoval(clip));
        ui.alert().setTitle(clip.displayTitle()).setItems(options.toArray(new String[0]), (dialog, index) -> actions.get(index).run())
            .setNegativeButton("Закрыть", null).show();
    }

    private static void addAction(List<String> labels, List<Runnable> actions, String label, Runnable action) {
        labels.add(label);
        actions.add(action);
    }

    private void play(Clip clip) {
        startActivity(new Intent(this, PlayerActivity.class).putExtra("url", clip.link.url));
    }

    private void copy(ClipLink link) {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("TikTok", link.url));
            if (android.os.Build.VERSION.SDK_INT <= 32) message("Ссылка скопирована.");
        }
    }

    private void share(ClipLink link) {
        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link.url);
        startActivity(Intent.createChooser(share, "Поделиться ссылкой"));
    }

    private void confirmRemoval(Clip clip) {
        ui.alert().setTitle("Убрать запись из коллекции?").setMessage(clip.displayTitle())
            .setNegativeButton("Отмена", null).setPositiveButton("Убрать", (dialog, which) -> {
                try {
                    if (store.remove(clip.link.key)) {
                        refreshData();
                        render();
                        message("Запись убрана из коллекции.");
                    }
                } catch (SQLiteException error) {
                    message("Удалить запись не удалось.");
                }
            }).show();
    }

    void startTimer(int seconds) {
        timer.start(seconds, SystemClock.elapsedRealtime());
        prefs.lastDuration(seconds);
        persistTimer();
        handler.removeCallbacks(tick);
        timerTick();
    }

    void stopTimer() {
        timer.stop();
        handler.removeCallbacks(tick);
        persistTimer();
        if (glyph != null) glyph.refresh();
        message("Таймер остановлен.");
    }

    private void timerTick() {
        if (timer.finishIfDue(SystemClock.elapsedRealtime())) {
            persistTimer();
            if (glyph != null) glyph.animate(GlyphEngine.Signal.DONE);
            message("Время вышло.");
        }
        if (glyph != null) glyph.refresh();
        if (timer.running() && foreground) handler.postDelayed(tick, 160L);
    }

    private void persistTimer() {
        prefs.data.edit().putInt("timer-boot", bootCount()).putLong("timer-end", timer.deadline()).apply();
    }

    private int bootCount() {
        return Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    void chooseExport() { openPicker(BackupTransfer.exportIntent(), BackupTransfer.EXPORT); }
    void chooseImport() { openPicker(BackupTransfer.importIntent(), BackupTransfer.IMPORT); }

    private void openPicker(Intent intent, int request) {
        try {
            startActivityForResult(intent, request);
        } catch (ActivityNotFoundException error) {
            message("На этом устройстве нет файлового менеджера для этой операции.");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || request != BackupTransfer.IMPORT && request != BackupTransfer.EXPORT) return;
        Uri location = data.getData();
        if (location == null) return;
        transfer.run(request, location, (count, text) -> {
            if (isDestroyed() || isFinishing()) return;
            if (request == BackupTransfer.IMPORT && count > 0) {
                refreshData();
                render();
            }
            message(text);
        });
    }

    void hideKeyboard(View view) {
        InputMethodManager keyboard = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(view.getWindowToken(), 0);
        view.clearFocus();
    }

    void message(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        if (page == Page.SETTINGS) applyTheme();
        timerTick();
    }

    @Override protected void onPause() {
        foreground = false;
        handler.removeCallbacks(tick);
        super.onPause();
    }

    @Override public void onBackPressed() {
        if (page == Page.NOW) super.onBackPressed();
        else navigate(new ModState(this).tabs().contains("now") ? Page.NOW : Page.SETTINGS == page ? Page.NOW : Page.SETTINGS);
    }

    @Override protected void onDestroy() {
        migration.close();
        store.close();
        super.onDestroy();
    }
}
