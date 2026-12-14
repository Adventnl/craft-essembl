package com.fittingroom.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    Ui ui;
    Photos photos;
    Garments garments;
    Components components;
    Stylist stylist;
    Wardrobe wardrobe;
    Screens screens;
    Studio studio;
    PhotoFlow photoFlow;
    StyleProfile style;
    Suggestions suggestions;

    private FrameLayout root, pages, noticeHolder;
    private BottomSheet sheets;
    private LinearLayout header, shell, setupFooter;
    private Navigation navigation;
    private ScrollView screen;
    private Destination tab = Destination.TODAY;
    private boolean wide;
    private Runnable clearNotice;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        garments = new Garments(this);
        photos = new Photos(this, garments);
        components = new Components(ui, photos, this::hideKeyboard);
        stylist = new Stylist(this);
        wardrobe = new Wardrobe(this);
        screens = new Screens(this);
        studio = new Studio(this);
        photoFlow = new PhotoFlow(this);
        style = new StyleProfile(this);
        suggestions = new Suggestions(this);
        wide = getResources().getConfiguration().screenWidthDp >= 640;
        if (state != null) {
            tab = Destination.restore(state.getInt("tab"));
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
        navigation = new Navigation(ui, wide, this::navigate, this::quick);
        if (wide) {
            LinearLayout body = ui.row();
            body.addView(navigation, new LinearLayout.LayoutParams(ui.dp(92), -1));
            body.addView(pages, new LinearLayout.LayoutParams(0, -1, 1));
            shell.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            shell.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1));
            shell.addView(navigation, ui.match());
        }
        setupFooter = ui.row();
        setupFooter.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(10));
        shell.addView(setupFooter, ui.match());
        root.addView(shell, new FrameLayout.LayoutParams(-1,-1));
        noticeHolder = new FrameLayout(this);
        FrameLayout.LayoutParams notice = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        notice.setMargins(ui.dp(16), 0, ui.dp(16), ui.dp(wide ? 14 : 82));
        root.addView(noticeHolder, notice);
        sheets = new BottomSheet(this, ui, root, shell, wide, this::hideKeyboard, photoFlow::dismiss);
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
        out.putInt("tab", tab.ordinal());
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
                    View sheetPreview = sheets.backPreview();
                    panel = sheetPreview != null;
                    if (panel || style.open || tab != Destination.TODAY) {
                        preview = panel ? sheetPreview : screen;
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
        if (sheets.exists()) { closeSheet(); return; }
        if (style.open) { style.back(); return; }
        if (tab == Destination.STUDIO && studio.board != null) { studio.closeBoard(); return; }
        if (tab != Destination.TODAY) { navigate(Destination.TODAY); return; }
        finish();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        photoFlow.result(request, result, data);
    }

    void navigate(Destination next) {
        hideKeyboard();
        if (sheets.exists()) closeSheet();
        int direction = Integer.signum(next.compareTo(tab));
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
            if (style.hasBack()) header.addView(ui.iconButton("Back", "back", ui.white, ui.ink, style::back));
            TextView title = ui.text(style.headerTitle(), 15, 700, ui.ink);
            LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(0,-2,1);
            if (style.hasBack()) middle.setMarginStart(ui.dp(12));
            header.addView(title, middle);
            if (style.showFooter()) header.addView(ui.text(style.stepLabel(), 13, 700, ui.muted));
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
            LinearLayout.LayoutParams settings = new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44));
            settings.setMarginStart(ui.dp(6));
            header.addView(ui.iconButton("Settings", "filter", ui.white, ui.olive, this::settings), settings);
        }
        navigation.setVisibility(style.open ? View.GONE : View.VISIBLE);
        navigation.select(tab);
        setupFooter.removeAllViews();
        setupFooter.setVisibility(style.showFooter() ? View.VISIBLE : View.GONE);
        if (style.showFooter()) style.footer(setupFooter);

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
        sheets.show(key, title, direction, body);
    }

    void closeSheet() { sheets.close(); }
    boolean sheetIs(String key) { return sheets.isShowing(key); }

    void settings() { connectionHelp("settings", null); }

    void connectionHelp(String key, Runnable back) {
        showSheet(key, back == null ? "Settings" : "Connect ChatGPT", 0, content -> {
            if (back == null) ui.add(content, components.sectionTitle("ChatGPT"), 4);
            boolean paired = stylist.paired();
            TextView state = ui.text(paired ? "Checking connection…" : "Not paired", 14, 680, ui.ink);
            state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            ui.add(content, state, 6);
            TextView help = ui.body("");
            ui.add(content, help, 5);
            android.widget.EditText code = ui.input("Pairing code", "", 32);
            code.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            code.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            code.setSaveEnabled(false);
            ui.add(content, code, 8);
            View pairButton = components.secondary("Pair phone", null, () -> {});
            pairButton.setOnClickListener(button -> {
                button.setEnabled(false);
                help.setText("");
                state.setText("Pairing…");
                stylist.pair(code.getText().toString(), () -> {
                    code.setText("");
                    hideKeyboard();
                    if (sheetIs(key)) connectionHelp(key, back);
                }, message -> {
                    state.setText("Pairing failed");
                    help.setText(message);
                    button.setEnabled(true);
                });
            });
            ui.add(content, pairButton, 8);
            code.setVisibility(paired ? View.GONE : View.VISIBLE);
            pairButton.setVisibility(paired ? View.GONE : View.VISIBLE);
            if (paired) {
                Runnable check = () -> {
                    state.setText("Checking connection…");
                    help.setText("");
                    stylist.check(() -> {
                        state.setText("Using ChatGPT plan");
                        code.setVisibility(View.GONE);
                        pairButton.setVisibility(View.GONE);
                    }, (message, needsPairing) -> {
                        state.setText(needsPairing ? "Pairing required" : "ChatGPT unavailable");
                        help.setText(message);
                        int visibility = needsPairing ? View.VISIBLE : View.GONE;
                        code.setVisibility(visibility);
                        pairButton.setVisibility(visibility);
                    });
                };
                ui.add(content, components.secondary("Check connection", "spark", check), 11);
                check.run();
            } else {
                help.setText("Enter the pairing code from your companion.");
            }
            if (back == null) {
                ui.add(content, components.secondary("Manage usage", null, () -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/settings/usage")));
                    } catch (ActivityNotFoundException error) {
                        help.setText("Open ChatGPT Settings and select Usage.");
                    }
                }), 8);
            }
            if (back != null) ui.add(content, components.secondary("Back", "back", back), 8);
        });
    }

    void quick() {
        showSheet("quick", "Quick actions", 0, content -> {
            content.addView(actionLine(QuickAction.ADD_CLOTHES));
            ui.add(content, actionLine(QuickAction.FROM_PHOTO), 8);
            ui.add(content, actionLine(QuickAction.CHECK_OUTFIT), 8);
            ui.add(content, actionLine(QuickAction.OUTFIT_IDEAS), 8);
        });
    }

    View actionLine(QuickAction action) {
        return components.actionLine(action.label, action.icon, () -> action.run.accept(this));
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

    OutfitCanvas collage(List<Wardrobe.Piece> pieces, boolean animate) {
        OutfitCanvas view = new OutfitCanvas(ui, photos, wardrobe::piece, false, null, null);
        view.show(Wardrobe.arrange(pieces), "", animate);
        return view;
    }

    int columns() { return wide ? 4 : 3; }
    int photoHeight() { return wide ? 145 : 105; }
}
