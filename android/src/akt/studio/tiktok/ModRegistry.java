package akt.studio.tiktok;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ModRegistry {
    static final String LOCAL_TABS = "now,collection,add,glyphs,settings";
    static final String[] TABS = {
        "Внешний вид", "Экран просмотра", "Жесты", "Плеер", "SponsorBlock",
        "Лента и правила", "Навигация", "Профили", "Приватность",
        "Сеть и производительность", "Дополнительно"
    };

    static final class Item {
        final int id, tab;
        final String title, key, spec, initial;

        Item(int id, int tab, String title, String key, String spec) {
            this.id = id;
            this.tab = tab;
            this.title = title;
            this.key = key;
            this.spec = spec;
            initial = spec == null ? null : spec.split("[;:]", -1)[0];
        }

        boolean toggle() { return "false".equals(initial) || "true".equals(initial); }
        boolean color() { return initial != null && initial.startsWith("#"); }
        boolean number() { return spec != null && spec.contains(":"); }
        String[] choices() { return spec.split(";"); }

        boolean accepts(String value) {
            if (value == null || initial == null) return false;
            if (color()) return value.matches("#[0-9A-Fa-f]{6}");
            if (toggle()) return value.equals("true") || value.equals("false");
            if (number()) {
                String[] range = spec.split(":");
                try {
                    int number = Integer.parseInt(value);
                    return value.equals(Integer.toString(number))
                        && number >= Integer.parseInt(range[1]) && number <= Integer.parseInt(range[2]);
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
            for (String option : choices()) if (option.equals(value)) return true;
            return false;
        }
    }

    private static final List<Item> ITEMS = new ArrayList<>();
    private static final Map<String, Item> BY_KEY = new LinkedHashMap<>();

    static {
        add(1, 0, "Акцент", "accent", "#A43E0C");
        add(2, 0, "Акценты светлой и тёмной тем", "accent.dark", "#FFA773");
        add(3, 0, "Системный динамический цвет", "accent.system", "false");
        add(4, 0, "Акцент из локального ролика", "accent.frame", "false");
        add(5, 0, "Цвета кнопок, ссылок, прогресса и вкладок", "feature.5", null);
        add(6, 0, "Насыщенность подложек (%)", "appearance.surfaceTint", "0:0:25");
        add(7, 0, "Скругление карточек (dp)", "appearance.radius", "20:4:32");
        add(8, 0, "Стиль иконок", "feature.8", null);
        add(9, 0, "Предпросмотр темы", "feature.9", null);
        add(10, 0, "Импорт и экспорт палитры", "feature.10", null);
        add(11, 1, "Видимость кнопок", "feature.11", null);
        add(12, 1, "Порядок и сторона панели", "layout.left", "false");
        add(13, 1, "Счётчики лайков и комментариев", "feature.13", null);
        add(14, 1, "Количество строк описания", "layout.lines", "3:1:12");
        add(15, 1, "Позиция описания", "layout.descriptionTop", "false");
        add(16, 1, "Отступы элементов", "layout.padding", "12:4:32");
        add(17, 1, "Автоскрытие (секунды, 0 — выкл.)", "layout.hideSeconds", "0:0:60");
        add(18, 1, "Чистый режим", "layout.clean", "false");
        add(19, 1, "Раскладка по ориентации", "feature.19", null);
        add(20, 1, "Сброс раскладки с предпросмотром", "feature.20", null);
        add(21, 2, "Одиночный, двойной и тройной тап", "feature.21", null);
        add(22, 2, "Длительное нажатие", "feature.22", null);
        add(23, 2, "Назначения по зонам", "feature.23", null);
        add(24, 2, "Горизонтальный свайп", "gesture.seek", "true");
        add(25, 2, "Шаг перемотки (секунды)", "gesture.step", "5:1:30");
        add(26, 2, "Громкость по краю", "gesture.volume", "Выкл.;Слева;Справа");
        add(27, 2, "Ускорение при удержании", "feature.27", null);
        add(28, 2, "Быстрые действия при удержании", "feature.28", null);
        add(29, 2, "Порог свайпа (dp)", "gesture.threshold", "48:24:120");
        add(30, 2, "Проверка жестов и конфликтов", "feature.30", null);
        add(31, 4, "Поиск внешних сегментов", "feature.31", null);
        add(32, 4, "Категории сегментов", "feature.32", null);
        add(33, 4, "Действия по категориям", "feature.33", null);
        add(34, 4, "Метки на прогрессе", "feature.34", null);
        add(35, 4, "Отмена автопропуска", "feature.35", null);
        add(36, 4, "Исключения авторов", "feature.36", null);
        add(37, 4, "Ручная разметка", "feature.37", null);
        add(38, 4, "Импорт и экспорт сегментов", "feature.38", null);
        add(39, 4, "Объединение пересечений", "feature.39", null);
        add(40, 4, "Уведомления о пропуске", "segments.notify", "true");
        add(41, 5, "Слова в описании", "feature.41", null);
        add(42, 5, "Теги", "feature.42", null);
        add(43, 5, "Авторы", "feature.43", null);
        add(44, 5, "Длительность", "feature.44", null);
        add(45, 5, "Язык", "feature.45", null);
        add(46, 5, "Повторно показанные видео", "feature.46", null);
        add(47, 5, "Комбинации условий", "feature.47", null);
        add(48, 5, "Действия правил", "feature.48", null);
        add(49, 5, "Причина срабатывания", "feature.49", null);
        add(50, 5, "Правила ленты включены", "rules.enabled", "true");
        add(51, 3, "Скорость по умолчанию", "player.speed", "1×;0,5×;0,75×;1,25×;1,5×;2×");
        add(52, 3, "Скорость для автора", "feature.52", null);
        add(53, 3, "Повтор текущего ролика", "player.loop", "false");
        add(54, 3, "Автопереход и задержка", "player.next", "0:0:30");
        add(55, 3, "Остановиться после ролика", "player.stop", "false");
        add(56, 3, "Запоминать позицию", "player.resume", "true");
        add(57, 3, "Масштаб кадра", "player.frame", "Вписать;Заполнить;Зум");
        add(58, 3, "Предпросмотр кадра при перемотке", "feature.58", null);
        add(59, 3, "Нормализация громкости", "feature.59", null);
        add(60, 3, "Возобновлять после потери аудиофокуса", "player.focusResume", "false");
        add(61, 7, "Именованные профили", "feature.61", null);
        add(62, 7, "Готовые профили", "feature.62", null);
        add(63, 7, "Состав и порядок быстрых действий", "feature.63", null);
        add(64, 7, "Смена профиля при просмотре", "feature.64", null);
        add(65, 7, "Профиль по расписанию", "feature.65", null);
        add(66, 7, "Временный профиль", "feature.66", null);
        add(67, 7, "Профиль для автора", "feature.67", null);
        add(68, 7, "Копирование категорий", "feature.68", null);
        add(69, 7, "Различия перед импортом", "feature.69", null);
        add(70, 7, "Экспорт профиля", "feature.70", null);
        add(71, 6, "Видимость и порядок вкладок", "feature.71", null);
        add(72, 6, "Стартовая вкладка", "navigation.start", "Now;Коллекция;Глифы;Настройки");
        add(73, 6, "Возврат после комментариев", "feature.73", null);
        add(74, 6, "Управление левой рукой", "feature.74", null);
        add(75, 6, "Размер панели комментариев", "feature.75", null);
        add(76, 6, "Копирование описания", "feature.76", null);
        add(77, 6, "Ссылка и время", "feature.77", null);
        add(78, 6, "Закладка таймкода", "feature.78", null);
        add(79, 6, "Дорожка субтитров", "feature.79", null);
        add(80, 6, "Вернуться к предыдущему ролику", "feature.80", null);
        add(81, 9, "Качество по типу сети", "feature.81", null);
        add(82, 9, "Предзагрузка", "feature.82", null);
        add(83, 9, "Учитывать экономию трафика", "feature.83", null);
        add(84, 9, "Лимит кэша", "feature.84", null);
        add(85, 9, "Быстрый старт или качество", "feature.85", null);
        add(86, 9, "Ограничить анимацию", "ui.reduceMotion", "false");
        add(87, 9, "Тяжёлые эффекты", "feature.87", null);
        add(88, 9, "Повторить загрузку", "feature.88", null);
        add(89, 9, "Диагностика плеера", "feature.89", null);
        add(90, 9, "Профиль экономии", "feature.90", null);
        add(91, 10, "Глобальный поиск", "feature.91", null);
        add(92, 10, "Закрепление", "feature.92", null);
        add(93, 10, "Отличия от стандартных", "feature.93", null);
        add(94, 10, "Сброс категории с предпросмотром", "feature.94", null);
        add(95, 10, "Отмена изменения", "feature.95", null);
        add(96, 10, "Резервная копия настроек", "feature.96", null);
        add(97, 10, "Проверка импорта", "feature.97", null);
        add(98, 10, "Эксперименты", "feature.98", null);
        add(99, 10, "Безопасный запуск", "feature.99", null);
        add(100, 10, "Журнал правил", "feature.100", null);
        add(101, 8, "Android ID", "feature.101", null);
        add(102, 8, "Аудит идентификаторов", "feature.102", null);
        add(103, 8, "Локальный ID установки", "feature.103", null);
        add(104, 8, "Аналитика, сбои и качество", "feature.104", null);
        add(105, 8, "Диагностический отчёт", "feature.105", null);
        add(106, 8, "Пауза сети", "privacy.pause", "false");
        add(107, 9, "Выбор CDN", "feature.107", null);
        add(108, 9, "Маршруты по типу ресурса", "feature.108", null);
        add(109, 9, "Разрешение резерва", "feature.109", null);
        add(110, 9, "Проверка маршрута", "feature.110", null);
        add(111, 9, "Параметры Wi-Fi и мобильной сети", "feature.111", null);
        add(112, 9, "Параллельные загрузки", "feature.112", null);
        add(113, 9, "Тайм-ауты и повторы", "feature.113", null);
        add(114, 9, "Сетевые пресеты", "feature.114", null);
        add(115, 9, "Индикатор сети", "feature.115", null);
        add(116, 9, "Причина выбора CDN", "feature.116", null);
        add(117, 9, "Журнал сетевых событий", "feature.117", null);
        add(118, 9, "Трафик за сессию", "feature.118", null);
        add(119, 9, "Выборочная очистка кэша", "feature.119", null);
        add(120, 8, "Приватный профиль", "privacy.private", "false");
        BY_KEY.put("gesture.haptic", new Item(29, 2, "Виброотклик", "gesture.haptic", "false"));
        BY_KEY.put("segments.disabled", new Item(33, 4, "Пропуски приостановлены", "segments.disabled", "false"));
        BY_KEY.put("network.indicator", new Item(115, 9, "Сетевой индикатор", "network.indicator", "false"));
        BY_KEY.put("appearance.stroke", new Item(7, 0, "Толщина контура (dp)", "appearance.stroke", "1:0:4"));
        BY_KEY.put("appearance.buttonSize", new Item(7, 0, "Высота кнопок (dp)", "appearance.buttonSize", "48:48:72"));
        BY_KEY.put("appearance.zoom", new Item(57, 3, "Пользовательский зум (%)", "appearance.zoom", "150:100:250"));
    }

    private static void add(int id, int tab, String title, String key, String spec) {
        Item item = new Item(id, tab, title, key, spec);
        ITEMS.add(item);
        BY_KEY.put(key, item);
    }

    static List<Item> all() { return Collections.unmodifiableList(ITEMS); }
    static Iterable<Item> settings() { return Collections.unmodifiableCollection(BY_KEY.values()); }
    static Item key(String key) { return BY_KEY.get(key); }
    static Item id(int id) { return ITEMS.get(id - 1); }
}
