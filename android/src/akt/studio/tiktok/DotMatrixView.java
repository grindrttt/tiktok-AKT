package akt.studio.tiktok;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

final class DotMatrixView extends View {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean[] pixels = new boolean[GlyphEngine.GRID * GlyphEngine.GRID];
    private final FocusTimer timer;
    private final AppPrefs prefs;
    private final GlyphEngine.Pattern previewPattern;
    private GlyphEngine.Signal signal = GlyphEngine.Signal.NONE;
    private long visibleUntil;

    DotMatrixView(Context context, FocusTimer timer, AppPrefs prefs, GlyphEngine.Pattern previewPattern) {
        super(context);
        this.timer = timer;
        this.prefs = prefs;
        this.previewPattern = previewPattern;
        updateAccessibility();
    }

    void signal(GlyphEngine.Signal value, long millis) {
        signal = value;
        visibleUntil = SystemClock.elapsedRealtime() + millis;
        updateAccessibility();
        invalidate();
    }

    void updateAccessibility() {
        GlyphEngine.Pattern pattern = previewPattern == null ? prefs.pattern() : previewPattern;
        String description = "Глиф «" + pattern.label + "»";
        if (signal == GlyphEngine.Signal.SAVED) description = "Глиф: ролик сохранён";
        if (signal == GlyphEngine.Signal.DONE) description = "Глиф: время вышло";
        if (signal == GlyphEngine.Signal.NONE && timer != null && timer.running()) description = "Глиф таймера";
        setContentDescription(description);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = SystemClock.elapsedRealtime();
        if (signal != GlyphEngine.Signal.NONE && now >= visibleUntil) {
            signal = GlyphEngine.Signal.NONE;
            updateAccessibility();
        }
        boolean motion = previewPattern == null && !prefs.reduceMotion() && ValueAnimator.areAnimatorsEnabled();
        int remaining = timer == null ? -1 : timer.remaining(now);
        int duration = timer == null ? 0 : timer.duration();
        GlyphEngine.Pattern pattern = previewPattern == null ? prefs.pattern() : previewPattern;
        GlyphEngine.render(pixels, pattern, signal, motion ? (now % 600_000L) / 840.0 : 0, remaining, duration);
        float side = Math.min(getWidth(), getHeight());
        float stride = side / GlyphEngine.GRID;
        float left = (getWidth() - side) / 2;
        float top = (getHeight() - side) / 2;
        for (int index = 0; index < pixels.length; index++) {
            int x = index % GlyphEngine.GRID;
            int y = index / GlyphEngine.GRID;
            brush.setColor(pixels[index] ? 0xffffa05b : 0xff4b2e20);
            canvas.drawCircle(left + (x + .5f) * stride, top + (y + .5f) * stride,
                stride * (pixels[index] ? .28f : .16f), brush);
        }
        if (isShown()) {
            if (motion || remaining >= 0) postInvalidateDelayed(motion ? 55L : 250L);
            else if (signal != GlyphEngine.Signal.NONE) postInvalidateDelayed(Math.max(1L, visibleUntil - now));
        }
    }

    @Override protected void onVisibilityChanged(View view, int visibility) {
        super.onVisibilityChanged(view, visibility);
        if (visibility == VISIBLE) invalidate();
    }
}
