package akt.studio.tiktok;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class ClipEditor {
    private final MainActivity activity;
    private final AktUi ui;

    ClipEditor(MainActivity activity, AktUi ui) {
        this.activity = activity;
        this.ui = ui;
    }

    void show(Clip old, ClipLink shared) {
        boolean editing = old != null;
        LinearLayout column = ui.column();
        ui.pad(column, 16);
        EditText url = null;
        if (editing) {
            TextView address = ui.text(old.link.url, 13, ui.secondary);
            address.setTextIsSelectable(true);
            ui.stack(column, address, 0);
        } else {
            url = field(column, "Ссылка TikTok", "https://www.tiktok.com/…", shared == null ? "" : shared.url,
                2048, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        }
        EditText title = field(column, "Название", "Добавьте своё название", editing ? old.title : "", Clip.MAX_TITLE,
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        EditText note = field(column, "Заметка", "Что хочется запомнить?", editing ? old.note : "", Clip.MAX_NOTE,
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText tag = field(column, "Метка", "Например, идеи", editing ? old.tag : "", Clip.MAX_TAG,
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        CheckBox pinned = check("В избранное", editing && old.pinned);
        CheckBox watched = check("Просмотрено", editing && old.watched);
        ui.stack(column, pinned, 4);
        ui.stack(column, watched, 0);

        AlertDialog dialog = ui.alert().setTitle(editing ? "Изменить запись" : "Добавить ролик")
            .setView(ui.scroll(column)).setPositiveButton("Сохранить", null).setNegativeButton("Отмена", null).create();
        EditText urlInput = url;
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                ClipLink link = editing ? old.link : ClipLink.fromText(urlInput.getText());
                if (link == null) {
                    urlInput.setError("Нужна полная или короткая ссылка TikTok");
                    return;
                }
                if (!editing && activity.findClip(link.key) != null) {
                    urlInput.setError("Эта ссылка уже есть в коллекции. Найдите её в поиске, чтобы изменить.");
                    return;
                }
                long now = System.currentTimeMillis();
                Clip entry = new Clip(link, title.getText().toString(), note.getText().toString(),
                    tag.getText().toString(), pinned.isChecked(), watched.isChecked(), editing ? old.addedAt : now, now);
                if (activity.saveClip(entry, !editing)) {
                    activity.hideKeyboard(title);
                    dialog.dismiss();
                }
            });
        });
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
    }

    private EditText field(LinearLayout parent, String label, String hint, String value, int maxLength, int type) {
        EditText field = ui.input(hint, value, maxLength, type);
        field.setId(View.generateViewId());
        TextView caption = ui.text(label, 13, ui.secondary);
        caption.setLabelFor(field.getId());
        ui.stack(parent, caption, 10);
        ui.stack(parent, field, 4);
        return field;
    }

    private CheckBox check(String label, boolean checked) {
        CheckBox view = new CheckBox(ui.context);
        view.setText(label);
        view.setTextColor(ui.foreground);
        view.setButtonTintList(android.content.res.ColorStateList.valueOf(ui.accent));
        view.setChecked(checked);
        view.setMinHeight(ui.dp(48));
        return view;
    }
}
