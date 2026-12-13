package akt.studio.tiktok;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class Engine {
    static final long MAX_TIME = 86_400_000;
    static final String[] GESTURES = {"Штатное", "Пауза/пуск", "Назад на шаг", "Вперёд на шаг", "Быстрая панель", "Ускорить"};
    static final String[] ACTIONS = {"skip", "collapse", "mark", "mute"};

    static List<String> categories() { return Arrays.asList("sponsor", "selfpromo", "intro", "outro", "subscribe"); }

    static boolean validGesture(String key, String action) {
        return Arrays.asList(GESTURES).contains(action) && (!action.equals(GESTURES[5]) || key.endsWith("3"));
    }

    static long time(String text) {
        try {
            java.math.BigDecimal number = new java.math.BigDecimal(text.trim().replace(',', '.'));
            long ms = number.movePointRight(3).longValueExact();
            ModState.require(ms >= 0 && ms <= MAX_TIME, "Таймкод вне допустимых границ");
            return ms;
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("Введите секунды с точностью до 0,001");
        }
    }

    static boolean range(long start, long end, long duration) {
        return start >= 0 && end > start && end <= duration && end <= MAX_TIME;
    }

    static final class Segment {
        final String source, video, category;
        final long start, end;

        Segment(String source, String video, String category, long start, long end) {
            this.source = source;
            this.video = video;
            this.category = category;
            this.start = start;
            this.end = end;
        }

        JSONObject json() {
            JSONObject result = new JSONObject();
            ModState.putObj(result, "source", source);
            ModState.putObj(result, "video", video);
            ModState.putObj(result, "category", category);
            ModState.putObj(result, "start", start);
            ModState.putObj(result, "end", end);
            return result;
        }

        boolean contains(long position) { return start <= position && position < end; }
    }

    static void validateSegments(JSONArray items) {
        ModState.require(items != null && items.length() <= 300, "Список сегментов: максимум 300");
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            ModState.require(item != null, "Сегмент " + (i + 1) + " повреждён");
            ModState.require(item.optString("source").matches("[a-z0-9._-]{1,32}")
                && item.optString("video").matches("[a-zA-Z0-9._-]{1,128}")
                && categories().contains(item.optString("category"))
                && whole(item.opt("start")) && whole(item.opt("end"))
                && range(item.optLong("start"), item.optLong("end"), MAX_TIME), "Некорректный сегмент " + (i + 1));
        }
    }

    private static boolean whole(Object value) { return value instanceof Integer || value instanceof Long; }

    static List<Segment> segments(JSONArray items, String source, String video, long duration) {
        List<Segment> match = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            long start = item.optLong("start"), end = item.optLong("end");
            if (source.equals(item.optString("source")) && video.equals(item.optString("video")) && range(start, end, duration))
                match.add(new Segment(source, video, item.optString("category"), start, end));
        }
        match.sort(Comparator.comparingLong(segment -> segment.start));
        return match;
    }

    static final class Skipper {
        private Segment suppressed, last;

        Segment target(List<Segment> sorted, long position, boolean loop, JSONObject modes, boolean disabled) {
            if (loop || disabled) return null;
            if (suppressed != null) {
                if (suppressed.contains(position)) return null;
                suppressed = null;
            }
            Segment merged = null;
            for (Segment segment : sorted) {
                if (!mode(modes, segment.category).equals("auto")) continue;
                if (merged != null) {
                    if (segment.start > merged.end) break;
                    merged = new Segment(merged.source, merged.video, merged.category,
                        merged.start, Math.max(merged.end, segment.end));
                } else if (segment.contains(position)) merged = segment;
            }
            if (merged == null) return null;
            long from = merged.start;
            for (int i = sorted.size() - 1; i >= 0; i--) {
                Segment before = sorted.get(i);
                if (before.start < from && before.end >= from && mode(modes, before.category).equals("auto"))
                    from = before.start;
            }
            last = new Segment(merged.source, merged.video, merged.category, from, merged.end);
            return last;
        }

        Segment undo() {
            suppressed = last;
            last = null;
            return suppressed;
        }
    }

    static String mode(JSONObject modes, String category) {
        return modes == null ? "mark" : modes.optString(category, "mark");
    }

    static final class Sample {
        final String id, author, description, language;
        final List<String> tags;
        final long duration;
        Sample(String id, String author, String description, String language, List<String> tags, long duration) {
            this.id = id;
            this.author = author;
            this.description = description;
            this.language = language;
            this.tags = tags;
            this.duration = duration;
        }
    }

    static void validateRules(JSONArray rules) {
        ModState.require(rules != null && rules.length() <= 50, "Список правил: максимум 50");
        for (int i = 0; i < rules.length(); i++) {
            JSONObject rule = rules.optJSONObject(i);
            ModState.require(rule != null && rule.optString("name").matches(".{1,60}")
                && rule.optString("mode").matches("all|any|except")
                && Arrays.asList(ACTIONS).contains(rule.optString("action")), "Повреждено правило " + (i + 1));
            JSONArray conditions = rule.optJSONArray("conditions");
            ModState.require(conditions != null && conditions.length() >= 1 && conditions.length() <= 12, "Нужны условия правила");
            for (int n = 0; n < conditions.length(); n++) {
                JSONObject condition = conditions.optJSONObject(n);
                ModState.require(condition != null && condition.opt("value") instanceof String
                    && condition.optString("value").matches(".{1,120}"), "Некорректное условие");
                String field = condition.optString("field"), op = condition.optString("op"), value = condition.optString("value");
                boolean valid;
                switch (field) {
                    case "word": valid = op.matches("exact|contains"); break;
                    case "author": case "tag": case "language": valid = op.equals("exact"); break;
                    case "duration": valid = op.matches("min|max") && time(value) >= 0; break;
                    case "seen": valid = op.equals("exact") && value.equals("true"); break;
                    default: valid = false;
                }
                ModState.require(valid, "Неизвестный тип условия");
                if (condition.has("except")) ModState.require(condition.opt("except") instanceof Boolean, "Некорректное исключение");
            }
        }
    }

    static final class Decision {
        final String action, reason;
        final int index;
        Decision(String action, String reason, int index) { this.action = action; this.reason = reason; this.index = index; }
    }

    static Decision decide(JSONArray rules, Sample sample, Set<String> seen) {
        for (int i = 0; i < rules.length(); i++) {
            JSONObject rule = rules.optJSONObject(i);
            JSONArray conditions = rule.optJSONArray("conditions");
            boolean any = rule.optString("mode").equals("any");
            boolean except = rule.optString("mode").equals("except");
            boolean matched = !any && !except;
            List<String> evidence = new ArrayList<>();
            for (int n = 0; n < conditions.length(); n++) {
                JSONObject condition = conditions.optJSONObject(n);
                Boolean evaluated = match(condition, sample, seen);
                boolean exclusion = condition.optBoolean("except") || except && n > 0;
                if (exclusion) {
                    if (!Boolean.FALSE.equals(evaluated)) { matched = false; break; }
                    continue;
                }
                if (Boolean.TRUE.equals(evaluated))
                    evidence.add(condition.optString("field") + " " + condition.optString("op") + " " + condition.optString("value"));
                if (any || except) matched |= Boolean.TRUE.equals(evaluated);
                else matched &= Boolean.TRUE.equals(evaluated);
            }
            if (matched && !evidence.isEmpty())
                return new Decision(rule.optString("action"), rule.optString("name") + " · " + String.join(", ", evidence), i);
        }
        return null;
    }

    private static Boolean match(JSONObject condition, Sample sample, Set<String> seen) {
        String value = condition.optString("value").toLowerCase(Locale.ROOT);
        switch (condition.optString("field")) {
            case "word":
                if (sample.description == null) return null;
                String description = sample.description.toLowerCase(Locale.ROOT);
                if (condition.optString("op").equals("contains")) return description.contains(value);
                return Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(value) + "(?![\\p{L}\\p{N}_])")
                    .matcher(description).find();
            case "tag":
                if (sample.tags == null) return null;
                for (String tag : sample.tags) if (tag.equalsIgnoreCase(value)) return true;
                return false;
            case "author": return sample.author == null ? null : sample.author.equalsIgnoreCase(value);
            case "language": return sample.language == null ? null : sample.language.equalsIgnoreCase(value);
            case "duration":
                if (sample.duration < 0) return null;
                return condition.optString("op").equals("min") ? sample.duration >= time(value) : sample.duration <= time(value);
            case "seen": return sample.id == null || seen == null ? null : seen.contains(sample.id);
            default: return null;
        }
    }
}
