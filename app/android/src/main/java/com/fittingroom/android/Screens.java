package com.fittingroom.android;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class Screens {
    private static final List<String> SECTIONS = Arrays.asList("Pieces", "Outfits", "Checks");
    private final MainActivity app;
    private final Ui ui;
    String section = "Pieces";
    private String category = "All", catalogCategory = "All";
    private String query = "", catalogQuery = "";
    private static final int CATALOG_PAGE = 24;

    Screens(MainActivity app) { this.app = app; ui = app.ui; }

    void save(Bundle out) {
        out.putString("section", section);
        out.putString("wardrobeCategory", category);
        out.putString("catalogCategory", catalogCategory);
        out.putString("query", query);
        out.putString("catalogQuery", catalogQuery);
    }

    void restore(Bundle state) {
        section = state.getString("section", "Pieces");
        category = state.getString("wardrobeCategory", "All");
        catalogCategory = state.getString("catalogCategory", "All");
        query = state.getString("query", "");
        catalogQuery = state.getString("catalogQuery", "");
    }

    void render(int tab, LinearLayout page) {
        switch (tab) {
            case 0: today(page); break;
            case 1: wardrobe(page); break;
            case 2: app.studio.render(page); break;
            case 3: catalog(page); break;
            default: throw new IllegalArgumentException("Unknown destination");
        }
    }

    void newPiece() {
        section = "Pieces";
        category = "All";
        query = "";
        app.navigate(1);
    }

    private void today(LinearLayout page) {
        page.addView(app.pageTitle("Today", null));
        String date = DateFormat.getDateInstance(DateFormat.FULL).format(new Date());
        ui.add(page, ui.text(date, 12, 610, ui.muted), 5);
        ui.add(page, app.primary("Add clothes", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.CLOSET)), 19);
        ui.add(page, app.actionLine("Make an outfit from a photo", "studio", () -> app.photoFlow.choose(PhotoFlow.Mode.OUTFIT)), 8);
        ui.add(page, app.actionLine("Get outfit ideas", "spark", () -> app.studio.openIdeas("")), 8);
        ui.add(page, app.actionLine("Check my outfit", "photo", () -> app.photoFlow.choose(PhotoFlow.Mode.CHECK)), 8);
        if (!app.wardrobe.profile.complete)
            ui.add(page, app.actionLine("Set style preferences", "profile", app.style::start), 8);
        if (!app.wardrobe.outfits.isEmpty()) {
            ui.add(page, app.sectionTitle("Recent outfits"), 24);
            ui.add(page, outfitCard(app.wardrobe.outfits.get(0)), 10);
        }
    }

    private void wardrobe(LinearLayout page) {
        page.addView(app.pageTitle("Wardrobe", ui.iconButton("Add clothes", "plus", ui.olive, ui.onOlive,
            () -> app.photoFlow.choose(PhotoFlow.Mode.CLOSET))));
        LinearLayout body = ui.column();
        FrameLayout segment = new FrameLayout(app);
        segment.setBackground(ui.shape(ui.panel, 14));
        View indicator = new View(app);
        indicator.setBackground(ui.shape(ui.olive, 11));
        indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(1,ui.dp(44));
        p.setMargins(ui.dp(4),ui.dp(4),ui.dp(4),ui.dp(4));
        segment.addView(indicator,p);
        LinearLayout row = ui.row();
        TextView[] labels = new TextView[SECTIONS.size()];
        String[] counts = {"" + app.wardrobe.pieces.stream().filter(piece -> !piece.sample).count(), "" + app.wardrobe.outfits.size(), "" + app.wardrobe.checks.size()};
        for (int i = 0; i < SECTIONS.size(); i++) {
            String name = SECTIONS.get(i);
            TextView label = ui.text(name + " " + counts[i], 12, 680, ui.ink);
            label.setGravity(Gravity.CENTER);
            label.setMinHeight(ui.dp(52));
            ui.activate(label, name, android.graphics.Color.TRANSPARENT, 12, android.graphics.Color.TRANSPARENT, () -> {
                int old = SECTIONS.indexOf(section);
                section = name;
                segmentSelect(labels, indicator, row, true);
                if (old != SECTIONS.indexOf(section)) wardrobeBody(body, true);
                else Motion.pop(label);
            });
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            labels[i] = label;
        }
        segment.addView(row, new FrameLayout.LayoutParams(-1,-2));
        row.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob) -> segmentSelect(labels, indicator, row, false));
        ui.add(page, segment, 15);
        ui.add(page, body, 14);
        wardrobeBody(body, false);
    }

    private void segmentSelect(TextView[] labels, View indicator, LinearLayout row, boolean animate) {
        int index = SECTIONS.indexOf(section);
        if (index < 0 || row.getWidth() == 0) return;
        for (int i = 0; i < labels.length; i++) {
            labels[i].setTextColor(i == index ? ui.onOlive : ui.ink);
            labels[i].setSelected(i == index);
        }
        int width = labels[index].getWidth() - ui.dp(8);
        if (indicator.getLayoutParams().width != width) {
            indicator.getLayoutParams().width = width;
            indicator.requestLayout();
        }
        float x = labels[index].getLeft();
        indicator.animate().cancel();
        if (animate && Motion.enabled()) indicator.animate().translationX(x).setDuration(375).setInterpolator(Motion.CURRENT).start();
        else indicator.setTranslationX(x);
    }

    private void wardrobeBody(LinearLayout body, boolean animate) {
        body.removeAllViews();
        if (section.equals("Pieces")) {
            LinearLayout results = ui.column();
            body.addView(app.search("Search your wardrobe", query, value -> { query = value; pieces(results, false); }), ui.match());
            ui.add(body, app.chips(categories(), category, value -> { category = value; wardrobeBody(body, true); }), 9);
            ui.add(body, results, 12);
            pieces(results, animate);
        } else if (section.equals("Outfits")) {
            if (app.wardrobe.outfits.isEmpty()) body.addView(app.empty("studio", "No saved outfits", "Start with a photo of an outfit you wear.",
                app.primary("Make an outfit", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.OUTFIT))));
            else app.grid(body, app.wardrobe.outfits, 2, this::outfitCard, animate);
        } else {
            if (app.wardrobe.checks.isEmpty()) body.addView(app.empty("camera", "No outfit checks", "Take a photo to get feedback on a look.",
                app.primary("Check an outfit", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.CHECK))));
            else app.grid(body, app.wardrobe.checks, 2, check -> imageCard(check.name, check.color,
                app.image("", check.photo, 145, true), () -> app.photoFlow.showCheck(check, true)), animate);
        }
        if (animate && !section.equals("Pieces")) Motion.enter(body, 0, ui.dp(10), 1, 300, 0);
    }

    private void pieces(LinearLayout results, boolean animate) {
        results.removeAllViews();
        List<Wardrobe.Piece> filtered = filter(app.wardrobe.pieces, category, query);
        if (filtered.isEmpty()) {
            boolean empty = app.wardrobe.pieces.stream().allMatch(piece -> piece.sample);
            results.addView(app.empty("hanger", empty ? "Start your wardrobe" : "No matching pieces",
                empty ? "Add a photo of something you wear often." : "Try another name or category.",
                empty ? app.primary("Add clothes", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.CLOSET)) : null));
        } else app.grid(results, filtered, app.columns(), piece -> app.product(piece, false, app.photoHeight(),
            () -> app.photoFlow.piece(piece)), animate);
    }

    private View outfitCard(Wardrobe.Outfit outfit) {
        OutfitCanvas canvas = new OutfitCanvas(ui, app.photos, app.wardrobe::piece, false, null, null);
        canvas.setMinimumHeight(ui.dp(137));
        canvas.show(outfit.layout, "", false);
        return imageCard(outfit.name, outfit.occasion, canvas, () -> app.studio.request(outfit, true));
    }

    private View imageCard(String title, String detail, View image, Runnable click) {
        LinearLayout card = ui.column();
        card.setPadding(ui.dp(5),ui.dp(5),ui.dp(5),ui.dp(9));
        card.addView(image, ui.match());
        TextView name = ui.text(title, 13, 690, ui.ink);
        name.setPadding(ui.dp(6),0,ui.dp(6),0);
        ui.add(card, name, 7);
        if (!detail.isEmpty()) {
            TextView caption = ui.text(detail, 11, 500, ui.muted);
            caption.setPadding(ui.dp(6),0,ui.dp(6),0);
            ui.add(card, caption, 4);
        }
        ui.activate(card, title, ui.white, 15, ui.line, click);
        return card;
    }

    private void catalog(LinearLayout page) {
        page.addView(app.pageTitle("Catalog", null));
        LinearLayout results = ui.column();
        ui.add(page, app.search("Search clothing types", catalogQuery, value -> {
            catalogQuery = value;
            catalogResults(results);
        }), 14);
        FrameLayout categories = new FrameLayout(app);
        categories.addView(catalogCategories(results, categories));
        ui.add(page, categories, 9);
        ui.add(page, results, 11);
        catalogResults(results);
    }

    private View catalogCategories(LinearLayout results, FrameLayout holder) {
        return app.chips(categories(), catalogCategory, value -> {
            catalogCategory = value;
            holder.removeAllViews();
            holder.addView(catalogCategories(results, holder));
            catalogResults(results);
        });
    }

    private void catalogResults(LinearLayout results) {
        results.removeAllViews();
        List<Garments.Type> filtered = app.garments.search(catalogCategory, catalogQuery);
        if (filtered.isEmpty()) {
            results.addView(app.empty("search", "No matching clothing types", "Try another name or category.", null));
            return;
        }
        ui.add(results, ui.text(filtered.size() + (filtered.size() == 1 ? " clothing type" : " clothing types"),
            13, 600, ui.muted), 1);
        LinearLayout cards = ui.column(), footer = ui.column();
        ui.add(results, cards, 9);
        ui.add(results, footer, 8);
        appendCatalog(cards, footer, filtered, 0);
    }

    private void appendCatalog(LinearLayout cards, LinearLayout footer, List<Garments.Type> filtered, int offset) {
        int end = Math.min(offset + CATALOG_PAGE, filtered.size());
        app.grid(cards, filtered.subList(offset, end), app.columns(), type -> app.product(type.template(),
            false, app.photoHeight(), () -> app.showSheet("catalogType", type.name, 0, content -> {
                content.addView(app.image(type.asset(Garments.WHITE), "", 215, false), ui.match());
                ui.add(content, ui.body(type.category), 8);
            })), false);
        footer.removeAllViews();
        if (end < filtered.size()) footer.addView(app.secondary("Show more types", null,
            () -> appendCatalog(cards, footer, filtered, end)), ui.match());
    }

    private static List<String> categories() {
        List<String> all = new ArrayList<>();
        all.add("All");
        all.addAll(Wardrobe.CATEGORIES);
        return all;
    }

    private static List<Wardrobe.Piece> filter(List<Wardrobe.Piece> source, String category, String query) {
        String term = query.trim().toLowerCase(Locale.ROOT);
        List<Wardrobe.Piece> filtered = new ArrayList<>();
        for (Wardrobe.Piece piece : source) if (!piece.sample &&
            (category.equals("All") || category.equals(piece.category)) &&
            (piece.name + " " + piece.brand + " " + piece.color + " " + piece.category).toLowerCase(Locale.ROOT).contains(term))
            filtered.add(piece);
        return filtered;
    }
}
