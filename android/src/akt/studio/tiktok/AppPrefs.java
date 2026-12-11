package akt.studio.tiktok;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

final class AppPrefs {
    enum Theme {
        SYSTEM("Как в системе"), LIGHT("Персиковая"), DARK("Тёмная");

        final String label;

        Theme(String label) {
            this.label = label;
        }
    }

    final SharedPreferences data;

    AppPrefs(Context context) {
        data = context.getSharedPreferences("akt-app", Context.MODE_PRIVATE);
    }

    Theme theme() {
        return Theme.values()[flag("theme", 0, Theme.values().length)];
    }

    boolean dark(Context context) {
        if (theme() != Theme.SYSTEM) return theme() == Theme.DARK;
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    void theme(Theme theme) {
        data.edit().putInt("theme", theme.ordinal()).apply();
    }

    GlyphEngine.Pattern pattern() {
        return GlyphEngine.Pattern.values()[flag("pattern", 0, GlyphEngine.Pattern.values().length)];
    }

    void pattern(GlyphEngine.Pattern pattern) {
        data.edit().putInt("pattern", pattern.ordinal()).apply();
    }

    boolean pulse() {
        return data.getBoolean("pulse", true);
    }

    void pulse(boolean enabled) {
        data.edit().putBoolean("pulse", enabled).apply();
    }

    boolean reduceMotion() {
        return data.getBoolean("reduce-motion", false);
    }

    void reduceMotion(boolean enabled) {
        data.edit().putBoolean("reduce-motion", enabled).apply();
    }

    int lastDuration() {
        return Math.max(1, Math.min(FocusTimer.MAX_SECONDS, data.getInt("last-duration", 30)));
    }

    void lastDuration(int seconds) {
        data.edit().putInt("last-duration", seconds).apply();
    }

    private int flag(String key, int fallback, int enumLength) {
        int value = data.getInt(key, fallback);
        return value >= 0 && value < enumLength ? value : fallback;
    }
}
