package akt.studio.tiktok;

import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class CollectionScreen {
    private final MainActivity activity;
    private final AktUi ui;
    private final CollectionViewState state;
    private final List<Clip> source;
    private final ClipAdapter adapter;
    private final LinearLayout root;
    private final TextView message;
    private final TextView count;
    private final EditText search;
    private final ListView list;

    CollectionScreen(MainActivity activity, AktUi ui, CollectionViewState state, List<Clip> source) {
        this.activity = activity;
        this.ui = ui;
        this.state = state;
        this.source = source;
        root = ui.column();
        ui.pad(root, 12);
        root.setFocusableInTouchMode(true);
        LinearLayout titleRow = ui.row();
        TextView heading = ui.heading("Коллекция", 27);
        titleRow.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        count = ui.mono("", ui.accent);
        titleRow.addView(count);
        ui.stack(root, titleRow, 0);

        search = ui.input("Название, автор, метка или ссылка", state.query, 150, InputType.TYPE_CLASS_TEXT);
        search.setContentDescription("Поиск по коллекции");
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((view, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
            activity.hideKeyboard(view);
            return true;
        });
        ui.stack(root, search, 9);

        LinearLayout filters = ui.row();
        ui.shareRow(filters, ui.button(state.filter.label, false, this::chooseFilter), 0);
        ui.shareRow(filters, ui.button(state.tag.isEmpty() ? "Все метки" : state.tag, false, this::chooseTag), 6);
        ui.shareRow(filters, ui.button("Порядок", false, this::chooseSort), 6);
        ui.stack(root, filters, 8);

        message = ui.text("", 15, ui.secondary);
        message.setGravity(Gravity.CENTER);
        ui.pad(message, 22);
        ui.stack(root, message, 12);

        adapter = new ClipAdapter();
        list = new ListView(activity);
        list.setAdapter(adapter);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, ui.dp(8), 0, ui.dp(6));
        list.setOnItemClickListener((parent, view, position, id) -> {
            activity.hideKeyboard(search);
            activity.showClip(adapter.getItem(position));
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                state.query = value.toString();
                update();
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        update();
    }

    View view() {
        return root;
    }

    private void update() {
        List<Clip> rows = state.apply(source);
        adapter.rows = rows;
        adapter.notifyDataSetChanged();
        count.setText(rows.size() + " / " + source.size());
        count.setContentDescription("Показано " + rows.size() + " из " + source.size());
        boolean empty = rows.isEmpty();
        message.setVisibility(empty ? View.VISIBLE : View.GONE);
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
        message.setText(source.isEmpty()
            ? "Здесь будут ваши ролики. Нажмите + или поделитесь ссылкой из TikTok."
            : "По этому запросу ничего не найдено. Измените поиск или фильтр.");
    }

    private void chooseFilter() {
        CollectionViewState.Filter[] filters = CollectionViewState.Filter.values();
        String[] labels = new String[filters.length];
        for (int i = 0; i < filters.length; i++) labels[i] = filters[i].label;
        activity.hideKeyboard(search);
        ui.alert().setTitle("Что показать").setSingleChoiceItems(labels, state.filter.ordinal(), (dialog, index) -> {
            state.filter = filters[index];
            dialog.dismiss();
            activity.showCollection();
        }).setNegativeButton("Отмена", null).show();
    }

    private void chooseSort() {
        CollectionViewState.Sort[] sorts = CollectionViewState.Sort.values();
        String[] labels = new String[sorts.length];
        for (int i = 0; i < sorts.length; i++) labels[i] = sorts[i].label;
        activity.hideKeyboard(search);
        ui.alert().setTitle("Порядок роликов").setSingleChoiceItems(labels, state.sort.ordinal(), (dialog, index) -> {
            state.sort = sorts[index];
            dialog.dismiss();
            update();
        }).setNegativeButton("Отмена", null).show();
    }

    private void chooseTag() {
        List<String> tags = new ArrayList<>(CollectionViewState.tags(source));
        tags.add(0, "Все метки");
        int selected = 0;
        for (int i = 1; i < tags.size(); i++) {
            if (tags.get(i).equalsIgnoreCase(state.tag)) selected = i;
        }
        activity.hideKeyboard(search);
        ui.alert().setTitle("Метки").setSingleChoiceItems(tags.toArray(new String[0]), selected, (dialog, index) -> {
            state.tag = index == 0 ? "" : tags.get(index);
            dialog.dismiss();
            activity.showCollection();
        }).setNegativeButton("Отмена", null).show();
    }

    private final class ClipAdapter extends BaseAdapter {
        private List<Clip> rows = Collections.emptyList();

        @Override public int getCount() { return rows.size(); }
        @Override public Clip getItem(int position) { return rows.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            RowHolder holder;
            if (recycled == null) {
                holder = new RowHolder();
            } else {
                holder = (RowHolder) recycled.getTag();
            }
            holder.bind(getItem(position));
            return holder.wrapper;
        }
    }

    private final class RowHolder {
        final LinearLayout wrapper = ui.column();
        final TextView title = ui.text("", 18, ui.foreground);
        final TextView details = ui.text("", 12, ui.accent);
        final TextView note = ui.text("", 14, ui.secondary);

        RowHolder() {
            LinearLayout card = ui.card();
            title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            note.setMaxLines(2);
            note.setEllipsize(TextUtils.TruncateAt.END);
            ui.stack(card, title, 0);
            ui.stack(card, details, 4);
            ui.stack(card, note, 5);
            wrapper.setPadding(0, 0, 0, ui.dp(8));
            ui.stack(wrapper, card, 0);
            wrapper.setTag(this);
        }

        void bind(Clip clip) {
            title.setText(clip.displayTitle());
            String subtitle = clip.link.category() + (clip.pinned ? " · Избранное" : "")
                + (clip.watched ? " · Просмотрено" : "") + (clip.tag.isEmpty() ? "" : " · " + clip.tag);
            details.setText(subtitle);
            note.setText(clip.note);
            note.setVisibility(clip.note.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }
}
