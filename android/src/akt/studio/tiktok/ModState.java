package akt.studio.tiktok;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Iterator;
import java.util.List;

final class ModState {
    static final int LIMIT = 150_000;
    static final int VERSION = 1;
    static final String DEFAULT_QUICK = "profile,clean,speed,segments,network";
    private final SharedPreferences disk;
    private JSONObject data;
    private JSONObject undo;
    private static volatile boolean safeSession;
    boolean safe;
    boolean recovered;

    ModState(JSONObject fixture) {
        disk = null;
        data = decode(fixture.toString());
    }

    ModState(Context context) {
        safe = safeSession;
        disk = context.getSharedPreferences("akt-controls", Context.MODE_PRIVATE);
        try {
            String saved = disk.getString("state", null);
            data = saved == null ? blank() : decode(saved);
            if (saved == null) {
                Object motion = new AppPrefs(context).data.getAll().get("reduce-motion");
                if (Boolean.TRUE.equals(motion)) {
                    putObj(group("values"), "ui.reduceMotion", "true");
                    disk.edit().putString("state", data.toString()).commit();
                }
            }
        } catch (IllegalArgumentException | ClassCastException ex) {
            data = blank();
            safe = recovered = true;
        }
    }

    void setSafe(boolean enabled) {
        safeSession = enabled;
        safe = enabled;
    }

    private static JSONObject blank() {
        JSONObject root = new JSONObject();
        putObj(root, "version", VERSION);
        for (String section : new String[]{"values", "profiles"})
            putObj(root, section, new JSONObject());
        for (String section : new String[]{"pins", "segments", "rules", "excluded"})
            putObj(root, section, new JSONArray());
        putObj(root, "quick", DEFAULT_QUICK);
        return root;
    }

    JSONObject group(String key) { return data.optJSONObject(key); }
    JSONArray array(String key) { return data.optJSONArray(key); }
    String quick() { return safe ? DEFAULT_QUICK : data.optString("quick", DEFAULT_QUICK); }
    String tabs() { return safe ? MainActivity.DEFAULT_TABS : data.optString("tabs", MainActivity.DEFAULT_TABS); }
    String base() { return safe ? "Стандарт" : data.optString("active", "Стандарт"); }
    String raw(String field) { return data.optString(field, ""); }

    List<String> profiles() {
        List<String> names = new ArrayList<>();
        names.add("Стандарт");
        names.add("Чистый экран");
        names.add("Ночь");
        names.add("Музыка");
        Iterator<String> custom = group("profiles").keys();
        while (custom.hasNext()) names.add(custom.next());
        return names;
    }

    JSONObject profile(String name) {
        JSONObject custom = group("profiles").optJSONObject(name);
        if (custom != null) return custom;
        return builtin(name);
    }

    private static JSONObject builtin(String name) {
        JSONObject values = new JSONObject();
        if ("Чистый экран".equals(name)) putObj(values, "layout.clean", "true");
        if ("Ночь".equals(name)) {
            putObj(values, "appearance.dark", "true");
            putObj(values, "accent.dark", "#C1B5FF");
            putObj(values, "ui.reduceMotion", "true");
        }
        if ("Музыка".equals(name)) {
            putObj(values, "player.loop", "true");
            putObj(values, "player.resume", "false");
        }
        return values;
    }

    private String scheduled(Calendar now) {
        int start = data.optInt("from", -1);
        int end = data.optInt("to", -1);
        if (start < 0 || end < 0 || start == end) return "";
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        boolean inside = start < end ? minute >= start && minute < end : minute >= start || minute < end;
        return inside ? raw("scheduled") : "";
    }

    private String temporary(long now) { return data.optLong("until") > now ? raw("temporary") : ""; }
    String profileSummary() {
        if (safe) return "Стандарт · безопасный запуск";
        Calendar now = Calendar.getInstance();
        String schedule = scheduled(now);
        String temporary = temporary(now.getTimeInMillis());
        return base() + (schedule.isEmpty() ? "" : " → " + schedule + " (расписание)")
            + (temporary.isEmpty() ? "" : " → " + temporary + " (временный)");
    }

    static final class Effective {
        final String value, source;
        Effective(String value, String source) {
            this.value = value;
            this.source = source;
        }
    }

    Effective effective(String key, String author, JSONObject manual) {
        return effective(key, author, manual, Calendar.getInstance());
    }

    Effective effective(String key, String author, JSONObject manual, Calendar now) {
        ModRegistry.Item item = ModRegistry.key(key);
        String initial = item == null ? "" : item.initial;
        Effective result = new Effective(initial, "Стандарт");
        if (safe && !key.startsWith("privacy.")) return result;
        result = from(result, group("values"), key, "Общие настройки");
        boolean privacy = key.startsWith("privacy.");
        if (!privacy) {
            result = from(result, profile(base()), key, base());
            String schedule = scheduled(now);
            result = from(result, profile(schedule), key, schedule + " (расписание)");
            String temporary = temporary(now.getTimeInMillis());
            result = from(result, profile(temporary), key, temporary + " (временный)");
        }
        if (!privacy && !key.startsWith("network.") && author != null && author.equalsIgnoreCase(raw("author"))) {
            result = from(result, profile(raw("authorProfile")), key, "Автор");
        }
        if (!privacy) result = from(result, manual, key, "Текущий ролик");
        if (key.equals("privacy.pause") && "true".equals(group("values").optString("privacy.private")))
            return new Effective("true", "Приватный профиль");
        return result;
    }

