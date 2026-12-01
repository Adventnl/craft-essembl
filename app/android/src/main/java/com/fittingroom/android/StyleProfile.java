package com.fittingroom.android;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class StyleProfile {
    private final MainActivity app;
    private final Ui ui;
    Wardrobe.Profile draft;
    boolean open, guide;
    int step;
    private int voteIndex;
    private int guideIndex;
    private String brandQuery = "", basicsQuery = "";
    private final Set<String> basics = new LinkedHashSet<>();

    StyleProfile(MainActivity app) { this.app = app; ui = app.ui; }

    void start() {
        draft = new Wardrobe.Profile(app.wardrobe.profile);
        basics.clear();
        brandQuery = "";
        basicsQuery = "";
        step = voteIndex = 0;
        guide = false;
        open = true;
        app.advance(1);
    }

    void startGuide() {
        guide = open = true;
        guideIndex = 0;
        app.advance(1);
    }

    String headerTitle() { return guide ? "Studio guide" : "Style profile"; }
    String stepLabel() { return guide ? (guideIndex + 1) + " / 3" : (step + 1) + " / 4"; }

    void back() {
        if (guide && guideIndex > 0) guideIndex--;
        else if (!guide && step > 0) step--;
        else open = false;
        app.advance(-1);
    }

    void save(Bundle out) {
        if (!open) return;
        out.putBoolean("profileOpen", true);
        out.putBoolean("profileGuide", guide);
        out.putInt("profileGuideIndex", guideIndex);
        out.putInt("profileStep", step);
        out.putInt("profileVoteIndex", voteIndex);
        out.putString("profileBrandQuery", brandQuery);
        out.putString("profileBasicsQuery", basicsQuery);
        out.putStringArrayList("profileBasics", new ArrayList<>(basics));
        if (draft != null) try { out.putString("profileDraft", draft.json().toString()); }
        catch (JSONException ignored) {}
    }

    void restore(Bundle state) {
        if (!state.getBoolean("profileOpen")) return;
        open = true;
        guide = state.getBoolean("profileGuide");
        guideIndex = state.getInt("profileGuideIndex");
        step = state.getInt("profileStep");
        voteIndex = state.getInt("profileVoteIndex");
        brandQuery = state.getString("profileBrandQuery", "");
        basicsQuery = state.getString("profileBasicsQuery", "");
        List<String> saved = state.getStringArrayList("profileBasics");
        if (saved != null) basics.addAll(saved);
        try { draft = new Wardrobe.Profile(new JSONObject(state.getString("profileDraft", "{}")), app.wardrobe.samples.looks.size()); }
        catch (JSONException error) { draft = new Wardrobe.Profile(app.wardrobe.profile); }
    }

    void render(LinearLayout page) {
        page.addView(progress(guide ? guideIndex : step, guide ? 3 : 4), ui.match());
        if (guide) { guide(page); return; }
        String[] titles = {"What styles do you like?", "Which brands do you wear?", "Would you wear this?", "Select your basics"};
        String[] descriptions = {"Choose styles and occasions for your outfit ideas.", "Pick the brands you wear most.",
            "Your picks shape future outfit ideas.", "Pick pieces you own to add them to your wardrobe."};
        ui.add(page, ui.heading(titles[step], 34), 20);
        ui.add(page, ui.body(descriptions[step]), 7);
        switch (step) {
            case 0: styles(page); break;
            case 1: brands(page); break;
            case 2: vote(page); break;
            default: basics(page); break;
        }
    }

    private View progress(int index, int count) {
        LinearLayout track = ui.row();
        track.setContentDescription("Step " + (index + 1) + " of " + count);
        for (int i = 0; i < count; i++) {
            View bar = new View(app);
            bar.setBackground(ui.shape(i <= index ? ui.olive : ui.panel, 40));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,ui.dp(5),1);
            if (i < count - 1) p.setMarginEnd(ui.dp(5));
            track.addView(bar,p);
            if (i == index && Motion.enabled()) {
                bar.setPivotX(0);
                bar.setScaleX(.15f);
                bar.animate().scaleX(1).setInterpolator(Motion.CURRENT).setDuration(480).start();
            }
        }
        return track;
    }

    private void styles(LinearLayout page) {
        LinearLayout choices = ui.column();
        app.components.grid(choices, app.wardrobe.samples.styles, 2, option -> toggleButton(option, draft.styles), true);
        ui.add(page, choices, 17);
        ui.add(page, app.components.sectionTitle("Dress for"), 23);
        LinearLayout roles = ui.column();
        app.components.grid(roles, Wardrobe.OCCASIONS, 2, option -> toggleButton(option, draft.occasions), false);
        ui.add(page, roles, 10);
        ui.add(page, app.components.primary("Continue", "arrow", this::next), 18);
        ui.add(page, app.components.secondary("Skip for now", null, this::next), 8);
    }

    private View toggleButton(String label, Set<String> selection) {
        FrameLayout holder = new FrameLayout(app);
        updateToggle(holder, label, selection);
        return holder;
    }

    private void updateToggle(FrameLayout holder, String label, Set<String> selection) {
        View chip = ui.chip(label, selection.contains(label), () -> {
            if (!selection.add(label)) selection.remove(label);
            updateToggle(holder, label, selection);
            Motion.pop(holder);
        });
        holder.removeAllViews();
        holder.addView(chip,new FrameLayout.LayoutParams(-1,-2));
    }

    private void brands(LinearLayout page) {
        LinearLayout results = ui.column();
        ui.add(page, app.components.search("Search brands", brandQuery, value -> { brandQuery = value; brandResults(results, false); }), 15);
        ui.add(page, results, 11);
        brandResults(results, true);
        ui.add(page, app.components.primary("Continue", "arrow", this::next), 17);
        ui.add(page, app.components.secondary("Skip for now", null, this::next), 8);
    }

    private void brandResults(LinearLayout container, boolean animate) {
        container.removeAllViews();
        String term = Wardrobe.clean(brandQuery, 40);
        Set<String> all = new LinkedHashSet<>(app.wardrobe.samples.brands);
        all.addAll(draft.brands);
        List<String> matching = new ArrayList<>();
        for (String brand : all) if (brand.toLowerCase(Locale.ROOT).contains(term.toLowerCase(Locale.ROOT))) matching.add(brand);
        if (matching.isEmpty() && !term.isEmpty()) {
            container.addView(app.components.secondary("Add " + term, "plus", () -> {
                draft.brands.add(term);
                brandResults(container, true);
            }));
        } else app.components.grid(container, matching, 2, brand -> toggleButton(brand, draft.brands), animate);
    }

    private void vote(LinearLayout page) {
        List<SampleCatalog.Look> looks = app.wardrobe.samples.looks;
        SampleCatalog.Look look = looks.get(voteIndex);
        ui.add(page, ui.text((voteIndex + 1) + " of " + looks.size(), 12, 690, ui.olive), 18);
        LinearLayout card = ui.column();
        card.setBackground(ui.shape(ui.white, 17, ui.line));
        OutfitCanvas preview = app.collage(look.pieces, true);
        card.addView(preview,new LinearLayout.LayoutParams(-1,ui.dp(252)));
        TextView caption = ui.heading(look.name, 21);
        caption.setPadding(ui.dp(13),ui.dp(11),ui.dp(13),ui.dp(13));
        card.addView(caption,ui.match());
        ui.add(page,card,8);
        preview.setOnTouchListener(new SwipeAction(preview, () -> react(1, preview), () -> react(-1, preview)));
        LinearLayout actions = ui.row();
        ui.equal(actions, app.components.secondary("Pass", "close", () -> react(-1, preview)),
            app.components.primary("I’d wear it", "check", () -> react(1, preview)), 9);
        ui.add(page,actions,12);
        ui.add(page, app.components.secondary("Continue to basics", null, this::next), 9);
    }

    private void react(int vote, View preview) {
        if (!preview.isAttachedToWindow() || !preview.isEnabled()) return;
        preview.setEnabled(false);
        preview.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        draft.votes.put(voteIndex, vote);
        Runnable advance = () -> {
            if (!preview.isAttachedToWindow() || !open || step != 2) return;
            if (voteIndex + 1 < app.wardrobe.samples.looks.size()) { voteIndex++; app.advance(vote); }
            else next();
        };
        if (Motion.enabled()) preview.animate().translationX(ui.dp(vote * 82)).rotation(vote * 7).alpha(.25f)
            .setDuration(175).setInterpolator(Motion.EXIT).withEndAction(advance).start();
        else advance.run();
    }

    private void basics(LinearLayout page) {
        LinearLayout results = ui.column();
        View save = app.components.primary("Save style profile", "check", this::finish);
        ui.add(page, app.components.search("Search basics", basicsQuery, value -> { basicsQuery = value; basicsResults(results, false); }), 15);
        ui.add(page, results, 11);
        basicsResults(results, true);
        ui.add(page, save, 14);
    }

    private void basicsResults(LinearLayout results, boolean animate) {
        results.removeAllViews();
        List<Wardrobe.Piece> available = new ArrayList<>();
        String term = basicsQuery.trim().toLowerCase(Locale.ROOT);
        for (Wardrobe.Piece piece : app.wardrobe.samples.pieces) {
            if ((piece.name + " " + piece.color + " " + piece.category).toLowerCase(Locale.ROOT).contains(term)) available.add(piece);
        }
        if (available.isEmpty()) results.addView(app.components.empty("search", "No matching pieces", "Try another name or color.", null));
        else app.components.grid(results, available, app.columns(), piece -> {
            FrameLayout holder = new FrameLayout(app);
            basicCard(holder, piece);
            return holder;
        }, animate);
    }

    private void basicCard(FrameLayout holder, Wardrobe.Piece piece) {
        holder.removeAllViews();
        holder.addView(app.components.product(piece, basics.contains(piece.id), app.photoHeight(), () -> {
            if (!basics.add(piece.id)) basics.remove(piece.id);
            basicCard(holder, piece);
            Motion.pop(holder);
        }), new FrameLayout.LayoutParams(-1,-2));
    }

    private void next() {
        if (step >= 3) { finish(); return; }
        step++;
        app.advance(1);
    }

    private void finish() {
        boolean first = !app.wardrobe.profile.complete;
        Wardrobe.Profile persisted = new Wardrobe.Profile(draft);
        persisted.complete = true;
        app.wardrobe.profile = persisted;
        for (Wardrobe.Piece piece : app.wardrobe.samples.pieces) if (basics.contains(piece.id)) {
            Wardrobe.Piece existing = app.wardrobe.piece(piece.id);
            app.wardrobe.put(existing.copy(false, existing.favorite));
        }
        if (!app.saveState("Style profile saved")) return;
        if (first) startGuide();
        else { open = false; app.advance(-1); }
    }

    private void guide(LinearLayout page) {
        String[] title = {"Your outfit board", "Build around your clothes", "Swap a piece"};
        String[] description = {"Drag a piece to move it. Pinch to resize it, or tap Arrange to lay out the whole outfit.",
            "Pick your own pieces or start with an outfit idea for the occasion.",
            "Tap a piece and choose Swap. Its replacement keeps its place on the board."};
        ui.add(page, ui.heading(title[guideIndex], 34), 20);
        List<Wardrobe.Piece> pieces = new ArrayList<>(Arrays.asList(app.wardrobe.samples.pieces.get(0),
            app.wardrobe.samples.pieces.get(2), app.wardrobe.samples.pieces.get(guideIndex == 2 ? 8 : 3)));
        if (guideIndex == 1) pieces.add(app.wardrobe.samples.pieces.get(1));
        OutfitCanvas sample = app.collage(pieces, true);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1,ui.dp(292));
        size.topMargin = ui.dp(15);
        page.addView(sample,size);
        ui.add(page, ui.body(description[guideIndex]), 13);
        boolean last = guideIndex == 2;
        ui.add(page, app.components.primary(last ? "Open Studio" : "Next", "arrow", () -> {
            if (last) app.navigate(Destination.STUDIO);
            else { guideIndex++; app.advance(1); }
        }), 16);
        ui.add(page, app.components.secondary("Done", null, () -> { open = false; app.advance(-1); }), 8);
    }
}
