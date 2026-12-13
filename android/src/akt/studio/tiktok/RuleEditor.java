package akt.studio.tiktok;

import android.app.AlertDialog;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

final class RuleEditor {
    private static final String[] FIELDS = {"word", "word", "tag", "author", "duration", "duration", "language", "seen"};
    private static final String[] OPS = {"exact", "contains", "exact", "exact", "min", "max", "exact", "exact"};
    private static final String[] FIELD_LABELS = {"Целое слово", "Часть слова", "Тег", "Автор",
        "Длительность от (сек.)", "Длительность до (сек.)", "Язык", "Уже показан"};
    private static final String[] MODES = {"all", "any", "except"};
    private final AktUi ui;
    private final List<Condition> conditions = new ArrayList<>();
    private final LinearLayout fields;

    RuleEditor(AktUi ui) { this.ui = ui; fields = ui.column(); }

    void open(JSONObject existing, Consumer<JSONObject> save) {
        LinearLayout form = ui.column();
        ui.pad(form, 14);
        EditText name = ui.input("Имя правила", existing.optString("name"), 60, 1);
        ui.stack(form, name, 0);
        Spinner mode = select(new String[]{"Все условия", "Любое условие", "Первое условие, кроме остальных"},
            Arrays.asList(MODES).indexOf(existing.optString("mode")));
        Spinner action = select(new String[]{"Пропустить", "Свернуть", "Пометить", "Приглушить"},
            Arrays.asList(Engine.ACTIONS).indexOf(existing.optString("action")));
        ui.stack(form, ui.text("Комбинация", 14, ui.foreground), 6);
        ui.stack(form, mode, 0);
        ui.stack(form, ui.text("Действие", 14, ui.foreground), 6);
        ui.stack(form, action, 0);
        ui.stack(form, fields, 6);
        JSONArray previous = existing.optJSONArray("conditions");
        if (previous == null) add(new JSONObject());
        else for (int i = 0; i < previous.length(); i++) add(previous.optJSONObject(i));
        ui.stack(form, ui.button("Добавить условие", false, () -> {
            if (conditions.size() < 12) add(new JSONObject());
        }), 8);
        AlertDialog dialog = ui.alert().setTitle("Редактор правила").setView(ui.scroll(form)).setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                JSONObject rule = new JSONObject();
                ModState.putObj(rule, "name", name.getText().toString().trim());
                ModState.putObj(rule, "mode", MODES[mode.getSelectedItemPosition()]);
                ModState.putObj(rule, "action", Engine.ACTIONS[action.getSelectedItemPosition()]);
                JSONArray list = new JSONArray();
                for (Condition row : conditions) list.put(row.json());
                ModState.putObj(rule, "conditions", list);
                Engine.validateRules(new JSONArray().put(rule));
                save.accept(rule);
                dialog.dismiss();
            } catch (IllegalArgumentException ex) { name.setError(ex.getMessage()); }
        });
    }

    private void add(JSONObject previous) {
        Condition condition = new Condition(previous);
        conditions.add(condition);
        ui.stack(fields, condition.card, 6);
    }

    private Spinner select(String[] labels, int selected) {
        Spinner spinner = new Spinner(ui.context, Spinner.MODE_DROPDOWN);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(ui.context, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(Math.max(0, selected));
        spinner.setMinimumHeight(ui.dp(48));
        return spinner;
    }

    private final class Condition {
        final Spinner field;
        final EditText value;
        final CheckBox except;
        final LinearLayout card;
        Condition(JSONObject previous) {
            card = ui.card();
            int number = 0;
            for (int i = 0; i < FIELDS.length; i++) {
                if (FIELDS[i].equals(previous.optString("field")) && OPS[i].equals(previous.optString("op"))) number = i;
            }
            field = select(FIELD_LABELS, number);
            value = ui.input("Значение", previous.optString("value"), 120, 1);
            except = new CheckBox(ui.context);
            except.setText("Исключение");
            except.setTextColor(ui.foreground);
            except.setChecked(previous.optBoolean("except"));
            field.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    value.setVisibility(FIELDS[position].equals("seen") ? View.GONE : View.VISIBLE);
                }
                @Override public void onNothingSelected(AdapterView<?> parent) {}
            });
            ui.stack(card, field, 0);
            ui.stack(card, value, 4);
            ui.stack(card, except, 4);
            ui.stack(card, ui.button("Убрать условие", false, () -> {
                if (conditions.size() <= 1) return;
                conditions.remove(this);
                fields.removeView(card);
            }), 4);
        }
        JSONObject json() {
            int index = field.getSelectedItemPosition();
            JSONObject result = new JSONObject();
            ModState.putObj(result, "field", FIELDS[index]);
            ModState.putObj(result, "op", OPS[index]);
            ModState.putObj(result, "value", FIELDS[index].equals("seen") ? "true" : value.getText().toString().trim());
            if (except.isChecked()) ModState.putObj(result, "except", true);
            return result;
        }
    }
}
