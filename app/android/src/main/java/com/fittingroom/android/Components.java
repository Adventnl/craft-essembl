package com.fittingroom.android;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

final class Components {
    private final Ui ui;
    private final Photos photos;
    private final Garments garments;
    private final Runnable hideKeyboard;

    Components(Ui ui, Photos photos, Garments garments, Runnable hideKeyboard) {
        this.ui = ui;
        this.photos = photos;
        this.garments = garments;
        this.hideKeyboard = hideKeyboard;
    }

    View actionLine(String text, String icon, Runnable action) {
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(12), ui.dp(9), ui.dp(10), ui.dp(9));
        FrameLayout dot = new FrameLayout(ui.context);
        dot.setBackground(ui.shape(ui.tint, 10));
        dot.addView(new Glyph(ui.context, icon, ui.olive, 20), new FrameLayout.LayoutParams(-1, -1));
        row.addView(dot, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
        TextView label = ui.text(text, 14, 690, ui.ink);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,-2,1);
        p.setMarginStart(ui.dp(11));
        row.addView(label, p);
        row.addView(new Glyph(ui.context, "next", ui.muted, 17), new LinearLayout.LayoutParams(ui.dp(25), ui.dp(30)));
        ui.activate(row, text, ui.white, 13, ui.line, action);
        return row;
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
        FrameLayout badge = new FrameLayout(ui.context);
        badge.setBackground(ui.shape(ui.tint, 18));
        badge.addView(new Glyph(ui.context, icon, ui.olive, 25), new FrameLayout.LayoutParams(-1, -1));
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
        FrameLayout frame = new FrameLayout(ui.context);
        if (garments.templateForAsset(asset) != null) file = "";
        frame.setBackground(ui.shape(file.isEmpty() && bitmap != null ? ui.canvas : ui.panel, 13));
        frame.setClipToOutline(true);
        frame.setMinimumHeight(ui.dp(height));
        View image;
        if (bitmap == null) image = new Glyph(ui.context, "hanger", ui.muted, 34);
        else {
            ImageView photo = new ImageView(ui.context);
            photo.setImageBitmap(bitmap);
            photo.setScaleType(cropped && !file.isEmpty() ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
            image = photo;
        }
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(image, new FrameLayout.LayoutParams(-1, ui.dp(height), Gravity.CENTER));
        return frame;
    }

    View product(Wardrobe.Piece piece, boolean selected, int height, Runnable action) {
        FrameLayout picture = new FrameLayout(ui.context);
        picture.addView(image(piece.asset, piece.photo, height, true), new FrameLayout.LayoutParams(-1,-2));
        if (selected) {
            FrameLayout mark = new FrameLayout(ui.context);
            mark.setBackground(ui.shape(ui.olive, 40));
            mark.addView(new Glyph(ui.context, "check", ui.onOlive, 16), new FrameLayout.LayoutParams(-1,-1));
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ui.dp(29),ui.dp(29),Gravity.END|Gravity.TOP);
            p.setMargins(0,ui.dp(5),ui.dp(5),0);
            picture.addView(mark,p);
        }
        return imageCard(piece.name, piece.brand.isEmpty() ? piece.color : piece.brand, picture, selected, CardTypography.PIECE, action);
    }

    View imageCard(String title, String detail, View image, Runnable action) {
        return imageCard(title, detail, image, false, CardTypography.OUTFIT, action);
    }

    private View imageCard(String title, String detail, View image, boolean selected, CardTypography typography, Runnable action) {
        LinearLayout card = ui.column();
        card.setPadding(ui.dp(5), ui.dp(5), ui.dp(5), ui.dp(9));
        card.addView(image, ui.match());
        TextView name = ui.text(title, typography.titleSize, typography.titleWeight, ui.ink);
        name.setPadding(ui.dp(typography.inset), 0, ui.dp(typography.inset), 0);
        ui.add(card, name, 7);
        if (!detail.isEmpty()) {
            TextView caption = ui.text(detail, 11, typography.captionWeight, ui.muted);
            caption.setPadding(ui.dp(typography.inset), 0, ui.dp(typography.inset), 0);
            ui.add(card, caption, 4);
        }
        ui.activate(card, title, selected ? ui.tint : ui.white, 15, selected ? ui.olive : ui.line, action);
        card.setSelected(selected);
        return card;
    }

    private enum CardTypography {
        PIECE(12, 700, 470, 5),
        OUTFIT(13, 690, 500, 6);

        final int titleSize, titleWeight, captionWeight, inset;

        CardTypography(int titleSize, int titleWeight, int captionWeight, int inset) {
            this.titleSize = titleSize;
            this.titleWeight = titleWeight;
            this.captionWeight = captionWeight;
            this.inset = inset;
        }
    }

    <T> void grid(LinearLayout parent, List<T> items, int cols, Function<T, View> card, boolean animate) {
        for (int i = 0; i < items.size(); i += cols) {
            LinearLayout row = ui.row();
            row.setGravity(Gravity.TOP);
            for (int column = 0; column < cols; column++) {
                int index = i + column;
                View child = index < items.size() ? card.apply(items.get(index)) : new View(ui.context);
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
        edit.setOnEditorActionListener((view, action, event) -> { hideKeyboard.run(); return true; });
        watch(edit, update);
        return edit;
    }

    View chips(List<String> values, String selected, Consumer<String> onSelect) {
        HorizontalScrollView scroll = new HorizontalScrollView(ui.context);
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
        new android.app.AlertDialog.Builder(ui.context).setTitle(title)
            .setItems(options.toArray(new String[0]), (dialog, index) -> choose.accept(options.get(index))).show();
    }

    View choice(String current, List<String> choices, Consumer<String> onSelect) {
        View button = ui.button(current, "down", ui.white, ui.ink, false, () -> {});
        button.setOnClickListener(anchor -> {
            android.widget.PopupMenu menu = new android.widget.PopupMenu(ui.context, anchor, Gravity.END);
            for (String choice : choices) menu.getMenu().add(choice);
            menu.setOnMenuItemClickListener(item -> { onSelect.accept(item.getTitle().toString()); return true; });
            menu.show();
        });
        return button;
    }
}