    private static Effective from(Effective previous, JSONObject values, String key, String origin) {
        return values != null && values.has(key) ? new Effective(values.optString(key), origin) : previous;
    }

    String value(String key) { return effective(key, null, null).value; }
    boolean enabled(String key) { return "true".equals(value(key)); }
    boolean night() { return "true".equals(effective("appearance.dark", null, null).value); }

    void setting(String key, String value) {
        ModRegistry.Item item = ModRegistry.key(key);
        require(item != null && item.accepts(value), "Недопустимое значение");
        JSONObject next = copy(data);
        putObj(next.optJSONObject("values"), key, value);
        save(next);
    }

    void freezeAccent(boolean dark, String hex) {
        JSONObject next = copy(data);
        putObj(next.optJSONObject("values"), dark ? "accent.dark" : "accent", hex);
        putObj(next.optJSONObject("values"), "accent.frame", "false");
        putObj(next.optJSONObject("values"), "accent.system", "false");
        save(next);
    }

    void update(String field, Object value) {
        JSONObject next = copy(data);
        putObj(next, field, value);
        save(next);
    }

    void schedule(String name, int from, int to) {
        JSONObject next = copy(data);
        putObj(next, "scheduled", name);
        putObj(next, "from", from);
        putObj(next, "to", to);
        save(next);
    }

    void temporary(String name, int minutes) {
        JSONObject next = copy(data);
        putObj(next, "temporary", name);
        putObj(next, "until", minutes == 0 ? 0 : System.currentTimeMillis() + minutes * 60_000L);
        save(next);
    }

    void author(String author, String profile) {
        JSONObject next = copy(data);
        putObj(next, "author", author);
        putObj(next, "authorProfile", profile);
        save(next);
    }

    JSONObject capture(String source, boolean[] categories) {
        JSONObject values = new JSONObject();
        JSONObject original = source == null ? null : profile(source);
        for (ModRegistry.Item item : ModRegistry.settings()) {
            if (item.initial == null || item.tab == 8 || !categories[item.tab]) continue;
            if (original == null) putObj(values, item.key, value(item.key));
            else if (original.has(item.key)) putObj(values, item.key, original.optString(item.key));
        }
        String dark = original == null ? (night() ? "true" : "") : original.optString("appearance.dark");
        if (categories[0] && !dark.isEmpty()) putObj(values, "appearance.dark", dark);
        return values;
    }

    void profile(String name, JSONObject values) {
        validateProfileName(name);
        JSONObject next = copy(data);
        putObj(next.optJSONObject("profiles"), name, values);
        save(next);
    }

    static void validateProfileName(String name) {
        require(name.matches("[\\p{L}\\p{N} _-]{1,36}"), "Имя профиля: до 36 букв, цифр или пробелов");
        require(!builtinName(name), "Имя зарезервировано");
    }

    static boolean builtinName(String name) {
        return "Стандарт".equals(name) || "Чистый экран".equals(name) || "Ночь".equals(name) || "Музыка".equals(name);
    }

    void reset(int tab) {
        JSONObject next = copy(data);
        for (ModRegistry.Item item : ModRegistry.settings()) if (item.tab == tab)
            next.optJSONObject("values").remove(item.key);
        if (tab == 4) {
            next.remove("segmentModes");
            putObj(next, "excluded", new JSONArray());
        }
        if (tab == 2) next.remove("gestures");
        if (tab == 1) next.remove("layouts");
        if (tab == 6) next.remove("tabs");
        save(next);
    }

    void undo() {
        if (undo == null) return;
        JSONObject previous = undo;
        save(previous);
        undo = null;
    }

    boolean canUndo() { return undo != null; }
    String export() { return data.toString(); }
    void importAll(JSONObject file) { save(file); }

    private void save(JSONObject next) {
        String encoded = next.toString();
        decode(encoded);
        require(disk.edit().putString("state", encoded).commit(), "Не удалось записать настройки");
        undo = data;
        data = next;
        recovered = false;
    }

