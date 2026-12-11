package akt.studio.tiktok;

import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

final class GlyphScreen {
    private final MainActivity activity;
    private final AktUi ui;
    private final AppPrefs prefs;
    private final FocusTimer timer;
    private DotMatrixView matrix;
    private EditText durationField;
    private Button timerButton;
    private TextView status;
    private int displayedSeconds = Integer.MIN_VALUE;

    GlyphScreen(MainActivity activity, AktUi ui, AppPrefs prefs, FocusTimer timer) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.timer = timer;
    }

    View now(int clips, int queued) {
        LinearLayout page = ui.column();
        ui.pad(page, 14);
        LinearLayout hero = ui.column();
        hero.setBackground(ui.shape(ui.tint, ui.outline, 24));
        ui.pad(hero, 16);
        ui.stack(hero, ui.heading("Now.", 53), 0);
        String label = clips == 0 ? "Сохраните первый ролик в свою коллекцию."
            : "В коллекции " + clips + " · К просмотру " + queued;
        ui.stack(hero, ui.text(label, 15, ui.secondary), 1);
        ui.stack(hero, ui.button("Добавить ролик", true, activity::addClip), 13);
        ui.stack(page, hero, 0);
        ui.stack(page, matrixPanel(), 11);
        ui.stack(page, ui.button("Настроить глифы", false, activity::showGlyphs), 10);
        return ui.scroll(page);
    }

    View studio() {
        LinearLayout page = ui.column();
        ui.pad(page, 14);
        ui.stack(page, ui.heading("Глифы", 27), 0);
        ui.stack(page, matrixPanel(), 11);
        ui.stack(page, timerControls(), 12);
        ui.stack(page, ui.heading("Рисунок", 20), 16);
        GlyphEngine.Pattern[] patterns = GlyphEngine.Pattern.values();
        for (int i = 0; i < patterns.length; i += 2) {
            LinearLayout row = ui.row();
            ui.shareRow(row, patternTile(patterns[i]), 0);
            ui.shareRow(row, patternTile(patterns[i + 1]), 8);
            ui.stack(page, row, 8);
        }
        return ui.scroll(page);
    }

    private LinearLayout matrixPanel() {
        LinearLayout panel = ui.column();
        panel.setBackground(ui.shape(0xff251810, 0xff613d27, 21));
        ui.pad(panel, 13);
        TextView top = ui.mono("GLYPH   25 × 25", 0xffffb182);
        ui.stack(panel, top, 0);
        matrix = new DotMatrixView(activity, timer, prefs, null);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, ui.dp(186));
        size.gravity = Gravity.CENTER;
        panel.addView(matrix, size);
        status = ui.mono("", 0xffffb182);
        ui.stack(panel, status, 1);
        refresh();
        return panel;
    }

    private LinearLayout timerControls() {
        LinearLayout card = ui.card();
        ui.stack(card, ui.heading("Таймер", 20), 0);
        ui.stack(card, ui.text("От 1 секунды до 1 часа. Отсчёт виден на глифе.", 14, ui.secondary), 5);
        durationField = ui.input("Секунды", Integer.toString(timer.running() ? timer.duration() : prefs.lastDuration()),
            4, InputType.TYPE_CLASS_NUMBER);
        durationField.setContentDescription("Длительность таймера в секундах");
        timerButton = ui.button("Старт", true, this::toggleTimer);
        LinearLayout fields = ui.row();
        ui.shareRow(fields, durationField, 0);
        ui.shareRow(fields, timerButton, 8);
        ui.stack(card, fields, 10);
        LinearLayout quick = ui.row();
        ui.shareRow(quick, ui.button("10 с", false, () -> setDuration(10)), 0);
        ui.shareRow(quick, ui.button("1 мин", false, () -> setDuration(60)), 6);
        ui.shareRow(quick, ui.button("5 мин", false, () -> setDuration(300)), 6);
        ui.stack(card, quick, 8);
        displayedSeconds = Integer.MIN_VALUE;
        refresh();
        return card;
    }

    private LinearLayout patternTile(GlyphEngine.Pattern pattern) {
        LinearLayout tile = ui.card();
        DotMatrixView sample = new DotMatrixView(activity, null, prefs, pattern);
        sample.setBackground(ui.shape(0xff251810, 0x00000000, 13));
        sample.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(sample, new LinearLayout.LayoutParams(-1, ui.dp(68)));
        boolean selected = prefs.pattern() == pattern;
        Button choose = ui.button(pattern.label, selected, () -> {
            prefs.pattern(pattern);
            activity.showGlyphs();
        });
        choose.setSelected(selected);
        ui.stack(tile, choose, 7);
        return tile;
    }

    void refresh() {
        int seconds = timer.remaining(SystemClock.elapsedRealtime());
        if (seconds == displayedSeconds) return;
        displayedSeconds = seconds;
        if (status != null) status.setText(seconds >= 0 ? "ТАЙМЕР   " + formatTime(seconds) : "РИСУНОК   " + prefs.pattern().label);
        if (matrix != null) {
            matrix.updateAccessibility();
            matrix.invalidate();
        }
        if (timerButton != null) {
            timerButton.setText(timer.running() ? "Стоп" : "Старт");
            durationField.setEnabled(!timer.running());
        }
    }

    void animate(GlyphEngine.Signal signal) {
        if (matrix != null) matrix.signal(signal, signal == GlyphEngine.Signal.DONE ? 3200L : 2100L);
    }

    private void toggleTimer() {
        if (timer.running()) {
            activity.stopTimer();
            return;
        }
        int seconds;
        try {
            seconds = Integer.parseInt(durationField.getText().toString());
        } catch (NumberFormatException error) {
            seconds = 0;
        }
        if (seconds < 1 || seconds > FocusTimer.MAX_SECONDS) {
            durationField.setError("Введите от 1 до 3600 секунд");
            return;
        }
        activity.hideKeyboard(durationField);
        activity.startTimer(seconds);
    }

    private void setDuration(int seconds) {
        if (timer.running()) {
            activity.message("Остановите таймер, чтобы изменить длительность.");
            return;
        }
        durationField.setText(Integer.toString(seconds));
    }

    private static String formatTime(int seconds) {
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }
}
