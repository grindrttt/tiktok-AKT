package akt.studio.tiktok;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class AktUi {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    final Context context;
    final boolean dark;
    final int background;
    final int surface;
    final int tint;
    final int foreground;
    final int secondary;
    final int accent;
    final int strong;
    final int outline;
    private final int radius, stroke, buttonSize;

    AktUi(Context context, boolean dark) {
        this(context, dark, 0, 0, 20, 1, 48);
    }

    static AktUi withState(Context context, ModState state) {
        return withState(context, state, 0);
    }

    static AktUi withState(Context context, ModState state, int frame) {
        boolean dark = state.night() || new AppPrefs(context).dark(context);
        int accent = frame != 0 ? frame : Color.parseColor(state.value(dark ? "accent.dark" : "accent"));
        if (frame == 0 && android.os.Build.VERSION.SDK_INT >= 31 && state.enabled("accent.system")) {
            accent = context.getColor(dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_700);
        }
        return new AktUi(context, dark, accent, Integer.parseInt(state.value("appearance.surfaceTint")),
            Integer.parseInt(state.value("appearance.radius")), Integer.parseInt(state.value("appearance.stroke")),
            Integer.parseInt(state.value("appearance.buttonSize")));
    }

    private AktUi(Context context, boolean dark, int selectedColor, int surfaceTint, int radius, int stroke, int buttonSize) {
        this.context = context;
        this.dark = dark;
        background = dark ? 0xff181411 : 0xfffff0dd;
        int baseSurface = dark ? 0xff261e18 : 0xfffffaf2;
        surface = surfaceTint == 0 ? baseSurface : mix(baseSurface, selectedColor, surfaceTint, 100);
        tint = dark ? 0xff3d261a : 0xffffe0c4;
        foreground = dark ? 0xfffff0e2 : 0xff3b2116;
        secondary = dark ? 0xffd0ad96 : 0xff72503b;
        accent = legibleColor(selectedColor == 0 ? dark ? 0xffffa773 : 0xffa43e0c : selectedColor, surface);
        strong = selectedColor == 0 ? accent : selectedColor;
        outline = dark ? 0xff684938 : 0xffdfa987;
        this.radius = radius;
        this.stroke = stroke;
        this.buttonSize = buttonSize;
    }

    static int legibleColor(int desired, int background) {
        if (ratio(desired, background) >= 4.5) return desired;
        int destination = ratio(Color.BLACK, background) >= ratio(Color.WHITE, background) ? Color.BLACK : Color.WHITE;
        for (int step = 1; step <= 20; step++) {
            int shade = mix(desired, destination, step, 20);
            if (ratio(shade, background) >= 4.5) return shade;
        }
        return destination;
    }

    private static int mix(int from, int to, int amount, int scale) {
        return Color.rgb((Color.red(from) * (scale - amount) + Color.red(to) * amount) / scale,
            (Color.green(from) * (scale - amount) + Color.green(to) * amount) / scale,
            (Color.blue(from) * (scale - amount) + Color.blue(to) * amount) / scale);
    }

    private static double ratio(int a, int b) {
        double x = Color.luminance(a), y = Color.luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    int dp(float value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    TextView text(String value, int sp, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        return view;
    }

    TextView heading(String value, int sp) {
        TextView view = text(value, sp, foreground);
        view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        return view;
    }

    TextView mono(String value, int color) {
        TextView view = text(value, 12, color);
        view.setTypeface(Typeface.MONOSPACE);
        view.setLetterSpacing(.08f);
        return view;
    }

    Button button(String text, boolean primary, Runnable action) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(text);
        button.setTextSize(14);
        button.setTextColor(primary ? legibleColor(dark ? 0xff28150d : Color.WHITE, strong) : foreground);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(9), dp(6), dp(9), dp(6));
        button.setMinimumHeight(dp(buttonSize));
        button.setMinimumWidth(dp(48));
        button.setMinWidth(dp(48));
        button.setStateListAnimator(null);
        button.setBackground(ripple(primary ? strong : tint, primary ? strong : outline, primary ? 32 : 20));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    Button navigation(String label, AktIcon.Shape icon, boolean selected, boolean primary, Runnable action) {
        Button button = button(label, primary, action);
        button.setTextSize(11);
        button.setPadding(dp(2), dp(6), dp(2), dp(5));
        button.setMaxLines(2);
        button.setSelected(selected);
        if (!primary) {
            button.setBackground(ripple(selected ? surface : Color.TRANSPARENT, Color.TRANSPARENT, 24));
            button.setTextColor(legibleColor(foreground, selected ? surface : dockColor()));
        }
        int iconColor = primary ? legibleColor(Color.WHITE, strong) : legibleColor(accent, selected ? surface : dockColor());
        AktIcon drawable = new AktIcon(icon, iconColor, dp(21));
        button.setCompoundDrawablesWithIntrinsicBounds(null, drawable, null, null);
        button.setCompoundDrawablePadding(dp(2));
        return button;
    }

    GradientDrawable brandPanel() {
        int end = mix(surface, strong, dark ? 24 : 34, 100);
        GradientDrawable panel = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{surface, tint, end});
        panel.setCornerRadius(dp(radius));
        if (stroke > 0) panel.setStroke(dp(stroke), outline);
        return panel;
    }

    GradientDrawable dockPanel() {
        return shape(dockColor(), outline, 32);
    }

    private int dockColor() {
        return mix(tint, strong, dark ? 18 : 28, 100);
    }

    EditText input(String hint, String value, int maxLength, int type) {
        EditText field = new EditText(context);
        field.setTextColor(foreground);
        field.setHintTextColor(secondary);
        field.setTextSize(16);
        field.setInputType(type);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        boolean multiline = (type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        field.setSingleLine(!multiline);
        if (multiline) field.setMinLines(2);
        field.setPadding(dp(12), dp(9), dp(12), dp(9));
        field.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        field.setMinHeight(dp(48));
        field.setHint(hint);
        field.setBackground(shape(background, outline, 12));
        field.setText(value);
        return field;
    }

    GradientDrawable shape(int color, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (stroke != Color.TRANSPARENT && this.stroke > 0) drawable.setStroke(Math.max(1, dp(this.stroke)), stroke);
        return drawable;
    }

    RippleDrawable ripple(int color, int stroke, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x40ffffff : 0x20000000),
            shape(color, stroke, radius), null);
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    LinearLayout row() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    LinearLayout card() {
        LinearLayout card = column();
        card.setBackground(shape(surface, outline, radius));
        pad(card, 14);
        return card;
    }

    void pad(View view, int value) {
        int inset = dp(value);
        view.setPadding(inset, inset, inset, inset);
    }

    void fitSystemBars(View view) {
        if (android.os.Build.VERSION.SDK_INT < 35 || !(context instanceof android.app.Activity)) return;
        ((android.app.Activity) context).getWindow().setDecorFitsSystemWindows(false);
        int left = view.getPaddingLeft(), top = view.getPaddingTop();
        int right = view.getPaddingRight(), bottom = view.getPaddingBottom();
        view.setOnApplyWindowInsetsListener((target, insets) -> {
            android.graphics.Insets away = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
            target.setPadding(left + away.left, top + away.top, right + away.right, bottom + away.bottom);
            return android.view.WindowInsets.CONSUMED;
        });
    }

    void stack(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
        params.topMargin = dp(top);
        parent.addView(child, params);
    }

    void shareRow(LinearLayout parent, View child, int start) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP, 1);
        params.setMarginStart(dp(start));
        parent.addView(child, params);
    }

    ScrollView scroll(LinearLayout child) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(child, new ScrollView.LayoutParams(MATCH, WRAP));
        return scroll;
    }

    AlertDialog.Builder alert() {
        return new AlertDialog.Builder(context,
            dark ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert);
    }
}