    static JSONObject decode(String text) {
        JSONObject root = parse(text);
        require(root.opt("version") instanceof Number && "1".equals(root.opt("version").toString()),
            "Неизвестная версия формата");
        for (String key : new String[]{"values", "profiles"}) require(root.optJSONObject(key) != null, "Ожидается объект " + key);
        for (String key : new String[]{"pins", "rules", "segments", "excluded"})
            require(root.optJSONArray(key) != null, "Ожидается список " + key);
        validateValues(root.optJSONObject("values"), false);
        JSONObject profiles = root.optJSONObject("profiles");
        require(profiles.length() <= 30, "Максимум 30 профилей");
        Iterator<String> names = profiles.keys();
        while (names.hasNext()) {
            String name = names.next();
            validateProfileName(name);
            require(profiles.optJSONObject(name) != null, "Недопустимый профиль");
            validateValues(profiles.optJSONObject(name), true);
        }
        for (String field : new String[]{"active", "temporary", "scheduled", "authorProfile"}) {
            if (!root.has(field)) continue;
            String name = root.optString(field);
            require(root.opt(field) instanceof String && (name.isEmpty() || builtin(name).length() > 0
                || name.equals("Стандарт") || profiles.has(name)), "Неизвестный профиль: " + name);
        }
        for (String field : new String[]{"from", "to"}) if (root.has(field))
            require(root.opt(field) instanceof Integer && root.optInt(field) >= 0 && root.optInt(field) < 1440, "Некорректное расписание");
        if (root.has("until")) require(root.opt("until") instanceof Number && root.optLong("until") >= 0, "Некорректный срок");
        if (root.has("author")) require(root.opt("author") instanceof String && root.optString("author").length() <= 64, "Некорректный автор");
        Engine.validateSegments(root.optJSONArray("segments"));
        Engine.validateRules(root.optJSONArray("rules"));
        validateList(root.optJSONArray("pins"), 120, "[0-9]{1,3}");
        for (int i = 0; i < root.optJSONArray("pins").length(); i++) {
            int id = Integer.parseInt(root.optJSONArray("pins").optString(i));
            require(id >= 1 && id <= 120, "Неизвестное закрепление");
        }
        validateList(root.optJSONArray("excluded"), 100, ".{1,64}");
        validateOrder(root.optString("quick"), DEFAULT_QUICK, true);
        if (root.has("tabs")) {
            String tabs = root.optString("tabs");
            validateOrder(tabs, MainActivity.DEFAULT_TABS, false);
            require(java.util.Arrays.asList(tabs.split(",")).contains("settings"), "Вкладка настроек должна оставаться доступной");
        }
        if (root.has("gestures")) {
            JSONObject gestures = root.optJSONObject("gestures");
            require(gestures != null && gestures.length() <= 12, "Повреждённые жесты");
            Iterator<String> keys = gestures.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                require(key.matches("[0-2][0-3]") && Engine.validGesture(key, gestures.optString(key)), "Конфликт жестов");
            }
        }
        if (root.has("segmentModes")) {
            JSONObject modes = root.optJSONObject("segmentModes");
            require(modes != null && modes.length() <= 5, "Повреждённые категории");
            Iterator<String> keys = modes.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                require(Engine.categories().contains(key) && modes.optString(key).matches("off|mark|offer|auto"), "Неизвестное действие сегмента");
            }
        }
        if (root.has("layouts")) {
            JSONObject layouts = root.optJSONObject("layouts");
            require(layouts != null && layouts.length() <= 2, "Повреждённая раскладка");
            Iterator<String> keys = layouts.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                require(key.matches("portrait|landscape"), "Неизвестная ориентация");
                validateOrder(layouts.optString(key), DemoActivity.DEFAULT_BUTTONS, true);
            }
        }
        return root;
    }

    static void validateValues(JSONObject values, boolean profile) {
        Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            String value = values.optString(key);
            ModRegistry.Item item = ModRegistry.key(key);
            require(values.opt(key) instanceof String && (profile && key.equals("appearance.dark") && value.matches("true|false")
                || item != null && (!profile || item.tab != 8) && item.accepts(value)), "Некорректный параметр " + key);
        }
    }

    static void validateOrder(String sequence, String valid, boolean emptyAllowed) {
        if (sequence.isEmpty() && emptyAllowed) return;
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        List<String> supported = java.util.Arrays.asList(valid.split(","));
        for (String id : sequence.split(",", -1)) require(supported.contains(id) && seen.add(id), "Недопустимый порядок кнопок");
    }

    private static void validateList(JSONArray list, int limit, String pattern) {
        require(list.length() <= limit, "Список слишком длинный");
        for (int i = 0; i < list.length(); i++)
            require(list.opt(i) instanceof String && list.optString(i).matches(pattern), "Недопустимое значение списка");
    }

    static JSONObject parse(String text) {
        require(text != null && !text.isEmpty() && text.length() <= LIMIT, "Файл пуст или слишком большой");
        try {
            org.json.JSONTokener reader = new org.json.JSONTokener(text);
            Object result = reader.nextValue();
            require(result instanceof JSONObject && reader.nextClean() == 0, "Ожидается один объект JSON");
            return (JSONObject) result;
        } catch (JSONException ex) {
            throw new IllegalArgumentException("Повреждённый JSON");
        }
    }

    static JSONObject copy(JSONObject object) { return parse(object.toString()); }
    static void putObj(JSONObject object, String key, Object value) {
        try {
            object.put(key, value);
        } catch (JSONException ex) {
            throw new IllegalArgumentException("Некорректное значение");
        }
    }
    static void require(boolean valid, String explanation) {
        if (!valid) throw new IllegalArgumentException(explanation);
    }
}
