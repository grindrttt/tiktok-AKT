package akt.studio.tiktok;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class CoreChecks {
    private static int passed;

    public static void main(String[] args) {
        links();
        collection();
        timer();
        pixels();
        System.out.println("AKT core checks passed: " + passed);
    }

    private static void links() {
        ClipLink full = ClipLink.parse("https://m.tiktok.com/@mini.clip/video/7300000000000000001?share=abc#x");
        check(full != null && full.url.equals("https://www.tiktok.com/@mini.clip/video/7300000000000000001"), "canonical URL");
        check(full.canEmbed() && full.category().equals("Видео"), "full player");
        check(full.playerUrl().endsWith("/7300000000000000001"), "player ID");
        check(ClipLink.parse("https://www.tiktok.com/@clip/photo/7300000000000000002").category().equals("Фото"), "photo link");
        check(!ClipLink.parse("https://vm.tiktok.com/ZM444x/?ref=share").canEmbed(), "short link opens externally");
        check(ClipLink.parse("https://m.tiktok.com/t/ZM444x/").url.equals("https://www.tiktok.com/t/ZM444x/"), "web short link");
        check(ClipLink.fromText("Сначала https://example.com/ и потом «https://vt.tiktok.com/ZM789x/!»").key
            .equals("https://vt.tiktok.com/ZM789x/"), "sharing text extraction");
        for (String invalid : new String[]{"https://tiktok.com.evil.example/t/ZM444x/", "https://tiktok.com@evil.example/t/ZM444x/",
                "https://someone@tiktok.com/t/ZM444x/", "https://tiktok.com:443/t/ZM444x/", "http://tiktok.com/t/ZM444x/",
                "https://tiktok.com/@test", "https://vm.tiktok.com/%2fBAD/", "https://%74iktok.com/t/ZM444x/"}) {
            check(ClipLink.parse(invalid) == null, "rejected URL " + invalid);
        }
    }

    private static void collection() {
        Clip first = clip("One", "Тёплый свет", "Фильмы", false, false, 1);
        Clip second = clip("Two", "Рисунок", "фильмы", true, true, 2);
        Clip third = clip("Three", "Сигнал", "Идеи", true, false, 3);
        List<Clip> source = Arrays.asList(first, second, third);
        CollectionViewState state = new CollectionViewState();
        check(state.apply(source).get(0) == third, "newest first");
        state.filter = CollectionViewState.Filter.PINNED;
        check(state.apply(source).equals(Arrays.asList(third, second)), "favorites filter");
        state.filter = CollectionViewState.Filter.UNWATCHED;
        state.tag = "ФИЛЬМЫ";
        state.query = "  СВЕТ ";
        check(state.apply(source).equals(Arrays.asList(first)), "combined UTF-8 search and tag filter");
        state.query = "missing";
        check(state.apply(source).isEmpty(), "no results");
        state.query = "";
        state.tag = "";
        state.filter = CollectionViewState.Filter.WATCHED;
        check(state.apply(source).equals(Arrays.asList(second)), "watched filter");
        state.filter = CollectionViewState.Filter.ALL;
        state.sort = CollectionViewState.Sort.TITLE;
        check(state.apply(source).equals(Arrays.asList(first, third, second)), "alphabetical sort");
        check(CollectionViewState.tags(source).size() == 2, "case-insensitive tag grouping");
        check(first.withWatched(true, 5).addedAt == 1 && first.withWatched(true, 5).watched, "status update preserves added time");
        check(Clip.limit("a😀", 2).equals("a"), "Unicode character boundary");
    }

    private static Clip clip(String title, String note, String tag, boolean pinned, boolean watched, int id) {
        ClipLink link = ClipLink.parse("https://www.tiktok.com/@akt/video/123456789012345678" + id);
        return new Clip(link, title, note, tag, pinned, watched, id, id);
    }

    private static void timer() {
        FocusTimer timer = new FocusTimer();
        timer.start(2, 1_000);
        check(timer.remaining(1_500) == 2, "timer rounds useful seconds up");
        check(timer.remaining(2_000) == 1, "timer halfway");
        check(!timer.finishIfDue(2_999) && timer.finishIfDue(3_000), "timer deadline");
        check(!timer.running() && !timer.finishIfDue(4_000), "timer completes once");
        timer.restore(60, 9_000, 5_000);
        check(timer.running() && timer.remaining(5_000) == 4, "timer saved deadline restore");
        timer.stop();
        timer.restore(60, 900_000, 500);
        check(!timer.running(), "ignores improbable elapsed clock after reboot");
        try {
            timer.start(3601, 200);
            throw new AssertionError("Invalid timer accepted");
        } catch (IllegalArgumentException expected) {
            passed++;
        }
    }

    private static void pixels() {
        boolean[] frame = new boolean[GlyphEngine.GRID * GlyphEngine.GRID];
        Set<Integer> designs = new HashSet<>();
        for (GlyphEngine.Pattern pattern : GlyphEngine.Pattern.values()) {
            GlyphEngine.render(frame, pattern, GlyphEngine.Signal.NONE, 0, -1, 0);
            int dots = 0;
            for (boolean lit : frame) if (lit) dots++;
            check(dots > 10 && dots < 500, pattern.label + " visible in static mode");
            designs.add(Arrays.hashCode(frame));
        }
        check(designs.size() == GlyphEngine.Pattern.values().length, "all patterns differ");
        GlyphEngine.render(frame, GlyphEngine.Pattern.ORBIT, GlyphEngine.Signal.NONE, 0, 3600, 3600);
        boolean[] full = frame.clone();
        GlyphEngine.render(frame, GlyphEngine.Pattern.ORBIT, GlyphEngine.Signal.NONE, 0, 17, 3600);
        check(!Arrays.equals(full, frame), "render changes as countdown advances");
        GlyphEngine.render(frame, GlyphEngine.Pattern.ORBIT, GlyphEngine.Signal.SAVED, 0, -1, 0);
        boolean[] saved = frame.clone();
        GlyphEngine.render(frame, GlyphEngine.Pattern.ORBIT, GlyphEngine.Signal.DONE, 0, -1, 0);
        check(!Arrays.equals(saved, frame), "save and finish have distinct signals");
    }

    private static void check(boolean outcome, String label) {
        if (!outcome) throw new AssertionError(label);
        passed++;
    }
}
