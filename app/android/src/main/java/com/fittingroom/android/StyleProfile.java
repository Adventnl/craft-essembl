package com.fittingroom.android;

import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

final class StyleProfile {
    private enum Section {
        STYLE("Styles", "What styles do you like?"),
        OCCASION("Occasions", "Where do you get dressed for?"),
        CLIMATE("Climate", "What’s your usual climate?"),
        COLOR("Colors", "Which colors do you wear?"),
        FIT("Fit", "How do you like clothes to fit?"),
        SILHOUETTE("Silhouettes", "Which shapes feel right?"),
        AVOID("Avoid", "What should we leave out?"),
        BRANDS("Brands", "Which brands do you wear?"),
        LOOKS("Look ratings", "Would you wear this?"),
        STARTERS("Starter pieces", "Which pieces do you own?");

        final String label, question;
        Section(String label, String question) { this.label = label; this.question = question; }
    }

    private final MainActivity app;
    private final Ui ui;
    boolean open;
    private Section editing;
    private String history = "";
    private String query = "";

    StyleProfile(MainActivity app) {
        this.app = app;
        ui = app.ui;
        open = !app.wardrobe.profile.complete && app.wardrobe.readable();
    }

    private Wardrobe.Profile profile() { return app.wardrobe.profile; }
    private boolean setup() { return !profile().complete; }
    private Section current() {
        return setup() ? Section.values()[Math.max(0, Math.min(profile().setupStep, Section.values().length - 1))] : editing;
    }

    void start() {
        if (!app.wardrobe.readable()) {
            app.notifyUser("Couldn’t open your wardrobe. Restart the app to try again.");
            return;
        }
        open = true;
        editing = null;
        history = "";
        query = "";
        app.advance(1);
    }

    boolean showFooter() { return open && setup(); }
    boolean hasBack() { return !setup() || profile().setupStep > 0; }
    String headerTitle() { return setup() ? "Style setup" : "Profile"; }
    String stepLabel() { return setup() ? (current().ordinal() + 1) + " / " + Section.values().length : ""; }

    void back() {
        if (setup()) {
            if (hasBack()) move(-1);
            else app.finish();
            return;
        }
        if (editing != null || !history.isEmpty()) { editing = null; history = ""; }
        else open = false;
        query = "";
        app.advance(-1);
    }

    void save(Bundle out) {
        if (!open || setup()) return;
        out.putBoolean("profileSummary", true);
        if (editing != null) out.putString("profileSection", editing.name());
        out.putString("profileHistory", history);
    }

    void restore(Bundle state) {
        if (setup() || !state.getBoolean("profileSummary")) return;
        open = true;
        String section = state.getString("profileSection");
        if (section != null) editing = Section.valueOf(section);
        history = state.getString("profileHistory", "");
    }

    void footer(LinearLayout row) {
        Section section = current();
        if (section == Section.STARTERS) {
            row.addView(app.components.primary("Finish setup", "check", this::finishSetup), ui.match());
        } else if (section == Section.LOOKS) {
            ui.equal(row, app.components.secondary("Skip ratings", null, () -> move(1)),
                app.components.primary(OutfitRanking.nextLook(app.wardrobe) < 0 ? "Continue" : "Skip look", "arrow",
                    () -> rateNext(0, "")), 8);
        } else {
            ui.equal(row, app.components.secondary("Skip", null, () -> move(1)),
                app.components.primary("Continue", "arrow", () -> move(1)), 8);
        }
    }

    void render(LinearLayout page) {
        if (!history.isEmpty()) { renderHistory(page); return; }
        Section section = current();
        if (section == null) { summary(page); return; }
        page.addView(ui.heading(setup() ? section.question : section.label, 30), ui.match());
        switch (section) {
            case STYLE: styles(page); break;
            case OCCASION: choices(page, Wardrobe.OCCASIONS, () -> profile().occasions); break;
            case CLIMATE: climate(page); break;
            case COLOR: choices(page, PhotoFlow.COLORS, () -> profile().colors); break;
            case FIT:
                boolean street = OutfitRanking.streetProfile(profile());
                String example = street ? "Think about the fit of your tees, hoodies and jeans."
                    : "Think about the fit of your shirts, knitwear and trousers.";
                if (profile().climate.equals("Hot")) example = "Think about how much room you like in warm-weather clothes.";
                if (profile().climate.equals("Cold")) example = "Think about the room you need for layers in cold weather.";
                ui.add(page, ui.body(example), 8);
                choices(page, street ? java.util.Arrays.asList("Oversized", "Relaxed", "Regular", "Slim", "Tailored")
                    : Wardrobe.FITS, () -> profile().fits);
                break;
            case SILHOUETTE:
                List<String> options = new ArrayList<>(OutfitRanking.SILHOUETTES);
                if (profile().fits.contains("Oversized") || profile().fits.contains("Relaxed") || OutfitRanking.streetProfile(profile())) {
                    options.remove("Roomy layers");
                    options.add(0, "Roomy layers");
                }
                choices(page, options, () -> profile().silhouettes);
                break;
            case AVOID:
                ui.add(page, ui.body("Outfit suggestions exclude these when they appear in a piece’s details."), 8);
                choices(page, OutfitRanking.AVOIDS, () -> profile().avoids);
                customAvoid(page);
                break;
            case BRANDS: brands(page); break;
            case LOOKS: look(page); break;
            case STARTERS: starters(page); break;
        }
        if (!setup()) ui.add(page, app.components.primary("Done", "check", this::back), 14);
    }

