package com.fittingroom.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;

final class Ui {
    final Context context;
    final int surface, white, ink, muted, line, olive, onOlive, tint, panel, canvas, yellow, peach, danger;
    private final Map<Integer, Typeface> fonts = new HashMap<>();

    Ui(Context context) {
        this.context = context;
        boolean dark = (context.getResources().getConfiguration().uiMode & 0x30) == 0x20;
        surface = color(dark ? "#181D18" : "#F7F6EF");
        white = color(dark ? "#222923" : "#FFFEF9");
        ink = color(dark ? "#F3F3E9" : "#19241B");
        muted = color(dark ? "#BBC5B6" : "#585F51");
        line = color(dark ? "#465141" : "#DADFD2");
        olive = color(dark ? "#C1DAA9" : "#304E37");
        onOlive = color(dark ? "#1E3020" : "#FFFEF6");
        tint = color(dark ? "#344734" : "#DFE9D5");
        panel = color(dark ? "#29372B" : "#EBEEE2");
        canvas = color("#EAEEE1");
        yellow = color("#E5E8BC");
        peach = color(dark ? "#48362C" : "#F0E2D2");
        danger = color(dark ? "#FFB4A5" : "#923E30");
        fonts.put(400, context.getResources().getFont(R.font.inter));
    }

    private static int color(String hex) { return Color.parseColor(hex); }

    int dp(float value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }

    Typeface font(int weight) {
        Typeface known = fonts.get(weight);
        if (known != null) return known;
        Typeface value = Typeface.create(fonts.get(400), weight, false);
        fonts.put(weight, value);
        return value;
    }

    TextView text(String text, int sp, int weight, int color) {
        TextView v = new TextView(context);
        v.setText(text);
        v.setTextSize(sp);
        v.setTypeface(font(weight));
        v.setTextColor(color);
        v.setIncludeFontPadding(false);
        if (sp >= 24) v.setLetterSpacing(-.038f);
        else if (sp >= 16) v.setLetterSpacing(-.016f);
        return v;
    }

    TextView heading(String title, int size) {
        TextView v = text(title, size, 735, ink);
        v.setAccessibilityHeading(true);
        return v;
    }

    TextView body(String label) {
        TextView v = text(label, 14, 440, muted);
        v.setLineSpacing(dp(4), 1);
        return v;
    }

    LinearLayout column() {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    LinearLayout row() {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        return row;
    }

    GradientDrawable shape(int fill, float radius) { return shape(fill, radius, Color.TRANSPARENT); }

    GradientDrawable shape(int fill, float radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radius));
        if (stroke != Color.TRANSPARENT) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    View button(String label, String icon, int fill, int color, boolean round, Runnable action) {
        LinearLayout control = row();
        control.setMinimumHeight(dp(48));
        control.setGravity(Gravity.CENTER);
        control.setPadding(dp(round ? 12 : 14), dp(8), dp(round ? 12 : 14), dp(8));
        if (icon != null) control.addView(new Glyph(context, icon, color, 19), new LinearLayout.LayoutParams(dp(21),dp(22)));
        if (label != null) {
            TextView text = text(label, 13, 685, color);
            text.setGravity(Gravity.CENTER);
            if (icon != null) {
                LinearLayout.LayoutParams params = wrap();
                params.setMarginStart(dp(8));
                control.addView(text, params);
            } else control.addView(text);
        }
        activate(control, label, fill, round ? 50 : 13, fill == white ? line : Color.TRANSPARENT, action);
        return control;
    }

    View iconButton(String label, String icon, int fill, int color, Runnable action) {
        FrameLayout control = new FrameLayout(context);
        control.setMinimumWidth(dp(48));
        control.setMinimumHeight(dp(48));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER);
        control.addView(new Glyph(context, icon, color, 21), p);
        activate(control, label, fill, 50, Color.TRANSPARENT, action);
        return control;
    }

    void activate(View view, String description, int color, int radius, int border, Runnable action) {
        view.setBackground(shape(color, radius, border));
        view.setForeground(new RippleDrawable(ColorStateList.valueOf(0x283D6244), null, shape(Color.WHITE, radius)));
        if (description != null) view.setContentDescription(description);
        view.setFocusable(true);
        view.setOnClickListener(clicked -> action.run());
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
                if (host.isSelected()) info.setSelected(true);
            }
        });
        Motion.press(view);
    }

    View chip(String label, boolean active, Runnable action) {
        View v = button(label, null, active ? olive : white, active ? onOlive : ink, true, action);
        v.setSelected(active);
        return v;
    }

    EditText input(String hint, String value, int max) {
        EditText edit = new EditText(context);
        edit.setTypeface(font(470));
        edit.setTextSize(14);
        edit.setTextColor(ink);
        edit.setHintTextColor(muted);
        edit.setHint(hint);
        edit.setText(value);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        edit.setSingleLine(true);
        edit.setSelectAllOnFocus(false);
        edit.setMinimumHeight(dp(50));
        edit.setPadding(dp(14), dp(8), dp(14), dp(8));
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        edit.setBackground(shape(white, 12, line));
        edit.setOnFocusChangeListener((target, focused) -> {
            edit.setBackground(shape(white, 12, focused ? olive : line));
            if (focused) Motion.pop(edit);
        });
        return edit;
    }

    LinearLayout.LayoutParams match() { return new LinearLayout.LayoutParams(-1, -2); }
    LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(-2, -2); }

    void add(LinearLayout parent, View view, int top) {
        LinearLayout.LayoutParams p = match();
        p.topMargin = dp(top);
        parent.addView(view, p);
    }

    void space(LinearLayout parent, int gap) {
        parent.addView(new View(context), new LinearLayout.LayoutParams(-1, dp(gap)));
    }

    void equal(LinearLayout row, View first, View second, int gap) {
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, -1, 1f);
        a.setMarginEnd(dp(gap));
        row.addView(first, a);
        row.addView(second, new LinearLayout.LayoutParams(0, -1, 1f));
    }

    void enable(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1 : .42f);
    }
}
