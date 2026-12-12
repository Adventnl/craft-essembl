package com.fittingroom.android;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.ToLongFunction;
import java.util.function.Consumer;

final class Screens {
    private enum Section {
        PIECES("Pieces", wardrobe -> wardrobe.pieces.stream().filter(piece -> !piece.sample).count()),
        OUTFITS("Outfits", wardrobe -> wardrobe.outfits.size()),
        CHECKS("Checks", wardrobe -> wardrobe.checks.size());

        final String label;
        final ToLongFunction<Wardrobe> count;

        Section(String label, ToLongFunction<Wardrobe> count) {
            this.label = label;
            this.count = count;
        }

        static Section restore(String label) {
            for (Section section : values()) if (section.label.equals(label)) return section;
            return PIECES;
        }
    }

    private final MainActivity app;
    private final Ui ui;
    private Section section = Section.PIECES;
    private String category = "All", catalogCategory = "All";
    private String query = "", catalogQuery = "";
    private static final int CATALOG_PAGE = 24;

    Screens(MainActivity app) { this.app = app; ui = app.ui; }

    void save(Bundle out) {
        out.putString("section", section.label);
        out.putString("wardrobeCategory", category);
        out.putString("catalogCategory", catalogCategory);
        out.putString("query", query);
        out.putString("catalogQuery", catalogQuery);
    }

    void restore(Bundle state) {
        section = Section.restore(state.getString("section"));
        category = state.getString("wardrobeCategory", "All");
        catalogCategory = state.getString("catalogCategory", "All");
        query = state.getString("query", "");
        catalogQuery = state.getString("catalogQuery", "");
    }

    void render(Destination tab, LinearLayout page) {
        switch (tab) {
            case TODAY: today(page); break;
            case WARDROBE: wardrobe(page); break;
            case STUDIO: app.studio.render(page); break;
            case CATALOG: catalog(page); break;
            default: throw new IllegalArgumentException("Unknown destination");
        }
    }

    void newPiece() {
        section = Section.PIECES;
        category = "All";
        query = "";
        app.navigate(Destination.WARDROBE);
    }

    void showOutfits() {
        section = Section.OUTFITS;
        app.navigate(Destination.WARDROBE);
    }

    void showChecks() {
        section = Section.CHECKS;
        app.navigate(Destination.WARDROBE);
    }

    private void today(LinearLayout page) {
        page.addView(app.components.pageTitle("Today", null));
        String date = DateFormat.getDateInstance(DateFormat.FULL).format(new Date());
        ui.add(page, ui.text(date, 12, 610, ui.muted), 5);
        ui.add(page, app.components.primary("Generate an outfit for today", "spark", () ->
            app.suggestions.open(true, app.wardrobe.pin(), app.wardrobe.profile.occasion())), 16);
        Wardrobe.Piece pinned = app.wardrobe.owned(app.wardrobe.pin());
        if (pinned != null) ui.add(page, app.components.actionLine("Pinned · " + pinned.name, "hanger", () -> app.photoFlow.piece(pinned)), 8);
        ui.add(page, app.actionLine(QuickAction.ADD_CLOTHES), 8);
        ui.add(page, app.actionLine(QuickAction.CHECK_OUTFIT), 8);
        if (!app.wardrobe.outfits.isEmpty()) {
            ui.add(page, app.components.sectionTitle("Recent outfits"), 24);
            ui.add(page, outfitCard(app.wardrobe.outfits.get(0)), 10);
        }
    }

