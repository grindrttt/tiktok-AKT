package akt.studio.tiktok;

import java.util.ArrayDeque;

final class AktJournal {
    private static final ArrayDeque<String> NETWORK = new ArrayDeque<>();
    private static final ArrayDeque<String> RULES = new ArrayDeque<>();

    static synchronized void network(String event) {
        add(NETWORK, "www.tiktok.com · встроенный плеер · " + event);
    }

    static synchronized void rule(Engine.Decision decision) {
        add(RULES, "Правило " + (decision.index + 1) + " · " + decision.action);
    }

    static synchronized String network() { return String.join("\n", NETWORK); }
    static synchronized String rules() { return String.join("\n", RULES); }

    private static void add(ArrayDeque<String> journal, String message) {
        if (journal.size() == 30) journal.removeFirst();
        journal.addLast(message);
    }
}
