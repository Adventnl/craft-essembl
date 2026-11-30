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
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class Screens {
    private static final List<String> SECTIONS = Arrays.asList("Pieces", "Outfits", "Checks");
    private final MainActivity app;
    private final Ui ui;
    String section = "Pieces";
    private String category = "All", shopCategory = "All";
    private String query = "", shopQuery = "";
    private boolean ownedOnly;
    private boolean animateDaily = true;

    Screens(MainActivity app) { this.app = app; ui = app.ui; }

    void save(Bundle out) {
        out.putString("section", section);
        out.putString("wardrobeCategory", category);
        out.putString("shopCategory", shopCategory);
        out.putString("query", query);
        out.putString("shopQuery", shopQuery);
        out.putBoolean("ownedOnly", ownedOnly);
    }

    void restore(Bundle state) {
        section = state.getString("section", "Pieces");
        category = state.getString("wardrobeCategory", "All");
        shopCategory = state.getString("shopCategory", "All");
        query = state.getString("query", "");
        shopQuery = state.getString("shopQuery", "");
        ownedOnly = state.getBoolean("ownedOnly");
    }

    void render(int tab, LinearLayout page) {
        switch (tab) {
            case 0: today(page); break;
            case 1: wardrobe(page); break;
            case 2: app.studio.render(page); break;
            case 3: shop(page); break;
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
        String occasion = app.wardrobe.profile.occasion();
        List<List<Wardrobe.Piece>> ideas = app.wardrobe.ideas(occasion, true, "");
        List<Wardrobe.Piece> look = ideas.isEmpty() ? new ArrayList<>() : ideas.get(0);
        if (look.size() >= 2) ui.add(page, dailyCard(look, occasion), 19);
        else ui.add(page, app.empty("hanger", "Build your daily look", "Add pieces you wear often to get outfit ideas.",
            app.primary("Add clothes", "plus", () -> app.photoFlow.choose("closet"))), 14);

        ui.add(page, app.sectionTitle("Style tools"), 23);
        LinearLayout first = ui.row();
        ui.equal(first, tool("Make an outfit", "studio", ui.tint, () -> app.studio.request(null, false)),
            tool("Outfit ideas", "spark", ui.peach, () -> app.studio.openIdeas("")), 9);
        ui.add(page, first, 10);
        LinearLayout second = ui.row();
        ui.equal(second, tool("Add clothes", "hanger", ui.panel, () -> app.photoFlow.choose("closet")),
            tool("Check my outfit", "camera", ui.tint, () -> app.photoFlow.choose("check")), 9);
        ui.add(page, second, 9);
        if (!app.wardrobe.profile.complete)
            ui.add(page, app.actionLine("Find your style", "profile", app.style::start), 13);
    }

    private View dailyCard(List<Wardrobe.Piece> look, String occasion) {
        boolean sample = look.stream().allMatch(piece -> piece.sample);
        String name = sample && !app.wardrobe.profile.complete ? "Denim & soft layers" : Wardrobe.name(look, occasion);
        Wardrobe.Outfit saved = findSaved(look);
        LinearLayout card = ui.column();
        card.setBackground(ui.shape(ui.white, 20, ui.line));
        card.setClipToOutline(true);
        FrameLayout feature = new FrameLayout(app);
        OutfitCanvas canvas = app.collage(look, animateDaily);
        animateDaily = false;
        feature.addView(canvas, new FrameLayout.LayoutParams(-1, ui.dp(232)));

        TextView tag = ui.text(sample ? "Sample outfit" : occasion, 11, 720, ui.olive);
        tag.setPadding(ui.dp(10),ui.dp(6),ui.dp(10),ui.dp(6));
        tag.setBackground(ui.shape(ui.white, 50));
        FrameLayout.LayoutParams tagLayout = new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);
        tagLayout.setMargins(ui.dp(11),ui.dp(11),0,0);
        feature.addView(tag, tagLayout);
        FrameLayout.LayoutParams heartLayout = new FrameLayout.LayoutParams(ui.dp(48),ui.dp(48),Gravity.TOP|Gravity.END);
        heartLayout.setMargins(0,ui.dp(8),ui.dp(8),0);
        FrameLayout heart = new FrameLayout(app);
        updateDailyHeart(heart, look, name, occasion, saved, false);
        feature.addView(heart, heartLayout);
        card.addView(feature, ui.match());

        LinearLayout bottom = ui.column();
        bottom.setPadding(ui.dp(15),ui.dp(13),ui.dp(15),ui.dp(14));
        bottom.addView(ui.heading(name, 27));
        ui.add(bottom, ui.text(look.size() + " pieces", 12, 570, ui.muted), 4);
        LinearLayout actions = ui.row();
        ui.equal(actions, app.primary("Open in Studio", "arrow",
                () -> app.studio.request(new Wardrobe.Outfit("", name, occasion, Wardrobe.arrange(look)), false)),
            app.secondary("More looks", null, () -> app.studio.openIdeas("")), 8);
        ui.add(bottom, actions, 13);
        card.addView(bottom, ui.match());
        return card;
    }

    private void updateDailyHeart(FrameLayout holder, List<Wardrobe.Piece> look, String name, String occasion,
                                  Wardrobe.Outfit saved, boolean animate) {
        holder.removeAllViews();
        View button = ui.iconButton(saved == null ? "Save outfit" : "Remove saved outfit",
            saved == null ? "heart" : "heartFill", ui.white, ui.olive, () -> {
                if (saved == null) app.wardrobe.put(new Wardrobe.Outfit(Wardrobe.id(), name, occasion, Wardrobe.arrange(look)));
                else app.wardrobe.outfits.remove(saved);
                if (app.saveState(saved == null ? "Outfit saved" : "Removed from saved outfits"))
                    updateDailyHeart(holder, look, name, occasion, findSaved(look), true);
            });
        button.setSelected(saved != null);
        holder.addView(button, new FrameLayout.LayoutParams(-1,-1));
        if (animate) Motion.pop(holder);
    }

    private Wardrobe.Outfit findSaved(List<Wardrobe.Piece> look) {
        for (Wardrobe.Outfit outfit : app.wardrobe.outfits) {
            if (outfit.layout.size() == look.size() && look.stream()
                .allMatch(piece -> outfit.layout.stream().anyMatch(slot -> slot.id.equals(piece.id)))) return outfit;
        }
        return null;
    }

    View tool(String label, String icon, int background, Runnable action) {
        LinearLayout card = ui.column();
        card.setMinimumHeight(ui.dp(88));
        card.setPadding(ui.dp(12),ui.dp(12),ui.dp(12),ui.dp(11));
        Glyph glyph = new Glyph(app, icon, ui.olive, 22);
        card.addView(glyph, new LinearLayout.LayoutParams(ui.dp(25), ui.dp(25)));
        ui.add(card, ui.text(label, 13, 720, ui.ink), 9);
        ui.activate(card, label, background, 14, android.graphics.Color.TRANSPARENT, action);
        return card;
    }

    private void wardrobe(LinearLayout page) {
        page.addView(app.pageTitle("Wardrobe", ui.iconButton("Add clothes", "plus", ui.olive, ui.onOlive,
            () -> app.photoFlow.choose("closet"))));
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
        String[] counts = {"" + app.wardrobe.pieces.size(), "" + app.wardrobe.outfits.size(), "" + app.wardrobe.checks.size()};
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
            LinearLayout search = ui.row();
            View field = app.search("Search your wardrobe", query, value -> { query = value; pieces(results, false); });
            LinearLayout.LayoutParams width = new LinearLayout.LayoutParams(0,-2,1);
            width.setMarginEnd(ui.dp(8));
            search.addView(field, width);
            View filter = ui.iconButton(ownedOnly ? "Show all clothes" : "Show only my clothes", "filter",
                ownedOnly ? ui.olive : ui.white, ownedOnly ? ui.onOlive : ui.olive, () -> {
                    ownedOnly = !ownedOnly;
                    wardrobeBody(body, true);
                });
            filter.setSelected(ownedOnly);
            search.addView(filter);
            body.addView(search, ui.match());
            ui.add(body, app.chips(categories(), category, value -> { category = value; wardrobeBody(body, true); }), 9);
            ui.add(body, results, 12);
            pieces(results, animate);
        } else if (section.equals("Outfits")) {
            if (app.wardrobe.outfits.isEmpty()) body.addView(app.empty("studio", "No saved outfits", "Save a look from Today or make one in Studio.",
                app.primary("Make an outfit", "plus", () -> app.studio.request(null, false))));
            else app.grid(body, app.wardrobe.outfits, 2, this::outfitCard, animate);
        } else {
            if (app.wardrobe.checks.isEmpty()) body.addView(app.empty("camera", "No outfit checks", "Take a photo to get feedback on a look.",
                app.primary("Check an outfit", "camera", () -> app.photoFlow.choose("check"))));
            else app.grid(body, app.wardrobe.checks, 2, check -> imageCard(check.name, check.color,
                app.image("", check.photo, 145, true), () -> app.photoFlow.showCheck(check, true)), animate);
        }
        if (animate && !section.equals("Pieces")) Motion.enter(body, 0, ui.dp(10), 1, 300, 0);
    }

    private void pieces(LinearLayout results, boolean animate) {
        results.removeAllViews();
        List<Wardrobe.Piece> filtered = filter(app.wardrobe.pieces, category, query, ownedOnly);
        if (filtered.isEmpty()) {
            boolean empty = app.wardrobe.pieces.isEmpty() || (ownedOnly && app.wardrobe.pieces.stream().allMatch(piece -> piece.sample));
            results.addView(app.empty("hanger", empty ? "Start your wardrobe" : "No matching pieces",
                empty ? "Add a photo of something you wear often." : "Try another name or category.",
                empty ? app.primary("Add clothes", "camera", () -> app.photoFlow.choose("closet")) : null));
        } else app.grid(results, filtered, app.columns(), piece -> app.product(piece, false, app.photoHeight(),
            () -> app.photoFlow.piece(piece, false)), animate);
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

    private void shop(LinearLayout page) {
        page.addView(app.pageTitle("Shop", null));
        LinearLayout results = ui.column();
        ui.add(page, app.search("Search for a piece", shopQuery, value -> { shopQuery = value; shopResults(results, false); }), 15);
        LinearLayout row = ui.row();
        ui.equal(row, tool("Should I buy this?", "shop", ui.tint, () -> app.photoFlow.choose("buy")),
            tool("Find it from a photo", "search", ui.peach, () -> app.photoFlow.choose("find")), 9);
        ui.add(page, row, 13);
        ui.add(page, app.actionLine("What’s missing from my wardrobe?", "spark", this::gaps), 11);
        ui.add(page, app.sectionTitle("Sample collection"), 24);
        FrameLayout categories = new FrameLayout(app);
        categories.addView(shopCategories(results, categories));
        ui.add(page, categories, 9);
        ui.add(page, results, 11);
        shopResults(results, false);
    }

    private View shopCategories(LinearLayout results, FrameLayout holder) {
        return app.chips(categories(), shopCategory, value -> {
            shopCategory = value;
            holder.removeAllViews();
            holder.addView(shopCategories(results, holder));
            shopResults(results, true);
        });
    }

    private void shopResults(LinearLayout results, boolean animate) {
        results.removeAllViews();
        List<Wardrobe.Piece> filtered = filter(Wardrobe.CATALOG, shopCategory, shopQuery, false);
        if (filtered.isEmpty()) results.addView(app.empty("search", "No matching pieces", "Try another name or category.", null));
        else app.grid(results, filtered, app.columns(), piece -> app.product(piece, false, app.photoHeight(),
            () -> app.photoFlow.piece(piece, true)), animate);
    }

    private void gaps() {
        List<String> roles = new ArrayList<>(Arrays.asList("Tops", "Bottoms", "Shoes"));
        List<Wardrobe.Piece> owned = new ArrayList<>();
        for (Wardrobe.Piece piece : app.wardrobe.pieces) if (!piece.sample) owned.add(piece);
        roles.sort(Comparator.comparingLong(role -> owned.stream().filter(piece -> role.equals(piece.category)).count()));
        List<String> missing = new ArrayList<>();
        for (String role : roles) if (owned.stream().noneMatch(piece -> piece.category.equals(role))) missing.add(role);
        app.showSheet("gaps", "Wardrobe gaps", 0, content -> {
            if (missing.isEmpty()) content.addView(ui.body("You have fewer " + roles.get(0).toLowerCase(Locale.ROOT) + " than other essentials."));
            else content.addView(ui.body("Add a few essentials for more outfit combinations."));
            for (String role : missing.isEmpty() ? roles.subList(0, 1) : missing)
                ui.add(content, app.actionLine(role, "hanger", () -> { shopCategory = role; app.navigate(3); }), 10);
        });
    }

    private static List<String> categories() {
        List<String> all = new ArrayList<>();
        all.add("All");
        all.addAll(Wardrobe.CATEGORIES);
        return all;
    }

    private static List<Wardrobe.Piece> filter(List<Wardrobe.Piece> source, String category, String query, boolean ownedOnly) {
        String term = query.trim().toLowerCase(Locale.ROOT);
        List<Wardrobe.Piece> filtered = new ArrayList<>();
        for (Wardrobe.Piece piece : source) if ((!ownedOnly || !piece.sample) &&
            (category.equals("All") || category.equals(piece.category)) &&
            (piece.name + " " + piece.brand + " " + piece.color + " " + piece.category).toLowerCase(Locale.ROOT).contains(term))
            filtered.add(piece);
        return filtered;
    }
}
