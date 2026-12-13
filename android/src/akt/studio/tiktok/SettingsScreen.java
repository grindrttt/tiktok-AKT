package akt.studio.tiktok;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import java.util.function.Consumer;

final class SettingsScreen {
    private final MainActivity activity;
    private final AktUi ui;
    private final AppPrefs prefs;

    SettingsScreen(MainActivity activity, AktUi ui, AppPrefs prefs) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
    }

    View view() {
        LinearLayout page = ui.column();
        ui.pad(page, 14);
        ui.stack(page, ui.heading("Настройки", 27), 0);
        ui.stack(page, ui.button(activity.getString(R.string.akt_settings, activity.getString(R.string.app_name)), true,
            () -> activity.startActivity(new android.content.Intent(activity, ModActivity.class))), 10);
        ui.stack(page, appearance(), 12);
        ui.stack(page, backups(), 12);
        ui.stack(page, about(), 12);
        return ui.scroll(page);
    }

    private LinearLayout appearance() {
        LinearLayout card = ui.card();
        ui.stack(card, ui.heading("Оформление", 20), 0);
        Button theme = ui.button("Тема · " + prefs.theme().label, false, this::chooseTheme);
        ui.stack(card, theme, 8);
        ui.stack(card, toggle("Отклик глифа при сохранении", prefs.pulse(), prefs::pulse), 6);
        ui.stack(card, toggle("Статичные рисунки", prefs.reduceMotion(), prefs::reduceMotion), 0);
        return card;
    }

    private LinearLayout backups() {
        LinearLayout card = ui.card();
        ui.stack(card, ui.heading("Резервная копия", 20), 0);
        ui.stack(card, ui.text("Ссылки, заметки и метки хранятся на устройстве. Копия JSON пригодится при переносе коллекции.", 14, ui.secondary), 5);
        ui.stack(card, ui.button("Сохранить копию", true, activity::chooseExport), 12);
        ui.stack(card, ui.button("Импортировать копию", false, activity::chooseImport), 8);
        return card;
    }

    private LinearLayout about() {
        LinearLayout card = ui.card();
        ui.stack(card, ui.heading(activity.getString(R.string.app_name), 20), 0);
        TextView version = ui.mono(activity.getString(R.string.akt_version), ui.accent);
        ui.stack(card, version, 2);
        ui.stack(card, ui.text("Коллекция работает локально. Для просмотра поста AKT открывает плеер TikTok, которому нужен интернет.", 14, ui.secondary), 8);
        ui.stack(card, ui.button("Благодарности", false, () -> ui.alert().setTitle("Благодарности")
            .setMessage("Спасибо друзьям, авторам независимых проектов и сообществу. Ваши идеи вдохновили AKT.")
            .setPositiveButton("Готово", null).show()), 10);
        return card;
    }

    private void chooseTheme() {
        AppPrefs.Theme[] themes = AppPrefs.Theme.values();
        String[] labels = new String[themes.length];
        for (int i = 0; i < themes.length; i++) labels[i] = themes[i].label;
        ui.alert().setTitle("Тема приложения").setSingleChoiceItems(labels, prefs.theme().ordinal(), (dialog, index) -> {
            prefs.theme(themes[index]);
            dialog.dismiss();
            activity.applyTheme();
        }).setNegativeButton("Отмена", null).show();
    }

    private Switch toggle(String text, boolean checked, Consumer<Boolean> change) {
        Switch control = new Switch(activity);
        control.setText(text);
        control.setTextColor(ui.foreground);
        control.setMinHeight(ui.dp(48));
        control.setGravity(Gravity.CENTER_VERTICAL);
        control.setThumbTintList(ColorStateList.valueOf(ui.accent));
        control.setChecked(checked);
        control.setOnCheckedChangeListener((button, enabled) -> change.accept(enabled));
        return control;
    }
}