    private void wardrobe(LinearLayout page) {
        page.addView(app.components.pageTitle("Wardrobe", ui.iconButton("Add clothes", "plus", ui.olive, ui.onOlive,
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
        Section[] sections = Section.values();
        TextView[] labels = new TextView[sections.length];
        for (Section target : sections) {
            TextView label = ui.text(target.label + " " + target.count.applyAsLong(app.wardrobe), 12, 680, ui.ink);
            label.setGravity(Gravity.CENTER);
            label.setMinHeight(ui.dp(52));
            ui.activate(label, target.label, android.graphics.Color.TRANSPARENT, 12, android.graphics.Color.TRANSPARENT, () -> {
                Section old = section;
                section = target;
                segmentSelect(labels, indicator, row, true);
                if (old != section) wardrobeBody(body, true);
                else Motion.pop(label);
            });
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            labels[target.ordinal()] = label;
        }
        segment.addView(row, new FrameLayout.LayoutParams(-1,-2));
        row.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob) -> segmentSelect(labels, indicator, row, false));
        ui.add(page, segment, 15);
        ui.add(page, body, 14);
        wardrobeBody(body, false);
    }

    private void segmentSelect(TextView[] labels, View indicator, LinearLayout row, boolean animate) {
        int index = section.ordinal();
        if (row.getWidth() == 0) return;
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
        if (section == Section.PIECES) {
            LinearLayout results = ui.column();
            body.addView(app.components.search("Search your wardrobe", query, value -> { query = value; pieces(results); }), ui.match());
            ui.add(body, app.components.chips(wardrobeCategories(), category, value -> { category = value; wardrobeBody(body, true); }), 9);
            ui.add(body, results, 12);
            pieces(results);
        } else if (section == Section.OUTFITS) {
            if (app.wardrobe.outfits.isEmpty()) body.addView(app.components.empty("studio", "No saved outfits", "Start with a photo of an outfit you wear.",
                app.components.primary("Make an outfit", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.OUTFIT))));
            else app.components.grid(body, app.wardrobe.outfits, 2, this::outfitCard, animate);
        } else {
            if (app.wardrobe.checks.isEmpty()) body.addView(app.components.empty("camera", "No outfit checks", "Take a photo to get feedback on a look.",
                app.components.primary("Check an outfit", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.CHECK))));
            else app.components.grid(body, app.wardrobe.checks, 2, check -> app.components.imageCard(check.name, check.color,
                app.components.image("", check.photo, 145, true), () -> app.photoFlow.showCheck(check, true)), animate);
        }
        if (animate && section != Section.PIECES) Motion.enter(body, 0, ui.dp(10), 1, 300, 0);
    }

    private void pieces(LinearLayout results) {
        results.removeAllViews();
        List<Wardrobe.Piece> filtered = filter(app.wardrobe.pieces, category, query);
        if (filtered.isEmpty()) {
            boolean empty = app.wardrobe.pieces.stream().allMatch(piece -> piece.sample);
            results.addView(app.components.empty("hanger", empty ? "Start your wardrobe" : "No matching pieces",
                empty ? "Add something you wear often." : "Try another search or filter.",
                empty ? app.components.primary("Add clothes", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.CLOSET)) : null));
        } else {
            LinearLayout cards = ui.column(), more = ui.column();
            results.addView(cards, ui.match());
            ui.add(results, more, 8);
            appendPieces(cards, more, filtered, 0, piece -> product(piece, app.photoFlow::piece));
        }
    }

    private View outfitCard(Wardrobe.Outfit outfit) {
        OutfitCanvas canvas = new OutfitCanvas(ui, app.photos, app.wardrobe::piece, false, null, null);
        canvas.setMinimumHeight(ui.dp(137));
        canvas.show(outfit.layout, "", false);
        return app.components.imageCard(outfit.name, outfit.occasion, canvas, () -> app.studio.request(outfit, true));
    }

    private void catalog(LinearLayout page) {
        page.addView(app.components.pageTitle("Catalog", null));
        LinearLayout tools = ui.row();
        ui.equal(tools, app.components.secondary("Find similar", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.FIND)),
            app.components.secondary("Should I buy this?", null, () -> app.photoFlow.choose(PhotoFlow.Mode.COMPARE)), 8);
        ui.add(page, tools, 10);
        LinearLayout results = ui.column();
        ui.add(page, app.components.search("Search clothing types", catalogQuery, value -> {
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
        return app.components.chips(categories(), catalogCategory, value -> {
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
            results.addView(app.components.empty("search", "No matching clothing types", "Try another name or category.", null));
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
        app.components.grid(cards, filtered.subList(offset, end), app.columns(), type -> app.components.product(type.template(),
            false, app.photoHeight(), () -> app.showSheet("catalogType", type.name, 0, content -> {
                content.addView(app.components.image(type.asset(Garments.WHITE), "", 215, false), ui.match());
                ui.add(content, ui.body(type.category), 8);
            })), false);
        footer.removeAllViews();
        if (end < filtered.size()) footer.addView(app.components.secondary("Show more types", null,
            () -> appendCatalog(cards, footer, filtered, end)), ui.match());
    }

    void piecePicker(LinearLayout content, List<Wardrobe.Piece> pieces, Consumer<Wardrobe.Piece> select) {
        searchablePieces(content, pieces, piece -> product(piece, select));
    }

    void searchablePieces(LinearLayout content, List<Wardrobe.Piece> pieces, java.util.function.Function<Wardrobe.Piece, View> card) {
        LinearLayout results = ui.column();
        content.addView(app.components.search("Search pieces", "", query -> pickerResults(results, pieces, query, card)), ui.match());
        ui.add(content, results, 9);
        pickerResults(results, pieces, "", card);
    }

    private View product(Wardrobe.Piece piece, Consumer<Wardrobe.Piece> select) {
        return app.components.product(piece, false, app.photoHeight(), () -> select.accept(piece));
    }

    private void pickerResults(LinearLayout results, List<Wardrobe.Piece> pieces, String query, java.util.function.Function<Wardrobe.Piece, View> card) {
        results.removeAllViews();
        List<Wardrobe.Piece> matches = filter(pieces, "All", query);
        LinearLayout cards = ui.column(), more = ui.column();
        results.addView(cards, ui.match());
        ui.add(results, more, 8);
        if (matches.isEmpty()) results.addView(ui.body("No matching pieces."));
        else appendPieces(cards, more, matches, 0, card);
    }

    private void appendPieces(LinearLayout cards, LinearLayout more, List<Wardrobe.Piece> pieces, int offset,
                              java.util.function.Function<Wardrobe.Piece, View> card) {
        int end = Math.min(offset + CATALOG_PAGE, pieces.size());
        LinearLayout batch = ui.column();
        app.components.grid(batch, pieces.subList(offset, end), app.columns(), card, false);
        ui.add(cards, batch, offset == 0 ? 0 : 9);
        more.removeAllViews();
        if (end < pieces.size()) more.addView(app.components.secondary("Show more pieces", null,
            () -> appendPieces(cards, more, pieces, end, card)), ui.match());
    }

    private static List<String> wardrobeCategories() {
        List<String> filters = categories();
        filters.add(1, "Favorites");
        return filters;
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
            (category.equals("All") || category.equals(piece.category) || (category.equals("Favorites") && piece.favorite)) &&
            (piece.name + " " + piece.brand + " " + piece.color + " " + piece.category + " " + piece.details.material).toLowerCase(Locale.ROOT).contains(term))
            filtered.add(piece);
        return filtered;
    }
}