    private void summary(LinearLayout page) {
        page.addView(app.components.pageTitle("Style profile", null));
        for (Section section : Section.values()) {
            if (section == Section.STARTERS) continue;
            String value;
            switch (section) {
                case STYLE: value = joined(profile().styles); break;
                case OCCASION: value = joined(profile().occasions); break;
                case CLIMATE: value = profile().climate; break;
                case COLOR: value = joined(profile().colors); break;
                case FIT: value = joined(profile().fits); break;
                case SILHOUETTE: value = joined(profile().silhouettes); break;
                case AVOID: value = joined(profile().avoids); break;
                case BRANDS: value = joined(profile().brands); break;
                default: value = profile().votes.size() + " rated"; break;
            }
            summaryRow(page, section.label, value, () -> {
                if (section == Section.LOOKS) openHistory("examples");
                else { editing = section; query = ""; app.advance(1); }
            });
        }
        summaryRow(page, "Taste memory", app.wardrobe.memory.ratings().size() + " ratings · "
            + app.wardrobe.memory.swapHistory().size() + " swaps", () -> openHistory("rating"));
        summaryRow(page, "Wear history", app.wardrobe.memory.wearHistory().size() + " logged", () -> openHistory("wear"));
        ui.add(page, app.components.actionLine("Settings", "filter", app::settings), 12);
    }

    private void summaryRow(LinearLayout page, String label, String value, Runnable action) {
        LinearLayout row = ui.column();
        row.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        row.addView(ui.text(label, 15, 680, ui.ink));
        TextView detail = ui.body(value.isEmpty() ? "Not set" : value);
        detail.setMaxLines(2);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        ui.add(row, detail, 3);
        ui.activate(row, label, ui.white, 13, ui.line, action);
        ui.add(page, row, 8);
    }

    private void openHistory(String kind) {
        history = kind;
        app.advance(1);
    }

    private void renderHistory(LinearLayout page) {
        if (history.equals("examples")) {
            page.addView(ui.heading("Look ratings", 30));
            List<Integer> indices = new ArrayList<>(profile().votes.keySet());
            Collections.sort(indices);
            for (int index : indices) {
                String caption = profile().votes.get(index) > 0 ? "Like" : "Less like this";
                String reason = profile().voteReasons.getOrDefault(index, "");
                SampleCatalog.Look look = app.wardrobe.samples.looks.get(index);
                summaryRow(page, look.name, reason.isEmpty() ? caption : caption + " · " + reason, () ->
                    app.showSheet("editRating", look.name, 0, content -> {
                        ui.add(content, app.collage(look.pieces, false), 4);
                        content.getChildAt(0).getLayoutParams().height = ui.dp(205);
                        ui.add(content, app.components.primary("Like", "heart", () -> updateExample(index, 1, "")), 8);
                        ui.add(content, app.components.secondary("Less like this", null, () ->
                            reasonDialog(reasonText -> updateExample(index, -1, reasonText))), 8);
                        ui.add(content, app.components.secondary("Clear rating", null, () -> updateExample(index, 0, "")), 8);
                    }));
            }
            if (indices.isEmpty()) ui.add(page, ui.body("No example looks rated."), 10);
            ui.add(page, app.components.primary("Rate more looks", "heart", () -> {
                history = "";
                editing = Section.LOOKS;
                app.advance(1);
            }), 12);
            return;
        }
        boolean wear = history.equals("wear");
        page.addView(ui.heading(wear ? "Wear history" : "Taste memory", 30));
        if (!wear) ui.add(page, ui.body("Ratings and swaps shape suggestions. Favorites and saved outfits also count."), 8);
        List<JSONObject> entries = wear ? app.wardrobe.memory.wearHistory() : app.wardrobe.memory.ratings();
        if (entries.isEmpty()) ui.add(page, ui.body(wear ? "Nothing logged yet." : "No wardrobe looks rated."), 12);
        for (JSONObject entry : entries) historyRow(page, entry, history);
        if (!wear && !app.wardrobe.memory.swapHistory().isEmpty()) {
            ui.add(page, app.components.sectionTitle("Swaps"), 19);
            for (JSONObject entry : app.wardrobe.memory.swapHistory()) historyRow(page, entry, "swap");
        }
    }

