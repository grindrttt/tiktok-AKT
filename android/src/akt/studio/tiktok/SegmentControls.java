package akt.studio.tiktok;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.LongConsumer;

final class SegmentControls {
    private static final int[] COLORS = {0xff26855e, 0xffc36430, 0xff496cce, 0xffb34567, 0xff9a5cbd};
    private final AktUi ui;
    private final ModState state;
    private final String source, video, author;
    private final LongConsumer seek;
    private List<Engine.Segment> segments = new ArrayList<>();
    private Engine.Skipper skipper = new Engine.Skipper();
    private final TextView message;
    private final Button undo, offer;
    private final SeekBar progress;
    private final View marks;
    private long position, duration, pending = -1;
    private long pendingUntil;
    private boolean tracking;
    private final Runnable changed;
    final LinearLayout view;

    SegmentControls(AktUi ui, ModState state, String source, String video, String author,
        LongConsumer seek, Runnable changed) {
        this.ui = ui; this.state = state; this.source = source; this.video = video; this.author = author;
        this.seek = seek; this.changed = changed;
        view = ui.column();
        progress = new SeekBar(ui.context);
        progress.setContentDescription("Позиция видео");
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.accent));
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user && !tracking) jump(p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { tracking = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                tracking = false;
                jump(s.getProgress());
            }
        });
        ui.stack(view, progress, 2);
        marks = new Marks(ui.context);
        view.addView(marks, new LinearLayout.LayoutParams(-1, ui.dp(9)));
        message = ui.text("", 14, ui.secondary);
        ui.stack(view, message, 3);
        Button editor = ui.button("Сегменты", false, this::edit);
        ui.stack(view, editor, 3);
        undo = ui.button("Отменить автопропуск", false, this::undo);
        undo.setVisibility(View.GONE);
        ui.stack(view, undo, 3);
        offer = ui.button("Пропустить сегмент", false, () -> {
            Engine.Segment at = offered();
            if (at != null) jump(at.end);
        });
        offer.setVisibility(View.GONE);
        ui.stack(view, offer, 3);
    }

    private void undo() {
        Engine.Segment last = skipper.undo();
        if (last == null) return;
        jump(last.start);
        undo.setVisibility(View.GONE);
        message.setText("Пропуск отменён");
    }

    void update(long time, long length, boolean ab, boolean advancing) {
        if (length <= 0) return;
        if (length != duration) {
            duration = length;
            reload();
            progress.setMax((int) Math.min(Integer.MAX_VALUE, length));
        }
        if (pending >= 0) {
            if (Math.abs(time - pending) > 400 && android.os.SystemClock.elapsedRealtime() < pendingUntil) return;
            pending = -1;
        }
        position = time;
        if (!tracking) progress.setProgress((int) time);
        boolean excluded = state.safe || ModActivity.contains(state.array("excluded"), author);
        JSONObject modes = state.group("segmentModes");
        Engine.Segment target = advancing ? skipper.target(segments, time, ab, modes, excluded) : null;
        if (target != null) {
            jump(target.end);
            undo.setVisibility(View.VISIBLE);
            if (Boolean.parseBoolean(state.effective("segments.notify", author, null).value)) {
                message.setText("Сегмент пропущен · " + seconds(target.start) + "–" + seconds(target.end));
            }
        }
        offer.setVisibility(!ab && !excluded && offered() != null ? View.VISIBLE : View.GONE);
    }

    private Engine.Segment offered() {
        for (Engine.Segment segment : segments) {
            if (segment.contains(position) && Engine.mode(state.group("segmentModes"), segment.category).equals("offer")) return segment;
        }
        return null;
    }

    private void jump(long time) {
        if (duration <= 0) return;
        pending = Math.max(0, Math.min(time, duration));
        pendingUntil = android.os.SystemClock.elapsedRealtime() + 1500L;
        seek.accept(pending);
    }

    void reload() {
        segments = state.safe ? new ArrayList<>() : Engine.segments(state.array("segments"), source, video, duration);
        marks.setContentDescription("Видимых сегментов · " + segments.stream()
            .filter(segment -> !Engine.mode(state.group("segmentModes"), segment.category).equals("off")).count());
        marks.invalidate();
    }

    private void edit() {
        if (duration <= 0) {
            Toast.makeText(ui.context, "Сначала дождитесь готовности и длительности ролика.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = new String[segments.size() + 1];
        options[0] = "Добавить отрезок";
        for (int i = 0; i < segments.size(); i++) {
            Engine.Segment seg = segments.get(i);
            options[i + 1] = label(seg.category) + " · " + seconds(seg.start) + "–" + seconds(seg.end);
        }
        ui.alert().setTitle("Сегменты этого ролика").setItems(options, (d, i) -> {
            if (i == 0) {
                if (state.safe) return;
                String[] categories = Engine.categories().toArray(new String[0]);
                String[] names = new String[categories.length];
                for (int n = 0; n < categories.length; n++) names[n] = label(categories[n]);
                ui.alert().setTitle("Категория").setItems(names, (pick, cat) -> enter(categories[cat])).show();
            } else {
                Engine.Segment segment = segments.get(i - 1);
                ui.alert().setTitle(options[i]).setItems(new String[]{"Перейти к началу", "Удалить"}, (action, selected) -> {
                    if (selected == 0) jump(segment.start);
                    else ui.alert().setTitle("Удалить сегмент?").setNegativeButton("Отмена", null)
                        .setPositiveButton("Удалить", (confirm, which) -> remove(segment)).show();
                }).show();
            }
        }).setNegativeButton("Закрыть", null).show();
    }

    private void remove(Engine.Segment target) {
        org.json.JSONArray all = state.array("segments"), copy = new org.json.JSONArray();
        boolean removed = false;
        for (int i = 0; i < all.length(); i++) {
            JSONObject item = all.optJSONObject(i);
            if (!removed && target.source.equals(item.optString("source")) && target.video.equals(item.optString("video"))
                && target.category.equals(item.optString("category")) && target.start == item.optLong("start") && target.end == item.optLong("end")) {
                removed = true;
            } else copy.put(item);
        }
        try {
            state.update("segments", copy);
            reload();
            changed.run();
        } catch (IllegalArgumentException ex) { Toast.makeText(ui.context, ex.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    private void enter(String category) {
        LinearLayout form = ui.column();
        ui.pad(form, 12);
        EditText first = ui.input("Начало в секундах", seconds(position).replace(" с", ""), 12, InputType.TYPE_CLASS_TEXT);
        EditText last = ui.input("Конец в секундах", seconds(Math.min(position + 2000, duration)).replace(" с", ""), 12, InputType.TYPE_CLASS_TEXT);
        ui.stack(form, ui.text("Начало и конец в секундах", 15, ui.foreground), 0);
        ui.stack(form, first, 5);
        ui.stack(form, last, 5);
        android.app.AlertDialog dialog = ui.alert().setTitle(label(category)).setView(form).setNegativeButton("Отмена", null)
            .setPositiveButton("Добавить", null).show();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                long start = Engine.time(first.getText().toString()), end = Engine.time(last.getText().toString());
                ModState.require(Engine.range(start, end, duration), "Начало должно быть раньше конца в пределах ролика");
                state.update("segments", ModActivity.copied(state.array("segments")).put(new Engine.Segment(source, video, category, start, end).json()));
                reload();
                changed.run();
                dialog.dismiss();
            } catch (IllegalArgumentException ex) { last.setError(ex.getMessage()); }
        });
    }

    private static String label(String category) {
        return new String[]{"Спонсор", "Самореклама", "Вступление", "Концовка", "Призыв подписаться"}
            [Engine.categories().indexOf(category)];
    }

    static String seconds(long time) { return String.format(Locale.ROOT, "%.3f с", time / 1000.0); }

    private final class Marks extends View {
        private final Paint paint = new Paint();
        Marks(Context context) { super(context); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (duration <= 0) return;
            for (Engine.Segment segment : segments) {
                if (Engine.mode(state.group("segmentModes"), segment.category).equals("off")) continue;
                paint.setColor(COLORS[Engine.categories().indexOf(segment.category)]);
                float left = segment.start * (getWidth() - 2 * ui.dp(16f)) / (float) duration + ui.dp(16);
                float right = segment.end * (getWidth() - 2 * ui.dp(16f)) / (float) duration + ui.dp(16);
                canvas.drawRect(left, 0, right, getHeight(), paint);
            }
        }
    }
}
