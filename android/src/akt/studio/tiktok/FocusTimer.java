package akt.studio.tiktok;

final class FocusTimer {
    static final int MAX_SECONDS = 3600;
    private long deadline;
    private int duration;

    boolean running() {
        return deadline != 0;
    }

    void start(int seconds, long now) {
        if (seconds < 1 || seconds > MAX_SECONDS) throw new IllegalArgumentException("Timer duration out of range");
        duration = seconds;
        deadline = now + duration * 1000L;
    }

    void restore(int seconds, long until, long now) {
        if (seconds >= 1 && seconds <= MAX_SECONDS && until > now && until - now <= seconds * 1000L) {
            deadline = until;
            duration = seconds;
        }
    }

    boolean finishIfDue(long now) {
        if (!running() || now < deadline) return false;
        stop();
        return true;
    }

    void stop() {
        deadline = 0;
    }

    int remaining(long now) {
        if (!running()) return -1;
        return (int) Math.max(0, (deadline - now + 999L) / 1000L);
    }

    int duration() {
        return duration;
    }

    long deadline() {
        return deadline;
    }
}