    private void historyRow(LinearLayout page, JSONObject entry, String kind) {
        List<String> names = new ArrayList<>();
        JSONArray items = entry.optJSONArray("pieces");
        if (items != null) for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null) names.add(item.optString("name"));
        }
        String label = String.join(kind.equals("swap") ? " → " : " · ", names);
        String detail = kind.equals("wear")
            ? DateFormat.getDateInstance().format(new Date(entry.optLong("time"))) + " · " + entry.optString("occasion")
            : kind.equals("swap") ? "Swap" : entry.optInt("rating") > 0 ? "Like" : "Less like this";
        if (!entry.optString("reason").isEmpty()) detail += " · " + entry.optString("reason");
        String caption = detail;
        summaryRow(page, label, detail, () -> app.confirm("Remove this entry?", caption, "Remove entry", () -> {
            app.wardrobe.memory.forget(kind, entry.optString("key"));
            if (app.saveState("")) { app.closeSheet(); app.refresh(); }
        }));
    }

    private void updateExample(int index, int rating, String reason) {
        if (rating == 0) profile().votes.remove(index);
        else profile().votes.put(index, rating);
        if (reason.isEmpty()) profile().voteReasons.remove(index);
        else profile().voteReasons.put(index, reason);
        if (app.saveState("")) { app.closeSheet(); app.refresh(); }
    }

    private static String joined(Set<String> values) { return String.join(", ", values); }

    private void styles(LinearLayout page) {
        List<String> labels = new ArrayList<>(app.wardrobe.samples.styles.keySet());
        LinearLayout grid = ui.column();
        app.components.grid(grid, labels, 2, label -> {
            FrameLayout holder = new FrameLayout(app);
            styleChoice(holder, label);
            return holder;
        }, false);
        ui.add(page, grid, 12);
    }

    private void styleChoice(FrameLayout holder, String label) {
        boolean selected = profile().styles.contains(label);
        LinearLayout row = ui.column();
        row.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
        row.setMinimumHeight(ui.dp(85));
        row.addView(ui.text(label, 14, 760, ui.ink));
        ui.add(row, ui.body(app.wardrobe.samples.styles.get(label)), 3);
        ui.activate(row, label, selected ? ui.tint : ui.white, 13, selected ? ui.olive : ui.line, () -> {
            toggle(profile().styles, label);
            styleChoice(holder, label);
        });
        row.setSelected(selected);
        holder.removeAllViews();
        holder.addView(row, new FrameLayout.LayoutParams(-1, -2));
    }

    private void choices(LinearLayout page, List<String> labels, java.util.function.Supplier<Set<String>> values) {
        LinearLayout grid = ui.column();
        app.components.grid(grid, labels, 2, label -> toggleButton(label, values), false);
        ui.add(page, grid, 12);
    }

    private View toggleButton(String label, java.util.function.Supplier<Set<String>> values) {
        FrameLayout holder = new FrameLayout(app);
        updateToggle(holder, label, values);
        return holder;
    }

    private void updateToggle(FrameLayout holder, String label, java.util.function.Supplier<Set<String>> values) {
        holder.removeAllViews();
        holder.addView(ui.chip(label, values.get().contains(label), () -> {
            toggle(values.get(), label);
            updateToggle(holder, label, values);
        }), new FrameLayout.LayoutParams(-1,-2));
    }

    private void toggle(Set<String> values, String label) {
        if (!values.add(label)) values.remove(label);
        app.saveState("");
    }

    private void climate(LinearLayout page) {
        ui.add(page, app.components.chips(OutfitRanking.CLIMATES, profile().climate, option -> {
            profile().climate = option.equals(profile().climate) ? "" : option;
            app.saveState("");
            app.refresh();
        }), 12);
    }

    private void customAvoid(LinearLayout page) {
        List<String> custom = new ArrayList<>(profile().avoids);
        custom.removeAll(OutfitRanking.AVOIDS);
        if (!custom.isEmpty()) choices(page, custom, () -> profile().avoids);
        android.widget.EditText input = ui.input("Color, material or style", query, 50);
        app.components.watch(input, value -> query = value);
        ui.add(page, input, 12);
        ui.add(page, app.components.secondary("Add to avoid list", "plus", () -> {
            String text = Wardrobe.clean(query, 50);
            if (text.isEmpty()) return;
            profile().avoids.add(text);
            if (app.saveState("")) { query = ""; app.hideKeyboard(); app.refresh(); }
        }), 7);
    }

    private void brands(LinearLayout page) {
        LinearLayout results = ui.column();
        ui.add(page, app.components.search("Search brands", query, value -> { query = value; brandResults(results); }), 12);
        ui.add(page, results, 8);
        brandResults(results);
    }

    private void brandResults(LinearLayout results) {
        results.removeAllViews();
        String term = Wardrobe.clean(query, 80);
        List<String> brands = app.wardrobe.samples.brands(term, profile().brands);
        boolean exactName = brands.stream().anyMatch(brand -> brand.equalsIgnoreCase(term));
        if (!term.isEmpty() && !exactName)
            results.addView(app.components.secondary("Add “" + term + "”", "plus", () -> {
                profile().brands.add(term);
                if (app.saveState("")) { app.hideKeyboard(); brandResults(results); }
            }), ui.match());
        LinearLayout list = ui.column();
        app.components.grid(list, brands.subList(0, Math.min(24, brands.size())), 2,
            brand -> toggleButton(brand, () -> profile().brands), false);
        ui.add(results, list, 8);
        if (brands.size() > 24) ui.add(results, ui.body("Search to see more brands."), 8);
    }

    private void look(LinearLayout page) {
        int index = OutfitRanking.nextLook(app.wardrobe);
        if (index < 0) { ui.add(page, ui.body("You’ve seen the looks that match your preferences."), 12); return; }
        SampleCatalog.Look look = app.wardrobe.samples.looks.get(index);
        ui.add(page, ui.heading(look.name, 21), 10);
        OutfitCanvas preview = app.collage(look.pieces, false);
        ui.add(page, preview, 8);
        preview.getLayoutParams().height = ui.dp(245);
        preview.setOnTouchListener(new SwipeAction(preview, () -> rateNext(1, ""),
            () -> reasonDialog(reason -> rateNext(-1, reason))));
        LinearLayout row = ui.row();
        ui.equal(row, app.components.secondary("Less like this", null, () -> reasonDialog(reason -> rateNext(-1, reason))),
            app.components.primary("I’d wear it", "heart", () -> rateNext(1, "")), 8);
        ui.add(page, row, 10);
        if (!setup()) ui.add(page, app.components.secondary("Skip look", null, () -> rateNext(0, "")), 8);
    }

    void reasonDialog(Consumer<String> choice) {
        List<String> reasons = new ArrayList<>(StyleMemory.REASONS);
        reasons.add("No reason");
        app.components.choiceDialog("Why less like this?", reasons,
            reason -> choice.accept(reason.equals("No reason") ? "" : reason));
    }

    private void rateNext(int rating, String reason) {
        int index = OutfitRanking.nextLook(app.wardrobe);
        if (index < 0) {
            if (setup()) move(1);
            return;
        }
        profile().seenLooks.add(index);
        if (rating != 0) profile().votes.put(index, rating);
        if (!reason.isEmpty()) profile().voteReasons.put(index, reason);
        if (setup() && (profile().seenLooks.size() >= 4 || OutfitRanking.nextLook(app.wardrobe) < 0)) {
            profile().setupStep++;
        }
        if (app.saveState("")) app.advance(1);
    }

    private void starters(LinearLayout page) {
        ui.add(page, ui.body("Select items like yours, add a photo, or start with an empty wardrobe."), 7);
        ui.add(page, app.components.secondary("Add clothes", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.CLOSET)), 10);
        LinearLayout grid = ui.column();
        List<Wardrobe.Piece> pieces = OutfitRanking.starters(app.wardrobe);
        app.components.grid(grid, pieces, app.columns(), piece -> {
            FrameLayout holder = new FrameLayout(app);
            starterCard(holder, piece);
            return holder;
        }, false);
        ui.add(page, grid, 10);
    }

    private void starterCard(FrameLayout holder, Wardrobe.Piece sample) {
        holder.removeAllViews();
        holder.addView(app.components.product(sample, profile().starters.contains(sample.id) || app.wardrobe.owned(sample.id) != null,
            app.photoHeight(), () -> {
                if (app.wardrobe.owned(sample.id) != null) return;
                toggle(profile().starters, sample.id);
                starterCard(holder, sample);
            }), new FrameLayout.LayoutParams(-1,-2));
    }

    private void move(int direction) {
        profile().setupStep = current().ordinal() + direction;
        if (!app.saveState("")) return;
        query = "";
        app.advance(direction);
    }

    private void finishSetup() {
        for (String id : profile().starters) {
            Wardrobe.Piece sample = app.wardrobe.samples.piece(id);
            if (sample != null && Wardrobe.clothing(sample) && app.wardrobe.owned(id) == null)
                app.wardrobe.put(sample.copy(false, false));
        }
        profile().starters.clear();
        profile().complete = true;
        if (app.saveState("")) app.navigate(Destination.TODAY);
    }
}
