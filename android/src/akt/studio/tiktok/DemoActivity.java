package akt.studio.tiktok;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class DemoActivity extends Activity {
    static final String DEFAULT_BUTTONS = "play,next,previous,bookmark,description";
    private static final Engine.Sample[] CLIPS = {
        new Engine.Sample("palette", "AKT Studio", "Тест цвета, жестов и рекламного отрезка", "ru", Arrays.asList("тест", "цвет"), 18_000L),
        new Engine.Sample("music", "AKT Audio", "Музыка и проверка повтора", "ru", Arrays.asList("музыка"), 18_000L),
        new Engine.Sample("unknown", "AKT Studio", "Video with unknown language", null, Arrays.asList("test"), 18_000L)
    };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> seen = new HashSet<>();
    private ModState state;
    private Uri sourceVideo;
    private SharedPreferences history;
    private AktUi ui;
    private VideoView video;
    private FrameLayout stage;
    private LinearLayout side, chrome, headingArea;
    private TextView status, description;
    private SegmentControls segments;
    private MediaPlayer media;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private long a = -1, b = -1;
    private long lastSeek;
    private int index, previous = -1, restored;
    private int frameAccent;
    private boolean localRulesDisabled, muted, collapsed, returnAfterFocus, focusHeld;
    private boolean playing, manuallyPaused, foreground, ended;
    private boolean autoHidden, positionRestored;
    private float holdingSpeed;
    private final JSONObject manual = new JSONObject();
    private String profileStamp;
    private Engine.Decision decision;
    private final Runnable tick = this::tick;
    private final Runnable hide = () -> { autoHidden = true; visibility(); };
    private final Runnable advance = () -> load(index + 1, true, true);

    @Override protected void onCreate(Bundle saved) {
        if (AktAssets.hosted(this)) setTheme(android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(saved);
        try {
            sourceVideo = AktAssets.demo(this);
        } catch (java.io.IOException error) {
            android.widget.Toast.makeText(this, "Не удалось открыть встроенный тестовый ролик.", android.widget.Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        state = new ModState(this);
        history = getSharedPreferences("akt-local-player", MODE_PRIVATE);
        audio = getSystemService(AudioManager.class);
        if (saved != null) {
            index = saved.getInt("clip");
            previous = saved.getInt("previous", -1);
            a = saved.getLong("a", -1);
            b = saved.getLong("b", -1);
            restored = saved.getInt("position");
            localRulesDisabled = saved.getBoolean("noRules");
            for (String key : new String[]{"player.speed", "layout.clean", "segments.disabled", "network.indicator"}) {
                String value = saved.getString(key);
                if (value != null) ModState.putObj(manual, key, value);
            }
        }
        profileStamp = state.profileSummary();
        load(index, false, false);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("clip", index);
        out.putInt("previous", previous);
        out.putInt("position", position());
        out.putLong("a", a);
        out.putLong("b", b);
        out.putBoolean("noRules", localRulesDisabled);
        java.util.Iterator<String> keys = manual.keys();
        while (keys.hasNext()) { String key = keys.next(); out.putString(key, manual.optString(key)); }
    }

    private Engine.Sample clip() { return CLIPS[index]; }
    private String value(String key) { return state.effective(key, clip().author, manual).value; }
    private boolean enabled(String key) { return "true".equals(value(key)); }
    private boolean privateMode() { return state.enabled("privacy.private"); }
    private boolean rules() { return enabled("rules.enabled") && !localRulesDisabled; }

    private void load(int requested, boolean newClip, boolean autoplay) {
        handler.removeCallbacks(advance);
        handler.removeCallbacks(hide);
        handler.removeCallbacks(tick);
        if (newClip) {
            savePosition();
            previous = index;
            a = b = -1;
            java.util.Iterator<String> keys = manual.keys();
            while (keys.hasNext()) { keys.next(); keys.remove(); }
            restored = 0;
            positionRestored = false;
        }
        if (video != null) video.stopPlayback();
        media = null;
        holdingSpeed = 0;
        ended = false;
        manuallyPaused = false;
        returnAfterFocus = false;
        playing = false;
        decision = null;
        boolean found = false;
        for (int offset = 0; offset < CLIPS.length; offset++) {
            index = Math.floorMod(requested + (requested < previous ? -offset : offset), CLIPS.length);
            decision = rules() ? Engine.decide(state.array("rules"), clip(), privateMode() ? null : seen) : null;
            if (decision != null) AktJournal.rule(decision);
            if (decision == null || !decision.action.equals("skip")) { found = true; break; }
        }
        muted = decision != null && decision.action.equals("mute");
        collapsed = decision != null && decision.action.equals("collapse");
        frameAccent = enabled("accent.frame") ? sampleAccent() : 0;
        render(found, autoplay);
        if (found && !privateMode()) seen.add(clip().id);
    }

    private void render(boolean available, boolean autoplay) {
        ui = frameAccent == 0 ? AktUi.withState(this, state) : AktUi.withState(this, state, frameAccent);
        LinearLayout root = ui.column();
        root.setBackgroundColor(ui.background);
        ui.pad(root, Integer.parseInt(value("layout.padding")));
        LinearLayout top = ui.row();
        ui.shareRow(top, ui.button("Назад", false, this::finish), 0);
        ui.shareRow(top, ui.button("Быстрые действия", true, this::quick), 5);
        ui.stack(root, top, 0);
        headingArea = ui.column();
        ui.stack(headingArea, ui.heading("Локальная проверка", 19), 0);
        description = ui.text(clip().author + "\n" + clip().description, 15, ui.foreground);
        description.setMaxLines(Integer.parseInt(value("layout.lines")));
        description.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (enabled("layout.descriptionTop")) ui.stack(headingArea, description, 4);
        ui.stack(root, headingArea, 5);
        status = ui.text(decision == null ? "Демонстрационное видео · " + clip().id : decision.action + " · " + decision.reason, 14, ui.secondary);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.stack(root, status, 5);
        if (!available) {
            status.setText("Правила скрыли все локальные ролики.");
            ui.stack(root, ui.button("Отключить правила для этой проверки", true, () -> {
                localRulesDisabled = true;
                load(index, true, false);
            }), 10);
            video = null;
            ui.fitSystemBars(root);
            setContentView(root);
            return;
        }

        stage = new FrameLayout(this);
        stage.setBackgroundColor(Color.BLACK);
        video = new VideoView(this);
        video.setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE);
        FrameLayout.LayoutParams picture = new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER);
        stage.addView(video, picture);
        String scale = value("player.frame");
        stage.addOnLayoutChangeListener((view, left, stageTop, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right <= left || bottom <= stageTop) return;
            float ratio = (right - left) * 480f / ((bottom - stageTop) * 360f);
            float fill = Math.max(ratio, 1f / ratio);
            float zoom = scale.equals("Вписать") ? 1f : scale.equals("Заполнить") ? fill
                : Integer.parseInt(value("appearance.zoom")) / 100f;
            video.setScaleX(zoom);
            video.setScaleY(zoom);
        });
        View gestures = new View(this);
        gestures.setContentDescription("Зона жестов. Нажмите для паузы или запуска.");
        gestures.setFocusable(true);
        gestures.setOnClickListener(v -> togglePlay());
        gestures.setOnTouchListener(new Touch());
        stage.addView(gestures, new FrameLayout.LayoutParams(-1, -1));
        side = ui.column();
        FrameLayout.LayoutParams palette = new FrameLayout.LayoutParams(-2, -2,
            (enabled("layout.left") ? Gravity.START : Gravity.END) | Gravity.CENTER_VERTICAL);
        stage.addView(side, palette);
        TextView network = ui.text("Локальный файл · 360×480 · без сетевых запросов", 12, Color.WHITE);
        network.setBackgroundColor(0xa0000000);
        ui.pad(network, 4);
        network.setVisibility(enabled("network.indicator") ? View.VISIBLE : View.GONE);
        networkBadge = network;
        stage.addView(network, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        stage.setClipChildren(true);
        stagingLayout(root, stage);
        chrome = ui.column();
        if (!enabled("layout.descriptionTop")) ui.stack(chrome, description, 4);
        if (collapsed) description.setVisibility(View.GONE);
        String id = clip().id;
        segments = new SegmentControls(ui, state, "akt-demo", id, clip().author, this::seek, () -> {});
        ui.stack(chrome, segments.view, 4);
        LinearLayout extras = ui.row();
        ui.shareRow(extras, ui.button("Повтор A–B", false, this::loop), 0);
        ui.shareRow(extras, ui.button("Раскладка", false, () -> settings(12)), 5);
        ui.stack(chrome, extras, 5);
        ui.stack(root, chrome, 3);
        // Keep the viewport and all controls reachable in landscape and at large font scales.
        View scroll = ui.scroll(root);
        ui.fitSystemBars(scroll);
        setContentView(scroll);
        buttons();
        visibility();
        scheduleHide();
        video.setOnPreparedListener(player -> {
            media = player;
            updateSpeed();
            player.setVolume(muted ? 0f : 1f, muted ? 0f : 1f);
            if (!positionRestored && !privateMode() && enabled("player.resume") && restored == 0)
                restored = history.getInt("position." + id, 0);
            positionRestored = true;
            if (restored > 0) seek(Math.min(restored, Math.max(0, duration() - 300)));
            segments.update(position(), duration(), ab(), false);
            if (autoplay && foreground) play();
        });
        video.setOnCompletionListener(p -> complete());
        video.setOnErrorListener((p, what, extra) -> {
            playing = false;
            status.setText("Демонстрационный файл не открылся на этом устройстве.");
            return true;
        });
        video.setVideoURI(videoUri());
        if (foreground) handler.post(tick);
    }

    private Uri videoUri() { return sourceVideo; }

    private void stagingLayout(LinearLayout parent, View child) {
        int height = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? 245 : 330;
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, ui.dp(height));
        params.topMargin = ui.dp(6);
        parent.addView(child, params);
    }

    private void buttons() {
        side.removeAllViews();
        String orientation = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? "landscape" : "portrait";
        JSONObject layouts = state.group("layouts");
        String list = layouts == null ? DEFAULT_BUTTONS : layouts.optString(orientation, DEFAULT_BUTTONS);
        if (state.safe) list = DEFAULT_BUTTONS;
        for (String id : list.split(",")) {
            Button button;
            switch (id) {
                case "play": button = ui.button("Пуск / пауза", false, this::togglePlay); break;
                case "next": button = ui.button("Следующий", false, () -> load(index + 1, true, true)); break;
                case "previous": button = ui.button("Предыдущий", false, () -> load(previous < 0 ? index - 1 : previous, true, true)); break;
                case "bookmark": button = ui.button("Закладка", false, this::bookmark); break;
                case "description": button = ui.button("Описание", false, this::showDescription); break;
                default: continue;
            }
            ui.stack(side, button, 3);
        }
    }

    private void bookmark() {
        if (privateMode()) { status.setText("Приватный профиль отключил запись закладок."); return; }
        String id = clip().id;
        long saved = history.getLong("bookmark." + id, -1L);
        String[] options = saved < 0 ? new String[]{"Сохранить текущий таймкод"} :
            new String[]{"Сохранить текущий таймкод", "Открыть " + SegmentControls.seconds(saved)};
        ui.alert().setTitle("Закладка").setItems(options, (d, i) -> {
            if (i == 0) {
                history.edit().putLong("bookmark." + id, position()).apply();
                status.setText("Закладка сохранена · " + SegmentControls.seconds(position()));
            } else seek(saved);
        }).show();
    }

    private void showDescription() {
        ui.alert().setTitle(clip().author).setMessage(clip().description).setNegativeButton("Закрыть", null)
            .setPositiveButton("Копировать", (d, w) -> getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("Описание", clip().description))).show();
    }

    private void quick() {
        java.util.List<String> keys = new java.util.ArrayList<>();
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<String> supported = Arrays.asList(ModState.DEFAULT_QUICK.split(","));
        for (String key : state.quick().split(",")) if (supported.contains(key)) {
            keys.add(key);
            String label = ModActivity.QUICK_LABELS[supported.indexOf(key)];
            if (key.equals("clean")) label += enabled("layout.clean") ? " · вкл." : " · выкл.";
            if (key.equals("speed")) label += " · " + value("player.speed");
            labels.add(label);
        }
        keys.add("restore");
        labels.add("Показать элементы и открыть настройки");
        keys.add("accent");
        labels.add("Цвет текущего кадра");
        ui.alert().setTitle("Быстрые действия").setItems(labels.toArray(new String[0]), (d, selected) -> {
            switch (keys.get(selected)) {
                case "profile":
                    String[] profiles = state.profiles().toArray(new String[0]);
                    ui.alert().setTitle("Базовый профиль").setItems(profiles, (pick, i) -> {
                        state.update("active", profiles[i]);
                        profileStamp = state.profileSummary();
                        rebuild();
                    }).show();
                    break;
                case "clean":
                    ModState.putObj(manual, "layout.clean", Boolean.toString(!enabled("layout.clean")));
                    autoHidden = false;
                    visibility();
                    break;
                case "speed":
                    String[] options = ModRegistry.id(51).choices();
                    ui.alert().setTitle("Скорость этого ролика").setItems(options, (pick, i) -> {
                        ModState.putObj(manual, "player.speed", options[i]);
                        updateSpeed();
                    }).show();
                    break;
                case "segments":
                    ModState.putObj(manual, "segments.disabled", Boolean.toString(!enabled("segments.disabled")));
                    status.setText(enabled("segments.disabled") ? "Автопропуск этого ролика приостановлен" : "Автопропуск этого ролика восстановлен");
                    break;
                case "network":
                    boolean enabled = !enabled("network.indicator");
                    ModState.putObj(manual, "network.indicator", Boolean.toString(enabled));
                    if (networkBadge != null) networkBadge.setVisibility(enabled ? View.VISIBLE : View.GONE);
                    status.setText(enabled ? "Локальный файл · сеть не используется" : "Сетевой индикатор скрыт");
                    break;
                case "accent":
                    int color = sampleAccent();
                    if (color == 0) { status.setText("Кадр недоступен. Используется сохранённый акцент."); break; }
                    String hex = String.format(java.util.Locale.ROOT, "#%06X", color & 0x00ffffff);
                    ui.alert().setTitle("Акцент кадра · " + hex).setItems(new String[]{"Использовать в этой проверке", "Заморозить в теме"}, (pick, mode) -> {
                        if (mode == 1) state.freezeAccent(ui.dark, hex);
                        restored = position();
                        boolean wasPlaying = playing;
                        video.stopPlayback();
                        media = null;
                        handler.removeCallbacks(tick);
                        frameAccent = color;
                        render(true, wasPlaying);
                    }).show();
                    break;
                default:
                    ModState.putObj(manual, "layout.clean", "false");
                    autoHidden = false;
                    visibility();
                    settings(20);
            }
        }).setNegativeButton("Закрыть", null).show();
    }

    private void settings(int feature) {
        startActivity(new Intent(this, ModActivity.class).putExtra("feature", feature));
    }

    private void rebuild() {
        restored = position();
        boolean wasPlaying = playing;
        load(index, false, wasPlaying);
    }

    private int sampleAccent() {
        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try {
            reader.setDataSource(this, videoUri());
            long time = Math.min(17500L, index * 4500L + position()) * 1000L;
            Bitmap frame = android.os.Build.VERSION.SDK_INT >= 27
                ? reader.getScaledFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST, 12, 12)
                : reader.getFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST);
            if (frame == null) return 0;
            int pixel = frame.getPixel(frame.getWidth() * (3 + index * 2) / 12, frame.getHeight() / 3);
            frame.recycle();
            return Color.rgb(Color.red(pixel), Color.green(pixel), Color.blue(pixel));
        } catch (RuntimeException ex) { return 0; }
        finally {
            try { reader.release(); } catch (java.io.IOException | RuntimeException ignored) {}
        }
    }

    private void scheduleHide() {
        handler.removeCallbacks(hide);
        int seconds = Integer.parseInt(value("layout.hideSeconds"));
        if (seconds > 0) handler.postDelayed(hide, seconds * 1000L);
    }

    private TextView networkBadge;

    private void visibility() {
        if (side == null) return;
        boolean hidden = enabled("layout.clean") || autoHidden;
        side.setVisibility(hidden ? View.GONE : View.VISIBLE);
        chrome.setVisibility(hidden ? View.GONE : View.VISIBLE);
        headingArea.setVisibility(enabled("layout.clean") ? View.GONE : View.VISIBLE);
    }

    private void loop() {
        LinearLayout form = ui.column();
        ui.pad(form, 12);
        EditText first = ui.input("A в секундах", a < 0 ? "2" : Double.toString(a / 1000.0), 12, 1);
        EditText last = ui.input("B в секундах", b < 0 ? "8" : Double.toString(b / 1000.0), 12, 1);
        ui.stack(form, first, 3);
        ui.stack(form, last, 3);
        android.app.AlertDialog dialog = ui.alert().setTitle("Повтор A–B · секунды").setView(form)
            .setNegativeButton("Отмена", null).setNeutralButton("Выключить", (d, w) -> { a = b = -1; status.setText("Повтор A–B выключен"); })
            .setPositiveButton("Применить", null).show();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                long start = Engine.time(first.getText().toString()), end = Engine.time(last.getText().toString());
                ModState.require(Engine.range(start, end, duration()), "A должно быть раньше B в пределах ролика");
                a = start; b = end;
                seek(a);
                status.setText("Повтор A–B включён · автопропуск приостановлен");
                dialog.dismiss();
            } catch (IllegalArgumentException ex) { last.setError(ex.getMessage()); }
        });
    }

    private int position() { return video == null || media == null ? 0 : video.getCurrentPosition(); }
    private int duration() { return video == null || media == null ? 0 : video.getDuration(); }
    private boolean ab() { return a >= 0 && b > a; }
    private void seek(long value) {
        if (media == null) return;
        lastSeek = android.os.SystemClock.elapsedRealtime();
        video.seekTo((int) Math.max(0, Math.min(value, duration())));
    }
    private void togglePlay() {
        if (video == null || media == null) return;
        if (playing) { manuallyPaused = true; pause(); abandonFocus(); }
        else play();
    }

    private void play() {
        if (media == null || !acquireFocus()) return;
        if (ended) seek(ab() ? a : 0);
        ended = false;
        manuallyPaused = false;
        video.start();
        playing = true;
        updateSpeed();
    }

    private void pause() {
        if (video != null && media != null && video.isPlaying()) video.pause();
        playing = false;
    }

    private boolean acquireFocus() {
        if (audio == null || focusHeld) return true;
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setWillPauseWhenDucked(true).setOnAudioFocusChangeListener(change -> {
                if (change == AudioManager.AUDIOFOCUS_GAIN) {
                    if (returnAfterFocus && foreground && !manuallyPaused) play();
                    returnAfterFocus = false;
                } else {
                    returnAfterFocus = change != AudioManager.AUDIOFOCUS_LOSS && enabled("player.focusResume") && playing;
                    pause();
                    if (change == AudioManager.AUDIOFOCUS_LOSS) abandonFocus();
                }
            }, handler).build();
        focusHeld = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return focusHeld;
    }

    private void abandonFocus() {
        if (focusHeld && audio != null && focus != null) audio.abandonAudioFocusRequest(focus);
        focusHeld = false;
    }

    private void updateSpeed() {
        if (media == null || !playing) return;
        String speed = value("player.speed").replace("×", "").replace(',', '.');
        try { media.setPlaybackParams(media.getPlaybackParams().setSpeed(holdingSpeed > 0 ? holdingSpeed : Float.parseFloat(speed))); }
        catch (IllegalStateException | IllegalArgumentException ex) { status.setText("Эта скорость недоступна на данном плеере."); }
    }

    private void tick() {
        if (!foreground || video == null) return;
        String current = state.profileSummary();
        if (!current.equals(profileStamp)) {
            profileStamp = current;
            rebuild();
            return;
        }
        int time = position();
        if (playing && ab() && time >= b && android.os.SystemClock.elapsedRealtime() - lastSeek >= 350L) seek(a);
        boolean disabled = enabled("segments.disabled");
        segments.update(time, duration(), ab() || disabled, playing);
        handler.postDelayed(tick, 120L);
    }

    private void complete() {
        playing = false;
        if (!enabled("player.stop")) {
            if (ab() || enabled("player.loop")) { seek(ab() ? a : 0); play(); return; }
            int seconds = Integer.parseInt(value("player.next"));
            if (seconds > 0 && foreground) handler.postDelayed(advance, seconds * 1000L);
        }
        ended = true;
        abandonFocus();
    }

    private void savePosition() {
        if (media == null || state == null || privateMode() || !enabled("player.resume")) return;
        history.edit().putInt("position." + clip().id, ended ? 0 : position()).apply();
    }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        if (state != null) {
            ModState previousState = state;
            state = new ModState(this);
            String current = state.profileSummary();
            if (!state.export().equals(previousState.export()) || !current.equals(profileStamp)) {
                profileStamp = current;
                rebuild();
            } else state = previousState;
        }
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override protected void onPause() {
        foreground = false;
        savePosition();
        pause();
        abandonFocus();
        handler.removeCallbacksAndMessages(null);
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (video != null) video.stopPlayback();
        if (sourceVideo != null && "file".equals(sourceVideo.getScheme()))
            new java.io.File(sourceVideo.getPath()).delete();
        super.onDestroy();
    }

    private final class Touch implements View.OnTouchListener {
        private float x, y;
        private int taps, zone, tapZone;
        private boolean moved, held;
        private final Runnable tap = () -> {
            if (taps > 0) execute(tapZone, Math.min(3, taps) - 1);
            taps = 0;
        };
        private final Runnable hold = () -> {
            held = true;
            if (taps > 0) { handler.removeCallbacks(tap); tap.run(); }
            execute(zone, 3);
        };

        @Override public boolean onTouch(View target, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x = event.getX();
                    y = event.getY();
                    zone = Math.max(0, Math.min(2, (int) (x * 3 / Math.max(1, target.getWidth()))));
                    if (target.getParent() != null && state.value("gesture.volume").equals(zone == 0 ? "Слева" : "Справа") && zone != 1)
                        target.getParent().requestDisallowInterceptTouchEvent(true);
                    moved = held = false;
                    handler.postDelayed(hold, 500);
                    if (autoHidden) { autoHidden = false; visibility(); }
                    scheduleHide();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (Math.hypot(event.getX() - x, event.getY() - y) > ui.dp(14)) {
                        moved = true;
                        handler.removeCallbacks(hold);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    handler.removeCallbacks(hold);
                    if (held) { holdingSpeed = 0; updateSpeed(); return true; }
                    float dx = event.getX() - x, dy = event.getY() - y;
                    int threshold = ui.dp(Integer.parseInt(value("gesture.threshold")));
                    if (Math.abs(dx) >= threshold && Math.abs(dx) > Math.abs(dy) && enabled("gesture.seek")) {
                        seek(position() + (dx > 0 ? 1 : -1) * 1000L * Integer.parseInt(value("gesture.step")));
                        status.setText(dx > 0 ? "Свайп вправо · перемотка вперёд" : "Свайп влево · перемотка назад");
                        if (state.enabled("gesture.haptic")) target.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    } else if (Math.abs(dy) >= threshold && Math.abs(dy) > Math.abs(dx)
                        && state.value("gesture.volume").equals(zone == 0 ? "Слева" : zone == 2 ? "Справа" : "Выкл.")
                        && zone != 1 && audio != null) {
                        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, dy < 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
                        status.setText("Вертикальный свайп по краю · громкость");
                    } else if (!moved && Math.abs(dx) < threshold && Math.abs(dy) < threshold) {
                        handler.removeCallbacks(tap);
                        if (taps > 0 && tapZone != zone) tap.run();
                        tapZone = zone;
                        taps++;
                        if (taps == 3) tap.run();
                        else handler.postDelayed(tap, 240);
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(hold);
                    holdingSpeed = 0;
                    updateSpeed();
                    return true;
                default: return true;
            }
        }

        private void execute(int zone, int type) {
            JSONObject gestures = state.safe ? null : state.group("gestures");
            String fallback = type == 3 ? Engine.GESTURES[4] : Engine.GESTURES[0];
            String action = gestures == null ? fallback : gestures.optString(Integer.toString(zone) + type, fallback);
            status.setText(new String[]{"Слева", "По центру", "Справа"}[zone] + " · "
                + new String[]{"Одиночный тап", "Двойной тап", "Тройной тап", "Удержание"}[type] + " · " + action);
            switch (Arrays.asList(Engine.GESTURES).indexOf(action)) {
                case 0: if (type == 0) togglePlay(); break;
                case 1: togglePlay(); break;
                case 2: seek(position() - 1000L * Integer.parseInt(value("gesture.step"))); break;
                case 3: seek(position() + 1000L * Integer.parseInt(value("gesture.step"))); break;
                case 4: quick(); break;
                case 5: holdingSpeed = 2f; updateSpeed(); break;
                default: break;
            }
        }
    }
}
