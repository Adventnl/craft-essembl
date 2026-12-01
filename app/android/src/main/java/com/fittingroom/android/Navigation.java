package com.fittingroom.android;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.Consumer;

final class Navigation extends FrameLayout {
    private final Ui ui;
    private final View indicator;
    private final View[] targets = new View[Destination.values().length];
    private final Glyph[] glyphs = new Glyph[targets.length];
    private final TextView[] labels = new TextView[targets.length];
    private int current = -1;

    Navigation(Ui ui, boolean wide, Consumer<Destination> navigate, Runnable quick) {
        super(ui.context);
        this.ui = ui;
        setBackgroundColor(ui.surface);
        setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(4));
        setMinimumHeight(ui.dp(69));
        indicator = new View(ui.context);
        indicator.setBackground(ui.shape(ui.tint, 32));
        indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(indicator, new FrameLayout.LayoutParams(ui.dp(49), ui.dp(30), Gravity.TOP | Gravity.START));
        LinearLayout buttons = wide ? ui.column() : ui.row();
        buttons.setGravity(wide ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        addView(buttons, new FrameLayout.LayoutParams(-1, wide ? -1 : -2));
        for (Destination destination : Destination.values()) {
            int i = destination.ordinal();
            LinearLayout button = ui.column();
            button.setGravity(Gravity.CENTER);
            button.setPadding(0, ui.dp(5), 0, ui.dp(4));
            Glyph glyph = new Glyph(ui.context, destination.icon, ui.muted, 21);
            button.addView(glyph, new LinearLayout.LayoutParams(ui.dp(38), ui.dp(29)));
            TextView text = ui.text(destination.label, 11, 650, ui.muted);
            text.setGravity(Gravity.CENTER);
            button.addView(text, new LinearLayout.LayoutParams(-1,-2));
            button.setMinimumHeight(ui.dp(55));
            ui.activate(button, destination.label, Color.TRANSPARENT, 13, Color.TRANSPARENT, () -> {
                if (current != i) navigate.accept(destination); else Motion.pop(glyph);
            });
            buttons.addView(button, wide ? ui.match() : new LinearLayout.LayoutParams(0, -2, 1f));
            targets[i] = button;
            glyphs[i] = glyph;
            labels[i] = text;
        }
        View plus = ui.iconButton("Quick actions", "plus", ui.olive, ui.onOlive, quick);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ui.dp(49),ui.dp(49));
        if (wide) { p.gravity = Gravity.CENTER_HORIZONTAL; p.topMargin = ui.dp(10); }
        else p.setMarginStart(ui.dp(4));
        buttons.addView(plus,p);
        addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob) -> moveIndicator(false));
    }

    void select(Destination destination) {
        int index = destination.ordinal();
        if (index == current) return;
        boolean animate = current >= 0 && Motion.enabled();
        for (int i = 0; i < targets.length; i++) {
            boolean active = i == index;
            targets[i].setSelected(active);
            glyphs[i].tint(active ? ui.olive : ui.muted);
            labels[i].setTextColor(active ? ui.olive : ui.muted);
        }
        current = index;
        moveIndicator(animate);
        if (animate) Motion.pop(glyphs[index]);
    }

    private void moveIndicator(boolean animate) {
        if (current < 0 || targets[current].getWidth() == 0) return;
        View target = targets[current];
        float x = target.getLeft() + (target.getWidth() - indicator.getWidth()) / 2f;
        float y = target.getTop() + ui.dp(4);
        indicator.animate().cancel();
        if (animate) indicator.animate().translationX(x).translationY(y).setDuration(425).setInterpolator(Motion.SETTLE).start();
        else { indicator.setTranslationX(x); indicator.setTranslationY(y); }
    }
}
