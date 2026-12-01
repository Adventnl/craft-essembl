package com.fittingroom.android;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public final class MainActivity extends Activity {
    private static final String[] DESTINATIONS = {"Today", "Wardrobe", "Studio", "Catalog"};
    private static final String[] NAV_ICONS = {"today", "hanger", "studio", "grid"};
    Ui ui;
    Photos photos;
    Garments garments;
    Stylist stylist;
    Wardrobe wardrobe;
    Screens screens;
    Studio studio;
    PhotoFlow photoFlow;
    StyleProfile style;

    private FrameLayout root, pages, noticeHolder, sheet, sheetPanel;
    private LinearLayout header, shell;
    private Navigation navigation;
    private View sheetScrim;
    private ScrollView screen;
    private ScrollView sheetScroll;
    private View returnFocus;
    private int tab;
    private boolean wide;
    private boolean sheetClosing;
    private String sheetKey = "";
    private Runnable clearNotice;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        garments = new Garments(this);
        photos = new Photos(this, garments);
        stylist = new Stylist(this);
        wardrobe = new Wardrobe(this);
        screens = new Screens(this);
        studio = new Studio(this);
        photoFlow = new PhotoFlow(this);
        style = new StyleProfile(this);
        wide = getResources().getConfiguration().screenWidthDp >= 640;
        if (state != null) {
            tab = state.getInt("tab");
            screens.restore(state);
            studio.restore(state);
            style.restore(state);
        }

        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarContrastEnforced(false);

        root = new FrameLayout(this);
        root.setBackgroundColor(ui.surface);
        root.setClipChildren(false);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int bottom = Math.max(bars.bottom, insets.getInsets(WindowInsets.Type.ime()).bottom);
                view.setPadding(bars.left, bars.top, bars.right, bottom);
            } else view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });

        shell = ui.column();
        shell.setFocusableInTouchMode(true);
        header = ui.row();
        header.setMinimumHeight(ui.dp(61));
        header.setPadding(ui.dp(20), 0, ui.dp(20), 0);
        shell.addView(header, ui.match());

        pages = new FrameLayout(this);
        pages.setClipChildren(false);
        navigation = new Navigation();
        if (wide) {
            LinearLayout body = ui.row();
            body.addView(navigation, new LinearLayout.LayoutParams(ui.dp(92), -1));
            body.addView(pages, new LinearLayout.LayoutParams(0, -1, 1));
            shell.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            shell.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1));
            shell.addView(navigation, ui.match());
        }
        root.addView(shell, new FrameLayout.LayoutParams(-1,-1));
        noticeHolder = new FrameLayout(this);
        FrameLayout.LayoutParams notice = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        notice.setMargins(ui.dp(16), 0, ui.dp(16), ui.dp(wide ? 14 : 82));
        root.addView(noticeHolder, notice);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(mask, mask);
            }
        } else {
            int layout = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(layout);
        }
        root.requestApplyInsets();
        if (Build.VERSION.SDK_INT >= 34) installBackGesture();
        else if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher()
            .registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        render(0, false);
        if (!wardrobe.readable()) notifyUser("Couldn’t open your wardrobe. Restart the app to try again.");
        if (state != null) photoFlow.restore(state);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        screens.save(out);
        studio.save(out);
        style.save(out);
        photoFlow.save(out);
    }

    @Override protected void onDestroy() {
        photoFlow.destroy();
        stylist.close();
        super.onDestroy();
    }

    @Override public void onBackPressed() { goBack(); }

    @android.annotation.TargetApi(34)
    private void installBackGesture() {
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, new android.window.OnBackAnimationCallback() {
                private View preview;
                private boolean panel;

                @Override public void onBackStarted(android.window.BackEvent event) {
                    preview = null;
                    if (!Motion.enabled()) return;
                    panel = sheet != null && !sheetClosing;
                    if (panel || style.open || tab != 0) {
                        preview = panel ? sheetPanel : screen;
                        preview.animate().cancel();
                    }
                }

                @Override public void onBackProgressed(android.window.BackEvent event) {
                    if (preview == null) return;
                    float progress = event.getProgress();
                    if (panel) {
                        preview.setTranslationY(ui.dp(48) * progress);
                        preview.setAlpha(1 - .3f * progress);
                    } else {
                        int direction = event.getSwipeEdge() == android.window.BackEvent.EDGE_LEFT ? 1 : -1;
                        preview.setTranslationX(ui.dp(31) * progress * direction);
                        preview.setAlpha(1 - .18f * progress);
                    }
                }

                @Override public void onBackCancelled() { settle(); }

                @Override public void onBackInvoked() {
                    if (panel) preview = null;
                    else settle();
                    goBack();
                }

                private void settle() {
                    if (preview != null) preview.animate().alpha(1).translationX(0).translationY(0)
                        .setDuration(320).setInterpolator(Motion.SETTLE).start();
                    preview = null;
                }
            });
    }

    private void goBack() {
        if (sheet != null) { closeSheet(); return; }
        if (style.open) { style.back(); return; }
        if (tab == 2 && studio.board != null) { studio.closeBoard(); return; }
        if (tab != 0) { navigate(0); return; }
        finish();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        photoFlow.result(request, result, data);
    }

    void navigate(int next) {
        hideKeyboard();
        if (sheet != null) closeSheet();
        int direction = Integer.compare(next, tab);
        style.open = false;
        tab = next;
        render(direction, false);
    }

    void refresh() { render(0, true); }
    void advance(int direction) { hideKeyboard(); render(direction, false); }

    void render(int direction, boolean preserveScroll) {
        int scroll = preserveScroll && screen != null ? screen.getScrollY() : 0;
        header.removeAllViews();
        if (style.open) {
            header.addView(ui.iconButton("Back", "back", ui.white, ui.ink, style::back));
            TextView title = ui.text(style.headerTitle(), 15, 700, ui.ink);
            LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0,-2,1);
            middle.setMarginStart(ui.dp(12));
            header.addView(title, middle);
            header.addView(ui.text(style.stepLabel(), 13, 700, ui.muted));
        } else {
            TextView monogram = ui.text("F.", 19, 820, ui.onOlive);
            monogram.setGravity(Gravity.CENTER);
            monogram.setBackground(ui.shape(ui.olive, 10));
            monogram.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            header.addView(monogram, new LinearLayout.LayoutParams(ui.dp(33), ui.dp(33)));
            TextView brand = ui.text("Fitting Room", 15, 730, ui.ink);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,-2,1);
            p.setMarginStart(ui.dp(10));
            header.addView(brand, p);
            header.addView(ui.iconButton("Style profile", "profile", ui.white, ui.olive, style::start));
        }
        navigation.setVisibility(style.open ? View.GONE : View.VISIBLE);
        navigation.select(tab);

        ScrollView old = screen;
        if (old != null) {
            old.animate().cancel();
            pages.removeView(old);
        }
        screen = new ScrollView(this);
        screen.setFillViewport(true);
        screen.setClipToPadding(false);
        screen.setVerticalScrollBarEnabled(false);
        screen.setFocusable(false);
        screen.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout content = ui.column();
        content.setPadding(ui.dp(wide ? 28 : 20), ui.dp(9), ui.dp(wide ? 28 : 20), ui.dp(28));
        content.setFocusableInTouchMode(true);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
            wide ? Math.min(ui.dp(760), getResources().getDisplayMetrics().widthPixels - ui.dp(94)) : -1,
            -2, Gravity.CENTER_HORIZONTAL);
        screen.addView(content, p);
        if (style.open) style.render(content);
        else screens.render(tab, content);
        pages.addView(screen, new FrameLayout.LayoutParams(-1, -1));
        content.requestFocus();
        ScrollView current = screen;
        if (preserveScroll) screen.post(() -> current.scrollTo(0, scroll));

        if (direction != 0 && old != null && Motion.enabled()) {
            if (pages.getChildCount() > 1) pages.removeViews(0, pages.getChildCount() - 1);
            pages.addView(old, 0, new FrameLayout.LayoutParams(-1, -1));
            old.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            old.animate().alpha(0).translationX(ui.dp(-direction * 18)).setDuration(190).setInterpolator(Motion.EXIT)
                .withEndAction(() -> pages.removeView(old)).start();
            Motion.enter(screen, ui.dp(direction * 37), ui.dp(8), .988f, 410, 0);
        }
    }

    void showSheet(String key, String title, int direction, Consumer<LinearLayout> body) {
        if (sheetClosing) removeSheet();
        boolean opening = sheet == null;
        int scroll = !opening && sheetKey.equals(key) && direction == 0 ? sheetScroll.getScrollY() : 0;
        if (opening) {
            returnFocus = getCurrentFocus();
            sheet = new FrameLayout(this);
            sheetScrim = new View(this);
            sheetScrim.setBackgroundColor(0x79121B13);
            sheetScrim.setOnClickListener(view -> closeSheet());
            sheetScrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            sheet.addView(sheetScrim, new FrameLayout.LayoutParams(-1, -1));
            sheetPanel = new FrameLayout(this);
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
        View handle = new View(this);
        handle.setBackground(ui.shape(ui.line, 10));
        LinearLayout.LayoutParams grip = new LinearLayout.LayoutParams(ui.dp(34), ui.dp(4));
        grip.gravity = Gravity.CENTER_HORIZONTAL;
        grip.topMargin = ui.dp(9);
        stack.addView(handle, grip);
        LinearLayout top = ui.row();
        top.setPadding(ui.dp(16),ui.dp(5),ui.dp(10),ui.dp(3));
        TextView heading = ui.heading(title, 23);
        top.addView(heading, new LinearLayout.LayoutParams(0,-2,1));
        top.addView(ui.iconButton("Close", "close", ui.white, ui.ink, this::closeSheet));
        stack.addView(top, ui.match());

        sheetScroll = new ScrollView(this) {
            @Override protected void onMeasure(int width, int height) {
                int available = MainActivity.this.root.getHeight() - MainActivity.this.root.getPaddingTop()
                    - MainActivity.this.root.getPaddingBottom() - ui.dp(99);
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

    void closeSheet() {
        if (sheet == null || sheetClosing) return;
        hideKeyboard();
        if (!Motion.enabled()) { removeSheet(); return; }
        sheetClosing = true;
        View barrier = new View(this);
        barrier.setClickable(true);
        barrier.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sheet.addView(barrier, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout closing = sheet;
        sheetScrim.animate().alpha(0).setStartDelay(0).setDuration(175).setInterpolator(Motion.EXIT).start();
        sheetPanel.animate().alpha(0).translationY(ui.dp(95)).setStartDelay(0).setDuration(235)
            .setInterpolator(Motion.EXIT).withEndAction(() -> { if (closing == sheet) removeSheet(); }).start();
    }

    private void removeSheet() {
        if (sheet == null) return;
        sheetPanel.animate().cancel();
        sheetScrim.animate().cancel();
        root.removeView(sheet);
        photoFlow.dismiss(sheetKey);
        shell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        sheet = null;
        sheetKey = "";
        sheetClosing = false;
        if (returnFocus != null && returnFocus.isAttachedToWindow()) returnFocus.requestFocus();
        returnFocus = null;
    }

    boolean sheetIs(String key) { return sheet != null && !sheetClosing && sheetKey.equals(key); }

    void quick() {
        showSheet("quick", "Quick actions", 0, content -> {
            content.addView(actionLine("Add clothes", "camera", () -> photoFlow.choose(PhotoFlow.Mode.CLOSET)));
            ui.add(content, actionLine("Make an outfit from a photo", "studio", () -> photoFlow.choose(PhotoFlow.Mode.OUTFIT)), 8);
            ui.add(content, actionLine("Check my outfit", "photo", () -> photoFlow.choose(PhotoFlow.Mode.CHECK)), 8);
            ui.add(content, actionLine("Get outfit ideas", "spark", () -> studio.openIdeas("")), 8);
        });
    }

    View actionLine(String text, String icon, Runnable action) {
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(12), ui.dp(9), ui.dp(10), ui.dp(9));
        FrameLayout dot = new FrameLayout(this);
        dot.setBackground(ui.shape(ui.tint, 10));
        dot.addView(new Glyph(this, icon, ui.olive, 20), new FrameLayout.LayoutParams(-1, -1));
        row.addView(dot, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
        TextView label = ui.text(text, 14, 690, ui.ink);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,-2,1);
        p.setMarginStart(ui.dp(11));
        row.addView(label, p);
        row.addView(new Glyph(this, "next", ui.muted, 17), new LinearLayout.LayoutParams(ui.dp(25), ui.dp(30)));
        ui.activate(row, text, ui.white, 13, ui.line, action);
        return row;
    }

    boolean saveState(String success) {
        if (!wardrobe.save()) {
            notifyUser("Couldn’t save. Check available storage and try again.");
            return false;
        }
        if (!success.isEmpty()) notifyUser(success);
        return true;
    }

    void notifyUser(String message) {
        if (clearNotice != null) noticeHolder.removeCallbacks(clearNotice);
        noticeHolder.removeAllViews();
        TextView bar = ui.text(message, 13, 620, ui.onOlive);
        bar.setPadding(ui.dp(17),ui.dp(13),ui.dp(17),ui.dp(13));
        bar.setBackground(ui.shape(ui.olive, 12));
        bar.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        noticeHolder.addView(bar, new FrameLayout.LayoutParams(-1,-2));
        Motion.enter(bar, 0, ui.dp(16), .98f, 380, 0);
        clearNotice = () -> {
            if (Motion.enabled()) bar.animate().alpha(0).translationY(ui.dp(11)).setDuration(190)
                .withEndAction(() -> noticeHolder.removeView(bar)).start();
            else noticeHolder.removeView(bar);
        };
        noticeHolder.postDelayed(clearNotice, 4200);
    }

    void confirm(String title, String detail, String verb, Runnable operation) {
        showSheet("confirm", title, 0, content -> {
            if (!detail.isEmpty()) content.addView(ui.body(detail));
            ui.add(content, ui.button(verb, null, ui.danger, ui.white, false, operation), 12);
            ui.add(content, ui.button("Cancel", null, ui.white, ui.ink, false, this::closeSheet), 8);
        });
    }

    void hideKeyboard() {
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(), 0);
        View focused = getCurrentFocus();
        if (focused instanceof EditText) focused.clearFocus();
    }

    View primary(String label, String glyph, Runnable action) { return ui.button(label, glyph, ui.olive, ui.onOlive, false, action); }
    View secondary(String label, String glyph, Runnable action) { return ui.button(label, glyph, ui.white, ui.ink, false, action); }

    View sectionTitle(String title) { return ui.heading(title, 21); }

    LinearLayout pageTitle(String title, View action) {
        LinearLayout row = ui.row();
        row.addView(ui.heading(title, 39), new LinearLayout.LayoutParams(0,-2,1));
        if (action != null) row.addView(action);
        return row;
    }

    View empty(String icon, String title, String detail, View action) {
        LinearLayout box = ui.column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(ui.dp(18),ui.dp(35),ui.dp(18),ui.dp(34));
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(ui.shape(ui.tint, 18));
        badge.addView(new Glyph(this, icon, ui.olive, 25), new FrameLayout.LayoutParams(-1, -1));
        box.addView(badge, new LinearLayout.LayoutParams(ui.dp(58),ui.dp(58)));
        TextView heading = ui.heading(title, 20);
        heading.setGravity(Gravity.CENTER);
        ui.add(box, heading, 15);
        TextView text = ui.body(detail);
        text.setGravity(Gravity.CENTER);
        ui.add(box, text, 8);
        if (action != null) {
            LinearLayout.LayoutParams p = ui.wrap();
            p.topMargin = ui.dp(17);
            box.addView(action, p);
        }
        return box;
    }

    View image(String asset, String file, int height, boolean cropped) {
        android.graphics.Bitmap bitmap = photos.bitmap(asset, file);
        FrameLayout frame = new FrameLayout(this);
        if (garments.templateForAsset(asset) != null) file = "";
        frame.setBackground(ui.shape(file.isEmpty() && bitmap != null ? ui.canvas : ui.panel, 13));
        frame.setClipToOutline(true);
        frame.setMinimumHeight(ui.dp(height));
        View image;
        if (bitmap == null) image = new Glyph(this, "hanger", ui.muted, 34);
        else {
            ImageView photo = new ImageView(this);
            photo.setImageBitmap(bitmap);
            photo.setScaleType(cropped && !file.isEmpty() ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
            image = photo;
        }
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(image, new FrameLayout.LayoutParams(-1, ui.dp(height), Gravity.CENTER));
        return frame;
    }

    View product(Wardrobe.Piece piece, boolean selected, int height, Runnable action) {
        LinearLayout card = ui.column();
        card.setPadding(ui.dp(5),ui.dp(5),ui.dp(5),ui.dp(9));
        FrameLayout picture = new FrameLayout(this);
        picture.addView(image(piece.asset, piece.photo, height, true), new FrameLayout.LayoutParams(-1,-2));
        if (selected) {
            FrameLayout mark = new FrameLayout(this);
            mark.setBackground(ui.shape(ui.olive, 40));
            mark.addView(new Glyph(this, "check", ui.onOlive, 16), new FrameLayout.LayoutParams(-1,-1));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ui.dp(29),ui.dp(29),Gravity.END|Gravity.TOP);
            p.setMargins(0,ui.dp(5),ui.dp(5),0);
            picture.addView(mark,p);
        }
        card.addView(picture, ui.match());
        TextView name = ui.text(piece.name, 12, 700, ui.ink);
        name.setPadding(ui.dp(5),0,ui.dp(5),0);
        ui.add(card, name, 7);
        if (!piece.brand.isEmpty() || !piece.color.isEmpty()) {
            TextView detail = ui.text(piece.brand.isEmpty() ? piece.color : piece.brand, 11, 470, ui.muted);
            detail.setPadding(ui.dp(5),0,ui.dp(5),0);
            ui.add(card, detail, 4);
        }
        ui.activate(card, piece.name, selected ? ui.tint : ui.white, 15, selected ? ui.olive : ui.line, action);
        card.setSelected(selected);
        return card;
    }

    <T> void grid(LinearLayout parent, List<T> items, int cols, Function<T, View> card, boolean animate) {
        for (int i = 0; i < items.size(); i += cols) {
            LinearLayout row = ui.row();
            row.setGravity(Gravity.TOP);
            for (int column = 0; column < cols; column++) {
                int index = i + column;
                View child = index < items.size() ? card.apply(items.get(index)) : new View(this);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
                if (column < cols - 1) params.setMarginEnd(ui.dp(8));
                row.addView(child, params);
                if (animate && index < Math.min(6, items.size()))
                    Motion.enter(child, ui.dp(column * 3), ui.dp(12), .97f, 320, index * 22L);
            }
            ui.add(parent, row, i == 0 ? 0 : 9);
        }
    }

    void watch(EditText input, Consumer<String> update) {
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { update.accept(text.toString()); }
            @Override public void afterTextChanged(Editable editable) {}
        });
    }

    EditText search(String label, String value, Consumer<String> update) {
        EditText edit = ui.input(label, value, 80);
        edit.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        edit.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        edit.setOnEditorActionListener((view, action, event) -> { hideKeyboard(); return true; });
        watch(edit, update);
        return edit;
    }

    View chips(List<String> values, String selected, Consumer<String> onSelect) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        LinearLayout row = ui.row();
        for (String value : values) {
            View chip = ui.chip(value, value.equals(selected), () -> onSelect.accept(value));
            LinearLayout.LayoutParams p = ui.wrap();
            p.setMarginEnd(ui.dp(7));
            row.addView(chip, p);
            if (value.equals(selected) && !value.equals(values.get(0)))
                scroll.post(() -> scroll.scrollTo(Math.max(0, chip.getLeft() - ui.dp(65)), 0));
        }
        scroll.addView(row, new FrameLayout.LayoutParams(-2,-2));
        return scroll;
    }

    void choiceDialog(String title, List<String> options, Consumer<String> choose) {
        new android.app.AlertDialog.Builder(this).setTitle(title)
            .setItems(options.toArray(new String[0]), (dialog, index) -> choose.accept(options.get(index))).show();
    }

    View choice(String current, List<String> choices, Consumer<String> onSelect) {
        View button = ui.button(current, "down", ui.white, ui.ink, false, () -> {});
        button.setOnClickListener(anchor -> {
            android.widget.PopupMenu menu = new android.widget.PopupMenu(this, anchor, Gravity.END);
            for (String choice : choices) menu.getMenu().add(choice);
            menu.setOnMenuItemClickListener(item -> { onSelect.accept(item.getTitle().toString()); return true; });
            menu.show();
        });
        return button;
    }

    OutfitCanvas collage(List<Wardrobe.Piece> pieces, boolean animate) {
        OutfitCanvas view = new OutfitCanvas(ui, photos, wardrobe::piece, false, null, null);
        view.show(Wardrobe.arrange(pieces), "", animate);
        return view;
    }

    int columns() { return wide ? 4 : 3; }
    int photoHeight() { return wide ? 145 : 105; }

    private final class Navigation extends FrameLayout {
        private final LinearLayout buttons;
        private final View indicator;
        private final View[] targets = new View[4];
        private final Glyph[] glyphs = new Glyph[4];
        private final TextView[] labels = new TextView[4];
        private int current = -1;

        Navigation() {
            super(MainActivity.this);
            setBackgroundColor(ui.surface);
            setPadding(ui.dp(wide ? 10 : 10), ui.dp(5), ui.dp(wide ? 10 : 10), ui.dp(4));
            setMinimumHeight(ui.dp(69));
            indicator = new View(MainActivity.this);
            indicator.setBackground(ui.shape(ui.tint, 32));
            indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(indicator, new FrameLayout.LayoutParams(ui.dp(49), ui.dp(30), Gravity.TOP | Gravity.START));
            buttons = wide ? ui.column() : ui.row();
            buttons.setGravity(wide ? Gravity.TOP : Gravity.CENTER_VERTICAL);
            addView(buttons, new FrameLayout.LayoutParams(-1, wide ? -1 : -2));
            for (int i = 0; i < DESTINATIONS.length; i++) {
                int target = i;
                LinearLayout button = ui.column();
                button.setGravity(Gravity.CENTER);
                button.setPadding(0, ui.dp(5), 0, ui.dp(4));
                Glyph glyph = new Glyph(MainActivity.this, NAV_ICONS[i], ui.muted, 21);
                button.addView(glyph, new LinearLayout.LayoutParams(ui.dp(38), ui.dp(29)));
                TextView text = ui.text(DESTINATIONS[i], 11, 650, ui.muted);
                text.setGravity(Gravity.CENTER);
                button.addView(text, new LinearLayout.LayoutParams(-1,-2));
                button.setMinimumHeight(ui.dp(55));
                ui.activate(button, DESTINATIONS[i], Color.TRANSPARENT, 13, Color.TRANSPARENT, () -> {
                    if (tab != target) navigate(target); else Motion.pop(glyph);
                });
                buttons.addView(button, wide ? ui.match() : new LinearLayout.LayoutParams(0, -2, 1f));
                targets[i] = button;
                glyphs[i] = glyph;
                labels[i] = text;
            }
            View plus = ui.iconButton("Quick actions", "plus", ui.olive, ui.onOlive, MainActivity.this::quick);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ui.dp(49),ui.dp(49));
            if (wide) { p.gravity = Gravity.CENTER_HORIZONTAL; p.topMargin = ui.dp(10); }
            else p.setMarginStart(ui.dp(4));
            buttons.addView(plus,p);
            addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob) -> moveIndicator(false));
        }

        void select(int index) {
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
}
