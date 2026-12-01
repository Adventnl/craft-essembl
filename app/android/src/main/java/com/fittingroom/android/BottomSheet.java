package com.fittingroom.android;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.View.MeasureSpec;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.function.Consumer;

final class BottomSheet {
    private final Activity activity;
    private final Ui ui;
    private final FrameLayout root;
    private final View shell;
    private final boolean wide;
    private final Runnable hideKeyboard;
    private final Consumer<String> onDismiss;
    private FrameLayout sheet, sheetPanel;
    private View sheetScrim, returnFocus;
    private ScrollView sheetScroll;
    private boolean sheetClosing;
    private String sheetKey = "";

    BottomSheet(Activity activity, Ui ui, FrameLayout root, View shell, boolean wide,
                Runnable hideKeyboard, Consumer<String> onDismiss) {
        this.activity = activity;
        this.ui = ui;
        this.root = root;
        this.shell = shell;
        this.wide = wide;
        this.hideKeyboard = hideKeyboard;
        this.onDismiss = onDismiss;
    }

    boolean exists() { return sheet != null; }
    View backPreview() { return sheetClosing ? null : sheetPanel; }

    void show(String key, String title, int direction, Consumer<LinearLayout> body) {
        if (sheetClosing) remove();
        boolean opening = sheet == null;
        int scroll = !opening && sheetKey.equals(key) && direction == 0 ? sheetScroll.getScrollY() : 0;
        if (opening) {
            returnFocus = activity.getCurrentFocus();
            sheet = new FrameLayout(activity);
            sheetScrim = new View(activity);
            sheetScrim.setBackgroundColor(0x79121B13);
            sheetScrim.setOnClickListener(view -> close());
            sheetScrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            sheet.addView(sheetScrim, new FrameLayout.LayoutParams(-1, -1));
            sheetPanel = new FrameLayout(activity);
            sheetPanel.setBackground(ui.shape(ui.surface, 24));
            sheetPanel.setClipToOutline(true);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(wide ? ui.dp(540) : -1, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            p.setMargins(ui.dp(8), 0, ui.dp(8), ui.dp(4));
            sheet.addView(sheetPanel, p);
            root.addView(sheet, root.getChildCount() - 1, new FrameLayout.LayoutParams(-1,-1));
            shell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }

        sheetKey = key;
        sheetPanel.setAccessibilityPaneTitle(title);
        sheetPanel.removeAllViews();
        LinearLayout stack = ui.column();
        View handle = new View(activity);
        handle.setBackground(ui.shape(ui.line, 10));
        LinearLayout.LayoutParams grip = new LinearLayout.LayoutParams(ui.dp(34), ui.dp(4));
        grip.gravity = Gravity.CENTER_HORIZONTAL;
        grip.topMargin = ui.dp(9);
        stack.addView(handle, grip);
        LinearLayout top = ui.row();
        top.setPadding(ui.dp(16),ui.dp(5),ui.dp(10),ui.dp(3));
        TextView heading = ui.heading(title, 23);
        top.addView(heading, new LinearLayout.LayoutParams(0,-2,1));
        top.addView(ui.iconButton("Close", "close", ui.white, ui.ink, this::close));
        stack.addView(top, ui.match());

        sheetScroll = new ScrollView(activity) {
            @Override protected void onMeasure(int width, int height) {
                int available = root.getHeight() - root.getPaddingTop()
                    - root.getPaddingBottom() - ui.dp(99);
                if (available > 0) height = MeasureSpec.makeMeasureSpec(
                    Math.min(MeasureSpec.getSize(height), available), MeasureSpec.AT_MOST);
                super.onMeasure(width, height);
            }
        };
        sheetScroll.setVerticalScrollBarEnabled(false);
        sheetScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout content = ui.column();
        content.setPadding(ui.dp(16), ui.dp(3), ui.dp(16), ui.dp(16));
        content.setFocusableInTouchMode(true);
        body.accept(content);
        sheetScroll.addView(content, new FrameLayout.LayoutParams(-1, -2));
        stack.addView(sheetScroll, ui.match());
        sheetPanel.addView(stack, new FrameLayout.LayoutParams(-1,-2));
        content.requestFocus();
        ScrollView current = sheetScroll;
        if (scroll > 0) current.post(() -> current.scrollTo(0, scroll));

        if (!Motion.enabled()) return;
        if (opening) {
            sheetScrim.setAlpha(0);
            sheetScrim.animate().alpha(1).setDuration(290).setInterpolator(Motion.CURRENT).start();
            Motion.enter(sheetPanel, 0, ui.dp(82), .975f, 440, 0);
        } else if (direction != 0) {
            Motion.enter(content, ui.dp(24 * direction), 0, .985f, 370, 0);
        } else if (scroll == 0) Motion.enter(content, 0, ui.dp(9), 1, 215, 0);
    }

    void close() {
        if (sheet == null || sheetClosing) return;
        hideKeyboard.run();
        if (!Motion.enabled()) { remove(); return; }
        sheetClosing = true;
        View barrier = new View(activity);
        barrier.setClickable(true);
        barrier.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sheet.addView(barrier, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout closing = sheet;
        sheetScrim.animate().alpha(0).setStartDelay(0).setDuration(175).setInterpolator(Motion.EXIT).start();
        sheetPanel.animate().alpha(0).translationY(ui.dp(95)).setStartDelay(0).setDuration(235)
            .setInterpolator(Motion.EXIT).withEndAction(() -> { if (closing == sheet) remove(); }).start();
    }

    private void remove() {
        if (sheet == null) return;
        sheetPanel.animate().cancel();
        sheetScrim.animate().cancel();
        root.removeView(sheet);
        onDismiss.accept(sheetKey);
        shell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        sheet = null;
        sheetPanel = null;
        sheetKey = "";
        sheetClosing = false;
        if (returnFocus != null && returnFocus.isAttachedToWindow()) returnFocus.requestFocus();
        returnFocus = null;
    }

    boolean isShowing(String key) { return sheet != null && !sheetClosing && sheetKey.equals(key); }
}
