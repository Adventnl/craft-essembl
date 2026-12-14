package com.fittingroom.android;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class Suggestions {
    private static final String SHEET = "suggestions";
    private final MainActivity app;
    private final Ui ui;
    private boolean today;
    private String occasion, comfort, pin, error = "";
    private int index, request;
    private List<Suggestion> options = new ArrayList<>();

    private static final class Suggestion {
        final List<Wardrobe.Piece> pieces;
        final String title, note;
        String saveId = "";

        Suggestion(List<Wardrobe.Piece> pieces, String title, String note) {
            this.pieces = pieces;
            this.title = title;
            this.note = note;
        }
    }

    Suggestions(MainActivity app) { this.app = app; ui = app.ui; }

    void open(boolean today, String pin, String occasion) {
        this.today = today;
        this.pin = pin;
        this.occasion = occasion;
        comfort = OutfitRanking.defaultComfort(app.wardrobe.profile);
        generate();
    }

    private void generate() {
        request++;
        error = "";
        index = 0;
        options = new ArrayList<>();
        for (OutfitRanking.Look look : OutfitRanking.rank(app.wardrobe, occasion, comfort, pin, System.currentTimeMillis()))
            options.add(new Suggestion(look.pieces, today ? "Today’s outfit" : "Outfit idea", ""));
        show(0);
    }

    private List<Wardrobe.Piece> current(Suggestion suggestion) {
        List<Wardrobe.Piece> pieces = app.wardrobe.resolveOwned(suggestion.pieces);
        if (pieces.stream().anyMatch(piece -> !OutfitRanking.allowed(app.wardrobe.profile, piece)))
            return java.util.Collections.emptyList();
        return pieces;
    }

    private void show(int direction) {
        Suggestion suggestion = options.isEmpty() ? null : options.get(index);
        List<Wardrobe.Piece> pieces = suggestion == null ? java.util.Collections.emptyList() : current(suggestion);
        String title = pieces.isEmpty() ? (today ? "Today’s outfit" : "Outfit ideas") : suggestion.title;
        app.showSheet(SHEET, title, direction, content -> {
            settings(content);
            if (!error.isEmpty()) ui.add(content, ui.body(error), 8);
            if (pieces.isEmpty()) {
                Wardrobe.Piece pinned = app.wardrobe.owned(pin);
                if (!pin.isEmpty() && (pinned == null || !OutfitRanking.allowed(app.wardrobe.profile, pinned))) {
                    ui.add(content, ui.body(pinned == null ? "Your pinned item was removed." : "Your pinned item conflicts with your avoid list."), 10);
                } else if (suggestion != null) {
                    ui.add(content, ui.body("The wardrobe changed. Generate a new outfit."), 10);
                    ui.add(content, app.components.primary("Generate again", "spark", this::generate), 8);
                } else {
                    ui.add(content, ui.body("Add eligible clothes to make an outfit."), 10);
                    gaps(content, OutfitRanking.gaps(pieces, comfort));
                }
                return;
            }

            OutfitCanvas preview = app.collage(pieces, false);
            ui.add(content, preview, 8);
            preview.getLayoutParams().height = ui.dp(190);
            for (Wardrobe.Piece piece : pieces) {
                LinearLayout line = ui.row();
                TextView name = ui.text(piece.name, 14, 660, ui.ink);
                line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                if (piece.id.equals(pin)) line.addView(ui.text("Pinned", 13, 620, ui.muted));
                else line.addView(ui.iconButton("Swap " + piece.name, "swap", ui.white, ui.olive,
                    () -> swap(suggestion, piece)));
                ui.add(content, line, 4);
            }
            if (!suggestion.note.isEmpty()) ui.add(content, ui.body(suggestion.note), 8);
            List<String> missing = OutfitRanking.gaps(pieces, comfort);
            gaps(content, missing);

            LinearLayout actions = ui.row();
            ui.equal(actions, app.components.primary("Save outfit", "check", () -> save(suggestion)),
                app.components.secondary("Open in Studio", "studio", () -> use(suggestion)), 8);
            ui.add(content, actions, 9);
            if (missing.isEmpty()) wearButton(content, pieces, occasion, () -> show(0));
            ratingButtons(content, pieces, occasion, () -> show(0));
            if (options.size() > 1) browse(content);
            ui.add(content, app.components.secondary("Generate again", "spark", this::generate), 8);
            boolean paired = app.stylist.paired();
            Runnable help = () -> app.connectionHelp(SHEET, () -> show(0));
            String action = !paired ? "Connect ChatGPT" : error.isEmpty() ? "Ask ChatGPT" : "Retry with ChatGPT";
            ui.add(content, app.components.secondary(action, null, paired ? this::ask : help), 8);
            if (paired && !error.isEmpty())
                ui.add(content, app.components.secondary("Connection help", null, help), 8);
        });
    }

    private void settings(LinearLayout content) {
        LinearLayout settings = ui.row();
        LinearLayout occasionField = ui.column(), comfortField = ui.column();
        occasionField.addView(ui.text("Occasion", 13, 650, ui.ink));
        ui.add(occasionField, app.components.choice(occasion, Wardrobe.OCCASIONS, value -> { occasion = value; generate(); }), 4);
        comfortField.addView(ui.text("Comfort", 13, 650, ui.ink));
        ui.add(comfortField, app.components.choice(comfort, OutfitRanking.COMFORT, value -> { comfort = value; generate(); }), 4);
        ui.equal(settings, occasionField, comfortField, 8);
        content.addView(settings, ui.match());
        Wardrobe.Piece pinned = app.wardrobe.owned(pin);
        ui.add(content, app.components.secondary(pinned == null ? "Pin a piece" : "Pinned · " + pinned.name, "hanger", this::choosePin), 7);
    }

    private void choosePin() {
        app.showSheet("pin", "Pin a piece", 0, content -> {
            if (!pin.isEmpty()) ui.add(content, app.components.secondary("Clear pin", "close", () -> setPin("")), 0);
            List<Wardrobe.Piece> pieces = new ArrayList<>();
            for (Wardrobe.Piece piece : app.wardrobe.pieces)
                if (!piece.sample && OutfitRanking.allowed(app.wardrobe.profile, piece)) pieces.add(piece);
            if (pieces.isEmpty()) ui.add(content, ui.body("Add an eligible piece to pin."), 7);
            else app.screens.piecePicker(content, pieces, piece -> setPin(piece.id));
            ui.add(content, app.components.secondary("Back to outfit", "back", () -> show(-1)), 8);
        });
    }

    private void setPin(String value) {
        if (today) {
            app.wardrobe.pin(value);
            if (!app.saveState("")) return;
            app.refresh();
        }
        pin = value;
        generate();
    }

    private void gaps(LinearLayout content, List<String> missing) {
        if (missing.isEmpty()) return;
        ui.add(content, ui.text("Missing pieces", 14, 720, ui.ink), 9);
        for (String category : missing) {
            String label = category.equals("Tops") ? "a top" : category.equals("Outerwear") ? "a layer"
                : category.toLowerCase(java.util.Locale.ROOT);
            ui.add(content, app.components.secondary("Add " + label, "plus",
                () -> app.photoFlow.choose(PhotoFlow.Mode.CLOSET, category)), 6);
        }
    }

    private void browse(LinearLayout content) {
        LinearLayout row = ui.row();
        View previous = ui.iconButton("Previous outfit", "back", ui.white, ui.ink, () -> { index--; show(-1); });
        ui.enable(previous, index > 0);
        row.addView(previous);
        TextView count = ui.text((index + 1) + " of " + options.size(), 13, 660, ui.muted);
        count.setGravity(android.view.Gravity.CENTER);
        row.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        View next = ui.iconButton("Next outfit", "next", ui.white, ui.ink, () -> { index++; show(1); });
        ui.enable(next, index + 1 < options.size());
        row.addView(next);
        ui.add(content, row, 8);
    }

    private void swap(Suggestion suggestion, Wardrobe.Piece from) {
        Set<String> used = new HashSet<>();
        List<Wardrobe.Piece> current = current(suggestion);
        for (Wardrobe.Piece piece : current) used.add(piece.id);
        Map<String, Double> scores = OutfitRanking.eligible(app.wardrobe, occasion, comfort, System.currentTimeMillis());
        List<Wardrobe.Piece> candidates = new ArrayList<>();
        for (Wardrobe.Piece piece : app.wardrobe.pieces)
            if (piece.category.equals(from.category) && scores.containsKey(piece.id) && !used.contains(piece.id)) candidates.add(piece);
        candidates.sort(Comparator.<Wardrobe.Piece>comparingDouble(piece -> {
            List<Wardrobe.Piece> look = new ArrayList<>(current);
            look.set(look.indexOf(from), piece);
            return OutfitRanking.assess(app.wardrobe, look, occasion, comfort, scores).score;
        }).reversed().thenComparing(piece -> piece.id));
        app.showSheet("todaySwap", "Swap " + from.name, 0, content -> {
            if (candidates.isEmpty()) {
                ui.add(content, ui.body("Add another piece in this category to swap."), 5);
                ui.add(content, app.components.secondary("Add clothes", "plus",
                    () -> app.photoFlow.choose(PhotoFlow.Mode.CLOSET, from.category)), 8);
            } else app.screens.piecePicker(content, candidates, to -> {
                try {
                    app.wardrobe.memory.swap(from, to);
                    if (!app.saveState("")) return;
                    List<Wardrobe.Piece> pieces = new ArrayList<>(current);
                    pieces.set(pieces.indexOf(from), to);
                    options.set(index, new Suggestion(pieces, today ? "Today’s outfit" : "Outfit idea", ""));
                    show(-1);
                } catch (JSONException e) { app.notifyUser("Couldn’t save the swap."); }
            });
            ui.add(content, app.components.secondary("Back to outfit", "back", () -> show(-1)), 8);
        });
    }

    private void save(Suggestion suggestion) {
        List<Wardrobe.Piece> pieces = current(suggestion);
        if (pieces.isEmpty()) { show(0); return; }
        String id = suggestion.saveId.isEmpty() ? Wardrobe.id() : suggestion.saveId;
        app.wardrobe.put(new Wardrobe.Outfit(id, suggestion.title, occasion, Wardrobe.arrange(pieces)));
        if (app.saveState("Outfit saved")) { suggestion.saveId = id; app.refresh(); }
    }

    private void use(Suggestion suggestion) {
        List<Wardrobe.Piece> pieces = current(suggestion);
        if (pieces.isEmpty()) { show(0); return; }
        app.studio.request(new Wardrobe.Outfit(suggestion.saveId, suggestion.title, occasion, Wardrobe.arrange(pieces)),
            !suggestion.saveId.isEmpty());
    }

    void wearButton(LinearLayout content, List<Wardrobe.Piece> pieces, String occasion, Runnable refresh) {
        ui.add(content, app.components.secondary("Mark worn", "check", () -> {
            List<Wardrobe.Piece> owned = app.wardrobe.resolveOwned(pieces);
            if (owned.isEmpty()) { app.notifyUser("A piece is missing. Update this outfit first."); return; }
            try {
                if (!app.wardrobe.memory.wear(owned, occasion, System.currentTimeMillis())) {
                    app.notifyUser("Already logged today");
                } else if (app.saveState("Wear logged")) refresh.run();
            } catch (JSONException e) { app.notifyUser("Couldn’t log wear."); }
        }), 8);
    }

    void ratingButtons(LinearLayout content, List<Wardrobe.Piece> pieces, String occasion, Runnable refresh) {
        JSONObject rated = app.wardrobe.memory.rating(pieces, occasion);
        int rating = rated.optInt("rating");
        LinearLayout row = ui.row();
        ui.equal(row, rating == 1
                ? app.components.primary("Liked", "heartFill", () -> rate(pieces, occasion, 0, "", refresh))
                : app.components.secondary("Like", "heart", () -> rate(pieces, occasion, 1, "", refresh)),
            rating == -1 ? app.components.primary("Less like this", "check", () -> rate(pieces, occasion, 0, "", refresh))
                : app.components.secondary("Less like this", null, () ->
                    app.style.reasonDialog(reason -> rate(pieces, occasion, -1, reason, refresh))), 8);
        ui.add(content, row, 8);
        if (!rated.optString("reason").isEmpty()) ui.add(content, ui.body(rated.optString("reason")), 5);
    }

    private void rate(List<Wardrobe.Piece> pieces, String occasion, int value, String reason, Runnable refresh) {
        try {
            app.wardrobe.memory.vote(pieces, occasion, value, reason);
            if (app.saveState(value == 0 ? "Rating cleared" : "Rating saved")) refresh.run();
        } catch (JSONException e) { app.notifyUser("Couldn’t save the rating."); }
    }

    private void ask() {
        Map<String, Double> scores = OutfitRanking.eligible(app.wardrobe, occasion, comfort, System.currentTimeMillis());
        List<Wardrobe.Piece> candidates = new ArrayList<>();
        for (Wardrobe.Piece piece : app.wardrobe.pieces) if (scores.containsKey(piece.id)) candidates.add(piece);
        candidates.sort(OutfitRanking.byScore(scores));
        Wardrobe.Piece fixed = app.wardrobe.owned(pin);
        if (!pin.isEmpty() && (fixed == null || !scores.containsKey(pin))) { show(0); return; }
        if (fixed != null) { candidates.remove(fixed); candidates.add(0, fixed); }
        if (candidates.isEmpty()) return;
        Map<String, String> tokens = new LinkedHashMap<>();
        JSONObject body;
        try {
            JSONArray inventory = new JSONArray();
            Map<String, Integer> perCategory = new java.util.HashMap<>();
            String pinToken = "";
            for (Wardrobe.Piece piece : candidates) {
                if (perCategory.merge(piece.category, 1, Integer::sum) > 12) continue;
                String token = Integer.toString(tokens.size() + 1);
                tokens.put(token, piece.id);
                if (piece.id.equals(pin)) pinToken = token;
                JSONObject details = StyleMemory.describe(piece).put("id", token).put("favorite", piece.favorite);
                if (!piece.details.description.isEmpty()) details.put("appearance", piece.details.description);
                if (!piece.details.material.isEmpty()) details.put("material", piece.details.material);
                inventory.put(details);
            }
            body = app.wardrobe.memory.context(app.wardrobe).put("wardrobe", inventory)
                .put("occasion", occasion).put("weather", comfort).put("pin", pinToken);
        } catch (JSONException exception) {
            error = "Couldn’t prepare wardrobe details. Try again.";
            show(0);
            return;
        }
        int pending = ++request;
        app.showSheet(SHEET, "Asking ChatGPT", 0, content -> {
            content.addView(ui.body("Using details from eligible wardrobe pieces."), ui.match());
            android.widget.ProgressBar bar = new android.widget.ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
            bar.setIndeterminate(true);
            ui.add(content, bar, 9);
            ui.add(content, app.components.secondary("Back to local outfits", "back", this::generate), 8);
        });
        app.stylist.ask(Stylist.Action.IDEAS, body, response -> {
            if (pending != request || app.isDestroyed() || !app.sheetIs(SHEET)) return;
            List<Suggestion> received = parse(response.optJSONArray("looks"), tokens);
            if (received.isEmpty()) error = "ChatGPT didn’t return an outfit from your wardrobe.";
            else { options = received; index = 0; error = ""; }
            show(0);
        }, message -> {
            if (pending != request || app.isDestroyed() || !app.sheetIs(SHEET)) return;
            error = message;
            show(0);
        });
    }

    private List<Suggestion> parse(JSONArray looks, Map<String, String> tokens) {
        List<Suggestion> usable = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (looks == null) return usable;
        for (int i = 0; i < Math.min(looks.length(), 5); i++) {
            JSONObject result = looks.optJSONObject(i);
            if (result == null) continue;
            JSONArray ids = result.optJSONArray("ids");
            if (ids == null || ids.length() == 0 || ids.length() > 4) continue;
            List<Wardrobe.Piece> pieces = new ArrayList<>();
            Set<String> kinds = new HashSet<>();
            boolean pinned = pin.isEmpty();
            for (int j = 0; j < ids.length(); j++) {
                Object value = ids.opt(j);
                String id = value instanceof String ? tokens.get((String) value) : null;
                Wardrobe.Piece piece = id == null ? null : app.wardrobe.owned(id);
                if (piece == null || !OutfitRanking.allowed(app.wardrobe.profile, piece) || !kinds.add(piece.category)) break;
                pieces.add(piece);
                pinned |= id.equals(pin);
            }
            if (pieces.size() != ids.length() || !pinned) continue;
            if (kinds.contains("One-pieces") && (kinds.contains("Tops") || kinds.contains("Bottoms"))) continue;
            if (!seen.add(StyleMemory.key(pieces, occasion))) continue;
            String title = Wardrobe.clean(result.optString("title"), 60);
            String note = Wardrobe.clean(result.optString("note"), 240);
            usable.add(new Suggestion(pieces, title.isEmpty() ? "ChatGPT outfit" : title, note));
        }
        usable.sort(Comparator.comparingInt(idea -> OutfitRanking.gaps(idea.pieces, comfort).size()));
        return usable;
    }
}
