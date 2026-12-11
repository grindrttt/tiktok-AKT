package akt.studio.tiktok;

import java.util.Locale;

final class Clip {
    static final int MAX_TITLE = 80;
    static final int MAX_NOTE = 600;
    static final int MAX_TAG = 36;

    final ClipLink link;
    final String title;
    final String note;
    final String tag;
    final boolean pinned;
    final boolean watched;
    final long addedAt;
    final long editedAt;

    Clip(ClipLink link, String title, String note, String tag, boolean pinned,
            boolean watched, long addedAt, long editedAt) {
        this.link = link;
        this.title = limit(title, MAX_TITLE);
        this.note = limit(note, MAX_NOTE);
        this.tag = limit(tag, MAX_TAG);
        this.pinned = pinned;
        this.watched = watched;
        this.addedAt = Math.max(0, addedAt);
        this.editedAt = Math.max(this.addedAt, editedAt);
    }

    String displayTitle() {
        if (!title.isEmpty()) return title;
        if (!link.author.isEmpty()) return link.author;
        return link.category();
    }

    Clip withDetails(String newTitle, String newNote, String newTag, boolean newPin, boolean newWatched, long time) {
        return new Clip(link, newTitle, newNote, newTag, newPin, newWatched, addedAt, time);
    }

    Clip withPinned(boolean newPin, long time) {
        return withDetails(title, note, tag, newPin, watched, time);
    }

    Clip withWatched(boolean newWatched, long time) {
        return withDetails(title, note, tag, pinned, newWatched, time);
    }

    boolean matches(String query) {
        return contains(title, query) || contains(note, query) || contains(tag, query)
            || contains(link.author, query) || contains(link.url, query);
    }

    private static boolean contains(String value, String query) {
        return value.toLowerCase(Locale.ROOT).contains(query);
    }

    static String limit(String value, int maxLength) {
        if (value == null) return "";
        String trimmed = value.trim();
        if (trimmed.length() <= maxLength) return trimmed;
        int end = Character.isHighSurrogate(trimmed.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
        return trimmed.substring(0, end);
    }
}
