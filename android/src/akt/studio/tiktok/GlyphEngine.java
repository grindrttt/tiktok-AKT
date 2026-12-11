package akt.studio.tiktok;

final class GlyphEngine {
    static final int GRID = 25;

    enum Pattern {
        ORBIT("Орбита"), WAVE("Сигнал"), HEART("Сердце"), COMET("Комета"), SPIRAL("Спираль"), DIAMOND("Кристалл");

        final String label;

        Pattern(String label) {
            this.label = label;
        }
    }

    enum Signal { NONE, SAVED, DONE }

    private static final String[] NUMBERS = {
        "0755570", "0262227", "0717477", "0717170", "0557111",
        "0747170", "0747570", "0711222", "0757570", "0757170"
    };

    private GlyphEngine() {}

    static void render(boolean[] pixels, Pattern pattern, Signal signal, double phase, int seconds, int total) {
        String text = seconds < 0 ? "" : Integer.toString(seconds);
        for (int y = 0; y < GRID; y++) {
            for (int x = 0; x < GRID; x++) {
                double dx = x - 12;
                double dy = y - 12;
                double radius = Math.hypot(dx, dy);
                boolean lit;
                if (signal == Signal.SAVED) {
                    lit = (dx >= -8 && dx <= -2 && Math.abs(dy - dx - 7) < 1.25)
                        || (dx >= -2 && dx <= 8 && Math.abs(dy + dx - 3) < 1.25);
                } else if (signal == Signal.DONE) {
                    lit = Math.abs(radius - 10) < .75 || (Math.abs(dx) <= 1 && (dy >= -7 && dy <= 2 || dy == 6));
                } else if (seconds >= 0) {
                    lit = digit(text, x, y) || (Math.abs(radius - 10.5) <= .7 &&
                        positiveAngle(Math.atan2(dx, -dy)) < 2 * Math.PI * seconds / Math.max(1, total));
                } else {
                    lit = patternPixel(pattern, phase, dx, dy, radius);
                }
                pixels[y * GRID + x] = lit;
            }
        }
    }

    private static boolean patternPixel(Pattern pattern, double phase, double dx, double dy, double radius) {
        double angle = Math.atan2(dy, dx);
        switch (pattern) {
            case ORBIT:
                return (radius > 8.3 && radius < 10 && Math.cos(angle - phase) > -.45) || radius < 1.6;
            case WAVE:
                return Math.abs(dx) < 10 && Math.abs(dy - Math.sin(dx / 3 + phase) * 4.5) < .9;
            case HEART:
                double a = dx / (8 + .5 * Math.sin(phase * 2));
                double b = -dy / 8.5;
                return Math.pow(a * a + b * b - 1, 3) - a * a * b * b * b < 0;
            case COMET:
                double orbitX = 7.5 * Math.cos(phase);
                double orbitY = 7.5 * Math.sin(phase);
                double trail = positiveAngle(phase - angle);
                return Math.hypot(dx - orbitX, dy - orbitY) <= 2.4 ||
                    (trail < 2.55 && Math.abs(radius - 7.5) <= (2.55 - trail) * .55);
            case SPIRAL:
                return radius < 10.5 && (radius < 1.3 || Math.cos(radius * .95 - angle - phase) > .84);
            case DIAMOND:
                double distance = Math.abs(dx) + Math.abs(dy);
                return Math.abs(distance - 10) < .8 || Math.abs(distance - (4 + 2 * Math.sin(phase))) < .6;
            default:
                return false;
        }
    }

    private static double positiveAngle(double angle) {
        double wrapped = angle % (2 * Math.PI);
        return wrapped < 0 ? wrapped + 2 * Math.PI : wrapped;
    }

    private static boolean digit(String text, int x, int y) {
        int row = y - 9;
        int left = (GRID - (text.length() * 4 - 1)) / 2;
        int offset = x - left;
        if (row < 0 || row > 6 || offset < 0 || offset >= text.length() * 4 || offset % 4 == 3) return false;
        String bitmap = NUMBERS[text.charAt(offset / 4) - '0'];
        return ((bitmap.charAt(row) - '0') & (4 >> (offset % 4))) != 0;
    }
}
