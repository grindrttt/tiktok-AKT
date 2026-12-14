package akt.studio.tiktok;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class ModActivity extends Activity {
    private static final int EXPORT = 40, IMPORT = 41;
    static final String[] QUICK_LABELS = {"Профиль", "Чистый режим", "Скорость", "Пропуски", "Сеть"};
    private ModState state;
    private AktUi ui;
    private int tab, highlight;
    private boolean expanded;
    private ScrollView scroll;
    private LinearLayout results, section;
    private String transfer, kind;
    private static final String[] LAYOUT_LABELS = {"Пауза/пуск", "Следующий", "Предыдущий", "Закладка", "Описание"};
    private final Runnable clock = new Runnable() {
        @Override public void run() {
            if (activeProfile != null) activeProfile.setText("Профиль · " + state.profileSummary());
            getWindow().getDecorView().postDelayed(this, 1000);
        }
    };
    private Button activeProfile;

    @Override protected void onCreate(Bundle saved) {
        if (AktAssets.hosted(this)) setTheme(android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(saved);
        state = new ModState(this);
        if (saved != null) {
            tab = saved.getInt("tab");
            expanded = saved.getBoolean("expanded");
            highlight = saved.getInt("highlight");
            state.safe |= saved.getBoolean("safe");
            transfer = saved.getString("transfer");
            kind = saved.getString("kind");
        } else {
            int target = getIntent().getIntExtra("feature", 0);
            if (target > 0 && target <= 120) {
                highlight = target;
                tab = ModRegistry.id(target).tab;
                expanded = true;
            }
        }
        render();
    }

    @Override protected void onResume() {
        super.onResume();
        if (state != null && !state.safe) {
            state = new ModState(this);
            render();
        }
        getWindow().getDecorView().post(clock);
    }

    @Override protected void onPause() {
        getWindow().getDecorView().removeCallbacks(clock);
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        out.putInt("highlight", highlight);
        out.putBoolean("expanded", expanded);
        out.putBoolean("safe", state.safe);
        out.putString("transfer", transfer);
        out.putString("kind", kind);
    }

    private void render() {
        ui = AktUi.withState(this, state);
        getWindow().setStatusBarColor(ui.background);
        getWindow().setNavigationBarColor(ui.background);
        getWindow().getDecorView().setSystemUiVisibility(ui.dark ? 0
            : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout page = ui.column();
        ui.pad(page, 14);
        page.setBackgroundColor(ui.background);
        page.setFocusableInTouchMode(true);
        LinearLayout banner = ui.row();
        ui.pad(banner, 14);
        banner.setBackground(ui.brandPanel());
        android.widget.ImageView logo = new android.widget.ImageView(this);
        AktAssets.icon(logo);
        logo.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        logo.setBackground(ui.shape(ui.tint, Color.TRANSPARENT, 12));
        logo.setClipToOutline(true);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        banner.addView(logo, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        ui.shareRow(banner, ui.heading(AktAssets.settingsTitle(this), 25), 10);
        ui.stack(page, banner, 0);
        EditText search = ui.input("Искать по названию или номеру", "", 100, InputType.TYPE_CLASS_TEXT);
        ui.stack(page, search, 8);
        results = ui.column();
        ui.stack(page, results, 2);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { search(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });
        activeProfile = ui.button("Профиль · " + state.profileSummary(), false, () -> chooseProfile(name -> change(() -> state.update("active", name))));
        ui.stack(page, activeProfile, 6);
        if (state.recovered) label(page, "Файл настроек повреждён. Загружены стандартные значения. Можно восстановить резервную копию.");
        else if (state.safe) label(page, "Безопасный запуск · применяются стандартные параметры до выхода из этого режима.");
        JSONArray pins = state.array("pins");
        if (pins.length() > 0) {
            ui.stack(page, ui.heading("Закреплённые", 18), 6);
            LinearLayout row = strip(page);
            for (int i = 0; i < pins.length(); i++) {
                ModRegistry.Item item = ModRegistry.id(pins.optInt(i));
                row.addView(ui.button(item.title, false, () -> jump(item)));
            }
        }
        LinearLayout strip = strip(page);
        HorizontalScrollView bar = (HorizontalScrollView) strip.getParent();
        Button selected = null;
        for (int index = 0; index < ModRegistry.TABS.length; index++) {
            final int choice = index;
            Button button = ui.button(ModRegistry.TABS[index], index == tab, () -> {
                tab = choice;
                highlight = 0;
                expanded = false;
                render();
            });
            button.setSelected(tab == index);
            strip.addView(button);
            if (tab == index) selected = button;
        }
        if (selected != null) {
            Button button = selected;
            bar.post(() -> bar.scrollTo(Math.max(0, button.getLeft() - ui.dp(8)), 0));
        }
        section = ui.column();
        ui.stack(page, section, 10);
        ui.stack(section, ui.heading(ModRegistry.TABS[tab], 22), 0);
        if (tab >= 1 && tab <= 5 || tab == 7) ui.stack(section,
            ui.button("Локальная проверка", true, () -> startActivity(new Intent(this, DemoActivity.class))), 6);
        List<ModRegistry.Item> items = new ArrayList<>();
        for (ModRegistry.Item item : ModRegistry.all()) if (item.tab == tab) items.add(item);
        for (int i = 0; i < items.size(); i++) {
            if (i == 4) {
                ui.stack(section, ui.button(expanded ? "Свернуть расширенные" : "Расширенные", false, () -> {
                    expanded = !expanded;
                    highlight = 0;
                    render();
                }), 8);
                if (!expanded) break;
            }
            row(items.get(i));
        }
        if (tab == 10) {
            ui.stack(section, ui.heading("О моде · " + AktAssets.title(this), 18), 14);
            label(section, AktAssets.version(this) + (AktAssets.hosted(this)
                ? " · TikTok 47.9.1 · настройки AKT и локальный тестовый плеер"
                : " · Android 8.0+ · локальная коллекция и плеер публичных постов"));
        }
        scroll = ui.scroll(page);
        ui.fitSystemBars(scroll);
        setContentView(scroll);
        page.requestFocus();
    }

    private LinearLayout strip(LinearLayout page) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = ui.row();
        scroll.addView(row);
        ui.stack(page, scroll, 6);
        return row;
    }

    private void search(String query) {
        results.removeAllViews();
        query = query.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return;
        int found = 0;
        for (ModRegistry.Item item : ModRegistry.all()) {
            String id = String.format(Locale.ROOT, "%03d", item.id);
            String searchable = item.title + " " + ModRegistry.TABS[item.tab] + " " + id + " " + item.key;
            if (!searchable.toLowerCase(Locale.ROOT).contains(query)) continue;
            ui.stack(results, ui.button(item.title + " · " + ModRegistry.TABS[item.tab], false, () -> jump(item)), 3);
            if (++found == 8) break;
        }
        if (found == 0) label(results, "Совпадений нет");
    }

    private void jump(ModRegistry.Item item) {
        View focus = getCurrentFocus();
        android.view.inputmethod.InputMethodManager keyboard = getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (focus != null && keyboard != null) keyboard.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        tab = item.tab;
        highlight = item.id;
        expanded = true;
        render();
    }

    private void row(ModRegistry.Item item) {
        LinearLayout row = ui.card();
        if (highlight == item.id) row.setBackground(ui.shape(ui.tint, ui.accent, 16));
        LinearLayout head = ui.row();
        TextView title = ui.heading(item.title, 16);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        boolean pinned = contains(state.array("pins"), Integer.toString(item.id));
        Button pin = ui.button(pinned ? "★" : "☆", false, () -> change(() -> togglePin(item.id)));
        pin.setContentDescription((pinned ? "Открепить " : "Закрепить ") + item.title);
        head.addView(pin);
        ui.stack(row, head, 0);
        if (AktAssets.hosted(this) && (item.id == 71 || item.id == 72)) {
            label(row, "Изменение вкладок штатного TikTok в этом патче недоступно.");
        } else if (AktAssets.hosted(this) && item.id == 86) {
            label(row, "Штатные анимации TikTok не контролируются. Экран глифов доступен в приложении-коллекции AKT.");
        } else if (item.initial != null) setting(row, item);
        else feature(row, item);
        if (item.id == 29) setting(row, ModRegistry.key("gesture.haptic"));
        if (item.id == 7) {
            label(row, "Толщина контура");
            setting(row, ModRegistry.key("appearance.stroke"));
            label(row, "Высота кнопок");
            setting(row, ModRegistry.key("appearance.buttonSize"));
        }
        if (item.id == 57) {
            label(row, "Масштаб в режиме «Зум»");
            setting(row, ModRegistry.key("appearance.zoom"));
        }
        if (item.id == 4) {
            label(row, "Работает на локальном ролике · «Быстрые действия» → «Цвет текущего кадра».");
            ui.stack(row, ui.button("Открыть локальную проверку", false, this::demo), 4);
        }
        if (item.id == 6) label(row, "Раскрашивает подложки активным акцентом. Размытие этой темой не предусмотрено.");
        if (item.id == 12) ui.stack(row, ui.button("Порядок кнопок", false, this::layoutOrder), 4);
        if (item.id == 53) ui.stack(row, ui.button("Проверить повтор A–B", false, this::demo), 4);
        if (item.id == 50) ui.stack(row, ui.button("Проверить правило", false, this::rules), 4);
        if (item.id == 33) setting(row, ModRegistry.key("segments.disabled"));
        if (item.id == 115) setting(row, ModRegistry.key("network.indicator"));
        ui.stack(section, row, 8);
        if (highlight == item.id) row.post(() -> {
            if (row.isAttachedToWindow()) scroll.smoothScrollTo(0, section.getTop() + row.getTop() - ui.dp(6));
            title.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
        });
    }

    private void setting(LinearLayout row, ModRegistry.Item item) {
        ModState.Effective effective = state.effective(item.key, null, null);
        String raw = state.group("values").optString(item.key, item.initial);
        if (item.id == 3 && android.os.Build.VERSION.SDK_INT < 31) {
            label(row, "Требуется Android 12 или новее.");
            return;
        }
        if (item.toggle()) {
            Switch toggle = new Switch(this);
            toggle.setText("Включено");
            toggle.setTextColor(ui.foreground);
            toggle.setThumbTintList(ColorStateList.valueOf(ui.accent));
            toggle.setMinHeight(ui.dp(48));
            toggle.setContentDescription(item.title);
            toggle.setChecked(Boolean.parseBoolean(raw));
            toggle.setOnCheckedChangeListener((control, checked) -> {
                Runnable update = () -> change(() -> state.setting(item.key, Boolean.toString(checked)));
                if (item.id == 120 && checked) {
                    String scope = AktAssets.hosted(this)
                        ? "Останавливает диагностический запрос AKT и запись истории локальной проверки. Сеть и аналитика TikTok вне области управления."
                        : "Приостанавливает новые открытия плеера внутри AKT и запись позиций. Сеть и аналитика внешнего TikTok вне области управления.";
                    ui.alert().setTitle(item.title).setMessage(scope)
                        .setNegativeButton("Отмена", (d, w) -> render()).setOnCancelListener(d -> render())
                        .setPositiveButton("Включить", (d, w) -> update.run()).show();
                } else update.run();
            });
            ui.stack(row, toggle, 1);
        } else {
            ui.stack(row, ui.button(raw, false, () -> {
                if (item.color()) color(item, raw);
                else if (item.number()) textInput(item.title, raw, 6, value -> state.setting(item.key, value));
                else menu(item.title, item.choices(), index -> change(() -> state.setting(item.key, item.choices()[index])));
            }), 4);
        }
        if (expanded || !raw.equals(effective.value))
            label(row, "Действует " + display(item, effective.value) + " · " + effective.source);
        if (item.id == 106) label(row, AktAssets.hosted(this)
            ? "Блокирует новый диагностический HEAD AKT. Запросами TikTok управляет сам TikTok."
            : "Блокирует новые открытия и повторы плеера внутри AKT. Внешнее приложение и уже открытый плеер не контролируются.");
        if (item.id == 120 && state.enabled("privacy.private")) label(row, AktAssets.hosted(this)
            ? "Применено · пауза проверочного запроса и запись новых позиций отключена в локальной проверке."
            : "Применено · пауза новых открытий и отключение записи позиций.");
        if (item.id == 72) label(row, "Для навигации AKT. Если выбранная вкладка скрыта, открывается Now.");
        if (item.id == 86) label(row, "Ограничивает анимации экрана глифов AKT.");
        if (item.tab >= 1 && item.tab <= 5) label(row, "Локальный экран проверки" +
            (!AktAssets.hosted(this) && Arrays.asList(18, 53, 56).contains(item.id) ? " и встроенный плеер публичных постов" : ""));
    }

    private static String display(ModRegistry.Item item, String value) {
        return item.toggle() ? Boolean.parseBoolean(value) ? "вкл." : "выкл." : value;
    }

    private void feature(LinearLayout row, ModRegistry.Item item) {
        Runnable action = null;
        String note = unavailable(item.id);
        switch (item.id) {
            case 9: action = () -> color(ModRegistry.id(1), state.value("accent")); note = "До применения меняется только предпросмотр."; break;
            case 10: action = () -> transferMenu("palette"); note = "Цвета светлой и тёмной тем."; break;
            case 11: case 19: action = this::layoutOrder; note = "Локальные кнопки и отдельные списки для двух ориентаций."; break;
            case 20: action = () -> reset(1); note = "Доступно и из чистого режима."; break;
            case 21: case 22: case 23: case 28: action = this::gesture; note = "Настройка вплоть до тройного тапа. Проверка на локальном ролике."; break;
            case 30: action = this::demo; note = "Зона проверки выводит жест и действие. Ускорение назначается только удержанию."; break;
            case 32: case 33: action = this::segmentModes; note = "Все пять категорий доступны и для локального ролика, и для публичного поста."; break;
            case 34: case 35: case 37: case 39: action = this::demo; note = "Откройте ролик и раздел «Сегменты». Разметка работает также в плеере публичных постов."; break;
            case 36: action = () -> textInput("Исключения · по одному автору в строке", joinLines(state.array("excluded")), 6000, value -> {
                JSONArray list = new JSONArray();
                for (String line : value.split("\\R")) if (!line.trim().isEmpty()) list.put(line.trim());
                state.update("excluded", list);
            }); note = "Сегменты этих авторов остаются без автопропуска."; break;
            case 38: action = () -> transferMenu("segments"); note = "JSON с ID источника, ролика и временем в миллисекундах."; break;
            case 41: case 42: case 43: case 44: case 45: case 46: case 47: case 48: case 49:
                action = this::rules; note = "Локальные правила. Сторонняя лента недоступна."; break;
            case 52: case 67: action = this::author; note = "Одно правило для автора. Данные автора берутся из локального ролика или полной ссылки."; break;
            case 61: case 68: action = () -> profileCreate(item.id == 68); note = "Выберите категории и сохраните снимок настроек."; break;
            case 62: action = () -> chooseProfile(name -> change(() -> state.update("active", name))); note = "Чистый экран, Ночь, Музыка и сохранённые профили."; break;
            case 63: action = () -> order("Быстрые действия", state.quick(), ModState.DEFAULT_QUICK, QUICK_LABELS,
                value -> state.update("quick", value)); note = "Порядок применяется на экранах просмотра."; break;
            case 64: action = this::demo; note = "Профиль переключается через кнопку «Быстрые действия»."; break;
            case 65: action = this::schedule; note = "Локальное время, в том числе интервал через полночь."; break;
            case 66: action = this::temporary; note = "Профиль сам перестаёт действовать после заданного срока."; break;
            case 69: case 70: action = () -> transferMenu("profile"); note = "В файле только имя профиля и поддерживаемые параметры."; break;
            case 71: action = () -> order("Навигация AKT", state.tabs(), ModRegistry.LOCAL_TABS,
                new String[]{"Now", "Коллекция", "Добавить", "Глифы", "Настройки"}, value -> state.update("tabs", value));
                note = "Вкладка настроек должна оставаться доступной."; break;
            case 74: action = () -> jump(ModRegistry.id(12)); note = "Сторона общая с редактором раскладки."; break;
            case 76: case 77: case 78: case 80: action = this::demo; note = "Действия на локальном экране. Для публичного поста доступно копирование ссылки и времени отдельно."; break;
            case 88: case 89: case 115: case 116: note = AktAssets.hosted(this)
                ? "Точка управления штатным плеером TikTok пока не подтверждена. Локальный индикатор доступен в демонстрации."
                : "В плеере публичного поста доступны повтор и события Embed Player. Фактический домен доставки и метрики потока интерфейс не раскрывает."; break;
            case 91: action = () -> { scroll.smoothScrollTo(0, 0); scroll.announceForAccessibility("Поиск находится вверху"); }; note = ""; break;
            case 92: note = "Нажмите звезду рядом с названием параметра."; break;
            case 93: action = this::differences; note = ""; break;
            case 94: action = () -> menu("Сброс категории", ModRegistry.TABS, this::reset); note = ""; break;
            case 95: if (state.canUndo()) action = () -> change(state::undo); note = state.canUndo() ? "" : "В этом сеансе нет изменения для отмены."; break;
            case 96: case 97: action = () -> transferMenu("settings"); note = "Проверка всего файла до записи настроек."; break;
            case 98: note = "Экспериментальных функций в этой сборке нет."; break;
            case 99: action = () -> { state.setSafe(!state.safe); if (!state.safe) state = new ModState(this); render(); };
                note = state.safe ? "Действуют стандартные настройки." : "Временно откроет настройки со стандартными значениями."; break;
            case 100: action = this::ruleJournal; note = "Сеансовый журнал содержит только номер правила и действие."; break;
            case 102: action = () -> showText("Идентификаторы", diagnostics()); note = "Android ID код AKT не читает и не отправляет."; break;
            case 105: case 117: action = () -> showText("Диагностика", diagnostics()); note = "Без токенов, cookies, идентификаторов роликов и полных URL."; break;
            case 110: action = this::networkProbe; note = "Один HEAD к публичному примеру TikTok. Измеряется время до получения заголовков документа. Это адрес плеера, маршрут медиапотока не предоставляется."; break;
            default: break;
        }
        if (!note.isEmpty()) label(row, note);
        if (action != null) ui.stack(row, ui.button("Открыть", false, action), 5);
    }

    static String unavailable(int id) {
        if (id == 31) return "Не подтверждён внешний источник сегментов, совместимый с ID TikTok.";
        if (id == 101) return "У запросов AKT нет необязательного поля Android ID. Внутренние запросы TikTok не контролируются.";
        if (id == 103) return "Функции этой сборки не требуют идентификатора установки.";
        if (id == 104) return "AKT не подключает SDK телеметрии. Аналитика и отчёты TikTok не контролируются.";
        if (id == 107 || id == 108 || id == 109 || id == 110 || id == 111 || id >= 112 && id <= 119)
            return "Embed Player не предоставляет подходящие маршруты или управление транспортом. www.tiktok.com — адрес плеера.";
        if (id >= 81 && id <= 90) return "Embed Player не предоставляет управление этим ресурсом или метрикой.";
        if (id == 58 || id == 59 || id == 79) return "Доступный плеер не предоставляет этот интерфейс.";
        if (id <= 10) return "Текущая тема не предоставляет этот компонент.";
        return "Требуется соответствующая точка подключения к приложению TikTok.";
    }

    private void color(ModRegistry.Item item, String current) {
        LinearLayout form = ui.column();
        ui.pad(form, 14);
        TextView sample = ui.heading("Предпросмотр акцента", 20);
        EditText hex = ui.input("#RRGGBB", current, 7, InputType.TYPE_CLASS_TEXT);
        ui.stack(form, sample, 0);
        ui.stack(form, hex, 8);
        for (String value : new String[]{"#A43E0C", "#FFA773", "#6950A1", "#246B58", "#3262AA"}) {
            Button swatch = ui.button(value, false, () -> hex.setText(value));
            swatch.setTextColor(AktUi.legibleColor(Color.parseColor(value), ui.tint));
            ui.stack(form, swatch, 3);
        }
        sample.setTextColor(AktUi.legibleColor(Color.parseColor(current), ui.surface));
        hex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int f) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (item.accepts(s.toString())) sample.setTextColor(AktUi.legibleColor(Color.parseColor(s.toString()), ui.surface));
            }
            @Override public void afterTextChanged(Editable e) {}
        });
        confirmForm(item.title, ui.scroll(form), () -> state.setting(item.key, hex.getText().toString().toUpperCase(Locale.ROOT)));
    }

    private void segmentModes() {
        String[] names = {"Спонсор", "Самореклама", "Вступление", "Концовка", "Призыв подписаться"};
        String[] codes = {"off", "mark", "offer", "auto"};
        String[] labels = {"Выключено", "Метка", "Предложить пропуск", "Автоматически"};
        String[] categories = Engine.categories().toArray(new String[0]);
        JSONObject current = state.group("segmentModes");
        for (int i = 0; i < names.length; i++) names[i] += " · " + labels[Arrays.asList(codes).indexOf(Engine.mode(current, categories[i]))];
        menu("Категории", names, cat -> menu(names[cat], labels, selected -> change(() -> {
            JSONObject modes = current == null ? new JSONObject() : ModState.copy(current);
            ModState.putObj(modes, categories[cat], codes[selected]);
            state.update("segmentModes", modes);
        })));
    }

    private void layoutOrder() {
        menu("Раскладка", new String[]{"Правая сторона", "Левая сторона", "Кнопки вертикального экрана", "Кнопки горизонтального экрана"}, index -> {
            if (index < 2) { change(() -> state.setting("layout.left", Boolean.toString(index == 1))); return; }
            String orientation = index == 2 ? "portrait" : "landscape";
            JSONObject previous = state.group("layouts");
            String old = previous == null ? DemoActivity.DEFAULT_BUTTONS : previous.optString(orientation, DemoActivity.DEFAULT_BUTTONS);
            order("Кнопки", old, DemoActivity.DEFAULT_BUTTONS, LAYOUT_LABELS, value -> {
                JSONObject layouts = previous == null ? new JSONObject() : ModState.copy(previous);
                ModState.putObj(layouts, orientation, value);
                state.update("layouts", layouts);
            });
        });
    }

    private void order(String title, String old, String allowed, String[] labels, Consumer<String> apply) {
        List<String> order = new ArrayList<>();
        if (!old.isEmpty()) order.addAll(Arrays.asList(old.split(",")));
        List<String> all = Arrays.asList(allowed.split(","));
        LinearLayout form = ui.column();
        ui.pad(form, 10);
        Runnable rows = new Runnable() {
            @Override public void run() {
                form.removeAllViews();
                List<String> visible = new ArrayList<>(order);
                for (String id : all) if (!order.contains(id)) visible.add(id);
                for (String id : visible) {
                    int position = order.indexOf(id);
                    LinearLayout line = ui.row();
                    String name = labels[all.indexOf(id)];
                    ui.shareRow(line, ui.button((position >= 0 ? "✓ " : "＋ ") + name, false, () -> {
                        if (position >= 0) order.remove(id); else order.add(id);
                        run();
                    }), 0);
                    if (position >= 0) {
                        line.getChildAt(0).setOnLongClickListener(view ->
                            view.startDragAndDrop(null, new View.DragShadowBuilder(view), id, 0));
                        line.setOnDragListener((view, event) -> {
                            if (event.getAction() == android.view.DragEvent.ACTION_DRAG_STARTED)
                                return event.getLocalState() instanceof String && order.contains(event.getLocalState());
                            if (event.getAction() != android.view.DragEvent.ACTION_DROP) return true;
                            String dragged = (String) event.getLocalState();
                            if (!dragged.equals(id)) {
                                order.remove(dragged);
                                order.add(Math.min(position, order.size()), dragged);
                                form.post(this::run);
                            }
                            return true;
                        });
                    }
                    if (position >= 1) {
                        Button up = ui.button("↑", false, () -> { Collections.swap(order, position, position - 1); run(); });
                        up.setContentDescription("Поднять " + name);
                        line.addView(up);
                    }
                    ui.stack(form, line, 4);
                }
            }
        };
        rows.run();
        confirmForm(title, form, () -> apply.accept(String.join(",", order)));
    }

    private void gesture() {
        menu("Зона жеста", new String[]{"Слева", "По центру", "Справа"}, zone ->
            menu("Жест", new String[]{"Одиночный тап", "Двойной тап", "Тройной тап", "Удержание"}, type -> {
                String key = Integer.toString(zone) + type;
                String[] allowed = Arrays.copyOf(Engine.GESTURES, type == 3 ? 6 : 5);
                JSONObject previous = state.group("gestures");
                if (previous != null) allowed[0] += " · сброс";
                menu("Назначение", allowed, action -> change(() -> {
                    JSONObject gestures = previous == null ? new JSONObject() : ModState.copy(previous);
                    ModState.putObj(gestures, key, Engine.GESTURES[action]);
                    state.update("gestures", gestures);
                }));
            }));
    }

    private void rules() {
        menu("Локальные правила", new String[]{"Добавить правило", "Порядок и удаление", "Проверить пример", "Импорт / экспорт JSON"}, choice -> {
            if (choice == 0) editRule(-1);
            if (choice == 1) editRules();
            if (choice == 2) textInput("Описание для проверки (остальные поля неизвестны)", "", 300, description -> {
                Engine.Decision result = Engine.decide(state.array("rules"), new Engine.Sample(null, null, description, null, null, -1), null);
                showText("Результат примера", result == null ? "Совпадений нет." : result.action + " · " + result.reason);
            });
            if (choice == 3) transferMenu("rules");
        });
    }

    private void editRule(int index) {
        JSONArray rules = state.array("rules");
        JSONObject original = index < 0 ? new JSONObject() : rules.optJSONObject(index);
        new RuleEditor(ui).open(original, rule -> {
            JSONArray next = new JSONArray();
            for (int i = 0; i < rules.length(); i++) next.put(i == index ? rule : rules.opt(i));
            if (index < 0) next.put(rule);
            state.update("rules", next);
            render();
        });
    }

    private void editRules() {
        JSONArray rules = state.array("rules");
        String[] labels = new String[rules.length()];
        for (int i = 0; i < labels.length; i++) labels[i] = rules.optJSONObject(i).optString("name");
        if (labels.length == 0) { showText("Правила", "Правил пока нет."); return; }
        menu("Правила в порядке применения", labels, index -> menu(labels[index], new String[]{"В начало", "В конец", "Удалить", "Изменить"}, action -> {
            if (action == 3) { editRule(index); return; }
            change(() -> {
            JSONArray next = new JSONArray();
            if (action == 0) next.put(rules.opt(index));
            for (int i = 0; i < rules.length(); i++) if (i != index) next.put(rules.opt(i));
            if (action == 1) next.put(rules.opt(index));
            state.update("rules", next);
            });
        }));
    }

    private void chooseProfile(Consumer<String> selection) {
        String[] names = state.profiles().toArray(new String[0]);
        menu("Профили", names, index -> selection.accept(names[index]));
    }

    private void profileCreate(boolean copy) {
        if (copy) chooseProfile(this::saveProfileAs);
        else saveProfileAs(null);
    }

    private void saveProfileAs(String source) {
        boolean[] chosen = new boolean[ModRegistry.TABS.length];
        int[] tabs = {0, 1, 2, 3, 4, 5, 6, 9};
        String[] labels = new String[tabs.length];
        boolean[] checked = new boolean[tabs.length];
        for (int i = 0; i < tabs.length; i++) { labels[i] = ModRegistry.TABS[tabs[i]]; checked[i] = true; chosen[tabs[i]] = true; }
        ui.alert().setTitle("Категории профиля").setMultiChoiceItems(labels, checked, (d, i, enabled) -> chosen[tabs[i]] = enabled)
            .setNegativeButton("Отмена", null).setPositiveButton("Далее", (d, w) ->
                textInput("Имя нового профиля", "", 36, name -> {
                    String normalized = name.trim();
                    if (state.profiles().contains(normalized)) throw new IllegalArgumentException("Для замены профиля используйте импорт с подтверждением");
                    state.profile(normalized, state.capture(source, chosen));
                })).show();
    }

    private void schedule() {
        if (!state.raw("scheduled").isEmpty())
            menu("Расписание · " + state.raw("scheduled"), new String[]{"Изменить", "Отключить"}, index -> {
                if (index == 0) chooseSchedule(); else change(() -> state.schedule("", 0, 0));
            });
        else chooseSchedule();
    }

    private void chooseSchedule() {
        chooseProfile(name -> textInput("Интервал в локальном времени", "22:00–07:00", 30, value -> {
            String[] pair = value.trim().split("[–-]");
            ModState.require(pair.length == 2, "Введите интервал в формате ЧЧ:ММ–ЧЧ:ММ");
            int first = minute(pair[0]), last = minute(pair[1]);
            ModState.require(first != last, "Начало и конец должны различаться");
            state.schedule(name, first, last);
        }));
    }

    private int minute(String value) {
        String time = value.trim();
        ModState.require(time.matches("([01][0-9]|2[0-3]):[0-5][0-9]"), "Ожидается время ЧЧ:ММ");
        return Integer.parseInt(time.substring(0, 2)) * 60 + Integer.parseInt(time.substring(3));
    }

    private void temporary() {
        chooseProfile(name -> textInput("Длительность в минутах (0 — отключить)", "15", 4, value -> {
            int minutes = Integer.parseInt(value);
            ModState.require(minutes >= 0 && minutes <= 1440, "Допустимый диапазон 0–1440");
            state.temporary(name, minutes);
        }));
    }

    private void author() {
        chooseProfile(name -> textInput("Имя автора без @. Пустое поле удаляет правило", state.raw("author"), 64,
            value -> state.author(value.trim().replaceFirst("^@", ""), name)));
    }

    private void differences() {
        StringBuilder text = new StringBuilder();
        for (ModRegistry.Item item : ModRegistry.settings()) if (item.initial != null) {
            ModState.Effective effect = state.effective(item.key, null, null);
            if (!item.initial.equals(effect.value)) text.append(item.title).append(" · ").append(display(item, effect.value))
                .append(" · ").append(effect.source).append('\n');
        }
        showText("Действующие отличия", text.length() == 0 ? "Совпадает со стандартными параметрами." : text.toString());
    }

    private void reset(int category) {
        StringBuilder text = new StringBuilder();
        for (ModRegistry.Item item : ModRegistry.settings()) if (item.tab == category && item.initial != null
            && state.group("values").has(item.key)) text.append(item.title).append(" → ").append(display(item, item.initial)).append('\n');
        if (category == 1) text.append("Порядок и видимость кнопок → стандартные\n");
        if (category == 2) text.append("Назначения жестов → стандартные\n");
        if (category == 4) text.append("Действия категорий и исключения → стандартные\n");
        text.append("Активные профильные переопределения сохраняются.");
        ui.alert().setTitle("Сбросить раздел «" + ModRegistry.TABS[category] + "»?").setMessage(text)
            .setNegativeButton("Отмена", null).setPositiveButton("Сбросить", (d, w) -> change(() -> state.reset(category))).show();
    }

    private void transferMenu(String type) {
        menu("Файл · " + type, new String[]{"Экспорт", "Импорт"}, index -> {
            kind = type;
            if (index == 1) pick(IMPORT);
            else if (type.equals("profile")) chooseProfile(name -> {
                kind = type;
                JSONObject root = envelope(type);
                ModState.putObj(root, "name", ModState.builtinName(name) ? name + " копия" : name);
                ModState.putObj(root, "values", state.profile(name));
                transfer = root.toString();
                pick(EXPORT);
            });
            else {
                if (type.equals("settings")) transfer = state.export();
                else {
                    JSONObject root = envelope(type);
                    if (type.equals("palette")) {
                        JSONObject values = new JSONObject();
                        for (String key : new String[]{"accent", "accent.dark"}) ModState.putObj(values, key, state.value(key));
                        ModState.putObj(root, "values", values);
                    } else ModState.putObj(root, "items", state.array(type));
                    transfer = root.toString();
                }
                pick(EXPORT);
            }
        });
    }

    private static JSONObject envelope(String type) {
        JSONObject root = new JSONObject();
        ModState.putObj(root, "version", 1);
        ModState.putObj(root, "kind", type);
        return root;
    }

    private void pick(int operation) {
        Intent file = new Intent(operation == EXPORT ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
        file.addCategory(Intent.CATEGORY_OPENABLE);
        file.setType(operation == IMPORT ? "*/*" : kind.equals("journal") ? "text/plain" : "application/json");
        if (operation == EXPORT) file.putExtra(Intent.EXTRA_TITLE, "TikTok-AKT-" + kind + (kind.equals("journal") ? ".txt" : ".json"));
        try { startActivityForResult(file, operation); }
        catch (android.content.ActivityNotFoundException ex) { toast("Файловый менеджер недоступен."); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null || kind == null) return;
        final android.net.Uri uri = data.getData();
        final String type = kind, payload = transfer;
        transfer = null;
        kind = null;
        new Thread(() -> {
            try {
                if (request == EXPORT && payload != null) {
                    try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                        if (out == null) throw new java.io.IOException();
                        out.write(payload.getBytes(StandardCharsets.UTF_8));
                    }
                    runOnUiThread(() -> toast("Файл сохранён."));
                } else if (request == IMPORT) {
                    String text;
                    try (InputStream in = getContentResolver().openInputStream(uri);
                        ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                        if (in == null) throw new java.io.IOException();
                        byte[] buffer = new byte[4096];
                        int n;
                        while ((n = in.read(buffer)) != -1) {
                            if (bytes.size() + n > ModState.LIMIT * 4) throw new IllegalArgumentException("Файл слишком большой");
                            bytes.write(buffer, 0, n);
                        }
                        text = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())).toString();
                    }
                    runOnUiThread(() -> {
                        if (isDestroyed() || isFinishing()) return;
                        try { previewImport(type, text); } catch (IllegalArgumentException ex) { toast(ex.getMessage()); }
                    });
                }
            } catch (java.io.IOException | IllegalArgumentException ex) {
                runOnUiThread(() -> toast(ex instanceof IllegalArgumentException ? ex.getMessage() : "Ошибка чтения или записи файла."));
            }
        }, "akt-file").start();
    }

    private void previewImport(String type, String text) {
        JSONObject root = ModState.parse(text);
        Runnable apply;
        String diff;
        if (type.equals("settings")) {
            ModState.decode(text);
            diff = "Будут заменены настройки и профили, локальные правила и сегменты. Коллекция хранится отдельно.";
            apply = () -> state.importAll(root);
        } else {
            ModState.require("1".equals(String.valueOf(root.opt("version"))) && root.opt("version") instanceof Number,
                "Неизвестная версия формата");
            ModState.require(type.equals(root.optString("kind")), "Файл другого типа");
            if (type.equals("profile") || type.equals("palette")) {
                JSONObject values = root.optJSONObject("values");
                ModState.require(values != null, "Ожидается объект values");
                ModState.validateValues(values, type.equals("profile"));
                StringBuilder changes = new StringBuilder();
                if (type.equals("profile")) {
                    String name = root.optString("name");
                    ModState.validateProfileName(name);
                    JSONObject previous = state.profile(name);
                    if (!previous.toString().equals(values.toString())) {
                        for (ModRegistry.Item item : ModRegistry.settings()) {
                            if (item.initial == null) continue;
                            String old = previous.optString(item.key, item.initial), next = values.optString(item.key, item.initial);
                            if (!old.equals(next)) changes.append(item.title).append(" · ").append(old).append(" → ").append(next).append('\n');
                        }
                        if (!previous.optString("appearance.dark").equals(values.optString("appearance.dark")))
                            changes.append("Переопределение тёмной темы изменится.\n");
                    }
                    diff = "Профиль «" + name + "»\n" + (changes.length() == 0 ? "Поддерживаемые параметры совпадают." : changes.toString());
                    apply = () -> state.profile(name, values);
                } else {
                    ModState.require(values.length() == 2 && values.has("accent") && values.has("accent.dark"), "Ожидаются два акцента");
                    JSONObject next = ModState.parse(state.export());
                    for (String key : new String[]{"accent", "accent.dark"}) ModState.putObj(next.optJSONObject("values"), key, values.optString(key));
                    diff = values.optString("accent") + " / " + values.optString("accent.dark");
                    apply = () -> state.importAll(next);
                }
            } else {
                JSONArray values = root.optJSONArray("items");
                if (type.equals("segments")) Engine.validateSegments(values); else Engine.validateRules(values);
                diff = "Будет заменён текущий список. Записей в файле · " + values.length();
                apply = () -> state.update(type, values);
            }
        }
        ui.alert().setTitle("Применить импорт?").setMessage(diff).setNegativeButton("Отмена", null)
            .setPositiveButton("Применить", (d, w) -> change(apply)).show();
    }

    private void ruleJournal() {
        String text = AktJournal.rules();
        ui.alert().setTitle("Журнал правил").setMessage(text.isEmpty() ? "Срабатываний в сеансе нет." : text)
            .setNegativeButton("Закрыть", null).setPositiveButton("Экспорт", (d, w) -> {
                transfer = text; kind = "journal"; pick(EXPORT);
            }).show();
    }

    private String diagnostics() {
        if (AktAssets.hosted(this)) return "Android ID и ID установки · не читаются кодом AKT.\n"
            + "Таймкоды привязаны к тестовым роликам. Запросы TikTok вне области управления.\n"
            + "Пауза диагностических запросов AKT · " + (state.enabled("privacy.pause") ? "включена" : "выключена")
            + "\nСобытия проверочного запроса · временно в памяти\n" + AktJournal.network();
        return "Android ID и ID установки · не читаются.\nID поста используется локально и передаётся только в URL при открытии публичного поста.\n"
            + "ID/ссылки из коллекции хранятся на устройстве. WebView управляет собственным сетевым контекстом.\n"
            + "Пауза AKT · " + (state.enabled("privacy.pause") ? "включена" : "выключена")
            + "\nСобытия плеера · временно в памяти\n" + AktJournal.network();
    }

    private void networkProbe() {
        new Thread(() -> {
            String report;
            try {
                EmbedProbe.Result response = EmbedProbe.documentedExample(new ModState(this).enabled("privacy.pause"));
                AktJournal.network("проверочный HEAD · HTTP " + response.status);
                report = "Публичный пример Embed Player · www.tiktok.com\nHTTP " + response.status
                    + "\nДо заголовков · " + response.headersMillis + " мс\nВремя до начала воспроизведения здесь недоступно.";
            } catch (IllegalStateException ex) {
                report = ex.getMessage();
            } catch (java.io.IOException ex) {
                AktJournal.network("проверочный HEAD · ошибка");
                report = "Не удалось получить заголовки тестового документа.";
            }
            String message = report;
            runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) showText("Проверка адреса плеера", message); });
        }, "akt-route-probe").start();
    }

    private void togglePin(int id) {
        JSONArray previous = state.array("pins"), next = new JSONArray();
        String value = Integer.toString(id);
        boolean remove = contains(previous, value);
        for (int i = 0; i < previous.length(); i++) if (!value.equals(previous.optString(i))) next.put(previous.optString(i));
        if (!remove) next.put(value);
        state.update("pins", next);
    }

    static boolean contains(JSONArray array, String value) {
        if (value == null) return false;
        for (int i = 0; i < array.length(); i++) if (value.equalsIgnoreCase(array.optString(i))) return true;
        return false;
    }

    static JSONArray copied(JSONArray array) {
        JSONArray next = new JSONArray();
        for (int i = 0; i < array.length(); i++) next.put(array.opt(i));
        return next;
    }

    private static String joinLines(JSONArray array) {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) lines.add(array.optString(i));
        return String.join("\n", lines);
    }

    private void demo() { startActivity(new Intent(this, DemoActivity.class)); }
    private void label(LinearLayout parent, String text) { ui.stack(parent, ui.text(text, 14, ui.secondary), 4); }
    private void showText(String title, String text) { ui.alert().setTitle(title).setMessage(text).setPositiveButton("Закрыть", null).show(); }
    private void toast(String text) { if (!isDestroyed()) Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }
    private void menu(String title, String[] values, java.util.function.IntConsumer listener) {
        ui.alert().setTitle(title).setItems(values, (d, i) -> listener.accept(i)).setNegativeButton("Отмена", null).show();
    }

    private void textInput(String title, String initial, int max, Consumer<String> setter) {
        boolean multiline = max >= 600;
        EditText field = ui.input(title, initial, max, InputType.TYPE_CLASS_TEXT | (multiline ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        LinearLayout layout = ui.column();
        ui.pad(layout, 12);
        ui.stack(layout, field, 0);
        confirmForm(title, layout, () -> setter.accept(field.getText().toString()));
    }

    private void confirmForm(String title, View form, Runnable apply) {
        AlertDialog dialog = ui.alert().setTitle(title).setView(form).setNegativeButton("Отмена", null)
            .setPositiveButton("Применить", null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                apply.run();
                dialog.dismiss();
                render();
            } catch (IllegalArgumentException ex) { toast(ex.getMessage()); }
        });
    }

    private void change(Runnable action) {
        try { action.run(); render(); } catch (IllegalArgumentException ex) { toast(ex.getMessage()); }
    }
}
