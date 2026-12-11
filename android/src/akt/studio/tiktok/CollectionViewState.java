package akt.studio.tiktok;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

final class CollectionViewState {
    enum Filter {
        ALL("Все"), PINNED("Избранное"), UNWATCHED("К просмотру"), WATCHED("Просмотрено");

        final String label;

        Filter(String label) {
            this.label = label;
        }

        boolean accepts(Clip clip) {
            switch (this) {
                case PINNED: return clip.pinned;
                case UNWATCHED: return !clip.watched;
                case WATCHED: return clip.watched;
                default: return true;
            }
        }
    }

    enum Sort {
        RECENT("Сначала новые", Comparator.comparingLong((Clip clip) -> clip.addedAt).reversed()),
        EDITED("Недавно изменённые", Comparator.comparingLong((Clip clip) -> clip.editedAt).reversed()),
        TITLE("По названию", Comparator.comparing(Clip::displayTitle, String.CASE_INSENSITIVE_ORDER));

        final String label;
        final Comparator<Clip> order;

        Sort(String label, Comparator<Clip> order) {
            this.label = label;
            this.order = order.thenComparing(clip -> clip.link.key);
        }
    }

    Filter filter = Filter.ALL;
    Sort sort = Sort.RECENT;
    String query = "";
    String tag = "";

    List<Clip> apply(List<Clip> records) {
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        List<Clip> rows = new ArrayList<>();
        for (Clip clip : records) {
            if (filter.accepts(clip) && (tag.isEmpty() || tag.equalsIgnoreCase(clip.tag)) && clip.matches(normalized)) {
                rows.add(clip);
            }
        }
        rows.sort(sort.order);
        return rows;
    }

    static Set<String> tags(List<Clip> records) {
        Set<String> tags = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Clip clip : records) {
            if (!clip.tag.isEmpty()) tags.add(clip.tag);
        }
        return tags;
    }
}
