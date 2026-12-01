package com.fittingroom.android;

import android.os.Bundle;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.List;

final class Studio {
    private final MainActivity app;
    private final Ui ui;
    private OutfitCanvas canvas;
    private LinearLayout tools;
    private View undo, redo, arrange, save;
    private boolean boardArrival;
    Draft board;
    private String ideaOccasion = "Everyday", pin = "";
    private boolean cool = true;
    private int ideaIndex, ideaRequest;
    private final List<Idea> suggestions = new ArrayList<>();

    private static final class Idea {
        final String title, note;
        final List<Wardrobe.Piece> pieces;

        Idea(String title, String note, List<Wardrobe.Piece> pieces) {
            this.title = title;
            this.note = note;
            this.pieces = pieces;
        }
    }

    Studio(MainActivity app) { this.app = app; ui = app.ui; }

    static final class Draft {
        String id = "", name = "", occasion = "Everyday", selected = "";
        boolean dirty;
        List<Wardrobe.Slot> slots = new ArrayList<>();
        final Deque<List<Wardrobe.Slot>> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();

        Draft() {}

        Draft(Bundle state) throws JSONException {
            id = state.getString("id", "");
            name = state.getString("name", "");
            occasion = state.getString("occasion", "Everyday");
            selected = state.getString("selected", "");
            dirty = state.getBoolean("dirty");
            slots = readSlots(new JSONArray(state.getString("slots", "[]")));
            readHistory(undo, state.getString("undo", "[]"));
            readHistory(redo, state.getString("redo", "[]"));
        }

        Bundle snapshot() throws JSONException {
            Bundle state = new Bundle();
            state.putString("id", id);
            state.putString("name", name);
            state.putString("occasion", occasion);
            state.putString("selected", selected);
            state.putBoolean("dirty", dirty);
            state.putString("slots", writeSlots(slots).toString());
            state.putString("undo", writeHistory(undo).toString());
            state.putString("redo", writeHistory(redo).toString());
            return state;
        }

        private static JSONArray writeSlots(List<Wardrobe.Slot> slots) throws JSONException {
            JSONArray encoded = new JSONArray();
            for (Wardrobe.Slot slot : slots) encoded.put(slot.json());
            return encoded;
        }

        private static List<Wardrobe.Slot> readSlots(JSONArray slots) throws JSONException {
            List<Wardrobe.Slot> decoded = new ArrayList<>();
            for (int i = 0; i < slots.length() && i < BoardRules.PIECE_LIMIT; i++) decoded.add(new Wardrobe.Slot(slots.getJSONObject(i)));
            return decoded;
        }

        private static JSONArray writeHistory(Deque<List<Wardrobe.Slot>> history) throws JSONException {
            JSONArray encoded = new JSONArray();
            for (List<Wardrobe.Slot> slots : history) encoded.put(writeSlots(slots));
            return encoded;
        }

        private static void readHistory(Deque<List<Wardrobe.Slot>> history, String encoded) throws JSONException {
            JSONArray states = new JSONArray(encoded);
            for (int i = 0; i < states.length() && i < BoardRules.HISTORY_LIMIT; i++) history.addLast(readSlots(states.getJSONArray(i)));
        }
    }

    void save(Bundle state) {
        if (board == null) return;
        try { state.putBundle("studioDraft", board.snapshot()); }
        catch (JSONException ignored) {}
    }

    void restore(Bundle state) {
        Bundle draft = state.getBundle("studioDraft");
        if (draft != null) try { board = new Draft(draft); }
        catch (JSONException ignored) {}
    }

    void render(LinearLayout page) {
        if (board != null) { drawBoard(page); return; }
        page.addView(app.components.pageTitle("Studio", null));

        ui.add(page, app.components.primary("Make an outfit from a photo", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.OUTFIT)), 14);
        ui.add(page, app.actionLine(QuickAction.OUTFIT_IDEAS), 8);
        ui.add(page, app.components.actionLine("Pick wardrobe pieces", "hanger", () -> {
            request(null, false);
            if (board != null && !board.dirty) picker(false);
        }), 8);
        ui.add(page, app.actionLine(QuickAction.CHECK_OUTFIT), 8);
        if (!app.wardrobe.outfits.isEmpty())
            ui.add(page, app.components.actionLine("Saved outfits", "heart", app.screens::showOutfits), 14);
    }

    void request(Wardrobe.Outfit outfit, boolean stored) {
        if (board != null && stored && outfit != null && outfit.id.equals(board.id)) { app.navigate(Destination.STUDIO); return; }
        if (board != null && board.dirty) {
            app.confirm("Replace the current outfit?", "Your board has unsaved changes.", "Replace board", () -> open(outfit, stored));
        } else open(outfit, stored);
    }

    private void open(Wardrobe.Outfit outfit, boolean stored) {
        board = new Draft();
        board.occasion = app.wardrobe.profile.occasion();
        if (outfit != null) {
            board.id = stored ? outfit.id : "";
            board.name = outfit.name;
            board.occasion = outfit.occasion;
            board.slots.addAll(outfit.layout.subList(0, Math.min(BoardRules.PIECE_LIMIT, outfit.layout.size())));
            board.dirty = !stored;
        }
        boardArrival = true;
        app.navigate(Destination.STUDIO);
    }

    void closeBoard() {
        if (board == null) return;
        if (board.dirty) app.confirm("Discard unsaved changes?", "", "Discard changes", this::discard);
        else discard();
    }

    private void discard() {
        board = null;
        app.navigate(Destination.STUDIO);
    }

    private void drawBoard(LinearLayout page) {
        page.addView(app.components.pageTitle("Outfit board", ui.iconButton("Close outfit board", "close", ui.white, ui.olive, this::closeBoard)));
        LinearLayout routine = ui.row();
        undo = ui.iconButton("Undo", "undo", ui.white, ui.ink, () -> history(false));
        redo = ui.iconButton("Redo", "redo", ui.white, ui.ink, () -> history(true));
        arrange = app.components.secondary("Arrange", "grid", this::autoArrange);
        save = app.components.primary("Save", "check", this::saveOutfit);
        routine.addView(undo, margin());
        routine.addView(redo, margin());
        LinearLayout.LayoutParams stretch = new LinearLayout.LayoutParams(0,-2,1);
        stretch.setMarginEnd(ui.dp(7));
        routine.addView(arrange, stretch);
        routine.addView(save, ui.wrap());
        ui.add(page, routine, 12);

        canvas = new OutfitCanvas(ui, app.photos, app.wardrobe::piece, true, this::select, this::move);
        int width = app.getResources().getConfiguration().screenWidthDp;
        page.addView(canvas, boardSize(Math.min(432, Math.max(235, (width - 40) * 92 / 100))));
        canvas.show(board.slots, board.selected, boardArrival);
        boardArrival = false;

        LinearLayout primary = ui.row();
        ui.equal(primary, app.components.primary("Add from photo", "camera", () -> {
            if (remaining() == 0) app.notifyUser("The board is full. Remove or swap a piece.");
            else app.photoFlow.choose(PhotoFlow.Mode.BOARD);
        }), app.components.secondary("Pick pieces", "hanger", () -> picker(false)), 8);
        ui.add(page, primary, 10);
        tools = ui.column();
        ui.add(page, tools, 8);
        buttons();
        selectedTools(false);

        ui.add(page, ui.text("Outfit name", 13, 680, ui.ink), 12);
        EditText name = ui.input("Untitled outfit", board.name, BoardRules.OUTFIT_NAME_LIMIT);
        app.components.watch(name, value -> { board.name = value; board.dirty = true; });
        ui.add(page, name, 7);
        ui.add(page, ui.text("Occasion", 13, 680, ui.ink), 13);
        ui.add(page, app.components.choice(board.occasion, Wardrobe.OCCASIONS, value -> {
            if (!board.occasion.equals(value)) { board.occasion = value; board.dirty = true; app.refresh(); }
        }), 7);

        if (!board.id.isEmpty()) ui.add(page, ui.button("Delete outfit", "trash", ui.white, ui.danger, false,
            () -> app.confirm("Delete this outfit?", "", "Delete outfit", this::delete)), 13);
    }

    private LinearLayout.LayoutParams boardSize(int height) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, ui.dp(height));
        p.topMargin = ui.dp(10);
        return p;
    }

    private LinearLayout.LayoutParams margin() {
        LinearLayout.LayoutParams p = ui.wrap();
        p.setMarginEnd(ui.dp(7));
        return p;
    }

    private void select(String id) {
        if (board.selected.equals(id)) return;
        board.selected = id;
        canvas.select(id);
        selectedTools(true);
    }

    private void selectedTools(boolean motion) {
        tools.removeAllViews();
        if (board.selected.isEmpty()) {
            if (!board.slots.isEmpty()) tools.addView(ui.body("Drag to move. Pinch to resize."));
            return;
        }
        LinearLayout resize = ui.row();
        Wardrobe.Piece piece = app.wardrobe.piece(board.selected);
        resize.addView(ui.text(piece == null ? "Selected piece" : piece.name, 13, 690, ui.ink),
            new LinearLayout.LayoutParams(0,-2,1));
        resize.addView(ui.iconButton("Make smaller", "minus", ui.white, ui.ink, () -> resize(.9f)), margin());
        resize.addView(ui.iconButton("Make larger", "plus", ui.white, ui.ink, () -> resize(1.1f)));
        tools.addView(resize, ui.match());
        LinearLayout edits = ui.row();
        for (View button : Arrays.asList(
            ui.iconButton("Move layer backward", "down", ui.white, ui.ink, () -> layer(-1)),
            ui.iconButton("Move layer forward", "up", ui.white, ui.ink, () -> layer(1)),
            app.components.secondary("Swap", "swap", () -> picker(true)),
            ui.iconButton("Remove piece from board", "trash", ui.white, ui.danger, this::removeSelected))) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,-2,1);
            p.setMarginEnd(ui.dp(5));
            edits.addView(button, p);
        }
        ui.add(tools, edits, 6);
        if (motion) Motion.enter(tools, 0, ui.dp(12), .98f, 310, 0);
    }

    private void buttons() {
        ui.enable(undo, !board.undo.isEmpty());
        ui.enable(redo, !board.redo.isEmpty());
        ui.enable(arrange, !board.slots.isEmpty());
        ui.enable(save, !board.slots.isEmpty());
    }

    private void commit(List<Wardrobe.Slot> next, boolean animated) {
        if (same(board.slots, next)) return;
        board.undo.addLast(board.slots);
        if (board.undo.size() > BoardRules.HISTORY_LIMIT) board.undo.removeFirst();
        board.redo.clear();
        replaceLayout(next, animated);
    }

    private void replaceLayout(List<Wardrobe.Slot> next, boolean animated) {
        board.slots = next;
        board.dirty = true;
        canvas.show(board.slots, board.selected, animated);
        buttons();
        selectedTools(false);
    }

    private void history(boolean forward) {
        Deque<List<Wardrobe.Slot>> from = forward ? board.redo : board.undo;
        Deque<List<Wardrobe.Slot>> to = forward ? board.undo : board.redo;
        if (from.isEmpty()) return;
        to.addLast(board.slots);
        board.selected = "";
        replaceLayout(from.removeLast(), true);
    }

    private void autoArrange() {
        List<Wardrobe.Piece> pieces = new ArrayList<>();
        for (Wardrobe.Slot slot : board.slots) {
            Wardrobe.Piece piece = app.wardrobe.piece(slot.id);
            if (piece != null) pieces.add(piece);
        }
        List<Wardrobe.Slot> next = Wardrobe.arrange(pieces);
        if (same(board.slots, next)) canvas.show(next, board.selected, true);
        else commit(next, true);
        canvas.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    private void picker(boolean swap) {
        if (board == null) return;
        if (!swap && board.slots.size() >= BoardRules.PIECE_LIMIT) {
            app.notifyUser("The board is full. Remove or swap a piece.");
            return;
        }
        int selected = index(board.selected);
        Wardrobe.Piece old = swap && selected >= 0 ? app.wardrobe.piece(board.selected) : null;
        List<Wardrobe.Piece> available = new ArrayList<>();
        for (Wardrobe.Piece piece : app.wardrobe.pieces) if (!piece.sample && index(piece.id) < 0) available.add(piece);
        if (old != null) available.sort((a,b) -> Boolean.compare(b.category.equals(old.category), a.category.equals(old.category)));
        app.showSheet("boardPicker", swap ? "Swap a piece" : "Add pieces", 0, content -> {
            if (available.isEmpty()) content.addView(app.components.empty("hanger", "No more pieces", "Add clothes to expand your wardrobe.",
                app.components.primary("Add from photo", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.BOARD))));
            else app.components.grid(content, available, app.columns(), item -> app.components.product(item, false, 94, () -> pick(item, swap)), true);
        });
    }

    private void pick(Wardrobe.Piece piece, boolean swap) {
        if (index(piece.id) >= 0) return;
        List<Wardrobe.Slot> next = new ArrayList<>(board.slots);
        if (swap) {
            int selected = index(board.selected);
            if (selected < 0) return;
            next.set(selected, next.get(selected).withId(piece.id));
        } else {
            if (next.size() >= BoardRules.PIECE_LIMIT) return;
            next.add(next.isEmpty() ? Wardrobe.first(piece) : Wardrobe.additional(piece, 0));
        }
        board.selected = piece.id;
        commit(next, true);
        if (swap || next.size() == BoardRules.PIECE_LIMIT) app.closeSheet();
        else { app.notifyUser("Piece added to board"); picker(false); }
    }

    private void move(Wardrobe.Slot position) {
        int i = index(position.id);
        if (i < 0) return;
        List<Wardrobe.Slot> next = new ArrayList<>(board.slots);
        next.set(i, position);
        if (same(board.slots, next)) canvas.show(board.slots, board.selected, true);
        else commit(next, false);
    }

    private void resize(float amount) {
        int i = index(board.selected);
        if (i < 0) return;
        List<Wardrobe.Slot> next = new ArrayList<>(board.slots);
        Wardrobe.Slot slot = next.get(i);
        next.set(i, slot.scale(amount, slot.x, slot.y));
        commit(next, true);
    }

    private void layer(int direction) {
        int i = index(board.selected);
        if (i < 0) return;
        int target = i + direction;
        if (target < 0 || target >= board.slots.size()) { Motion.pop(tools); return; }
        List<Wardrobe.Slot> next = new ArrayList<>(board.slots);
        Collections.swap(next, i, target);
        commit(next, true);
    }

    private void removeSelected() {
        List<Wardrobe.Slot> next = new ArrayList<>(board.slots);
        next.removeIf(slot -> slot.id.equals(board.selected));
        board.selected = "";
        commit(next, true);
    }

    void removeEverywhere(String id) {
        if (board == null) return;
        boolean changed = board.slots.removeIf(slot -> slot.id.equals(id));
        board.undo.clear();
        board.redo.clear();
        if (board.selected.equals(id)) board.selected = "";
        if (changed) board.dirty = true;
    }

    private int index(String id) {
        for (int i = 0; i < board.slots.size(); i++) if (board.slots.get(i).id.equals(id)) return i;
        return -1;
    }

    private static boolean same(List<Wardrobe.Slot> a, List<Wardrobe.Slot> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            Wardrobe.Slot x = a.get(i), y = b.get(i);
            if (!x.id.equals(y.id) || quantized(x.x) != quantized(y.x) || quantized(x.y) != quantized(y.y) ||
                quantized(x.w) != quantized(y.w) || quantized(x.h) != quantized(y.h)) return false;
        }
        return true;
    }

    private static int quantized(float value) {
        return Math.round(value * BoardRules.HISTORY_PRECISION);
    }

    private void saveOutfit() {
        if (board.slots.isEmpty()) return;
        String id = board.id.isEmpty() ? Wardrobe.id() : board.id;
        String name = Wardrobe.clean(board.name, BoardRules.OUTFIT_NAME_LIMIT);
        if (name.isEmpty()) name = "Untitled outfit";
        app.wardrobe.put(new Wardrobe.Outfit(id, name, board.occasion, board.slots));
        if (!app.saveState("Outfit saved")) return;
        board.id = id;
        board.name = name;
        board.dirty = false;
        save.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        app.hideKeyboard();
        app.refresh();
    }

    private void delete() {
        app.wardrobe.outfits.removeIf(outfit -> outfit.id.equals(board.id));
        if (!app.saveState("Outfit deleted")) return;
        board = null;
        app.screens.showOutfits();
    }

    int remaining() { return board == null ? 0 : BoardRules.PIECE_LIMIT - board.slots.size(); }

    void addCaptured(List<Wardrobe.Piece> pieces) {
        if (board == null || pieces.size() > remaining()) return;
        if (board.slots.isEmpty()) commit(Wardrobe.arrange(pieces), true);
        else {
            List<Wardrobe.Slot> next = new ArrayList<>(board.slots);
            for (int i = 0; i < pieces.size(); i++) {
                int offset = 4 * (i % 3);
                next.add(Wardrobe.additional(pieces.get(i), offset));
            }
            commit(next, true);
        }
        app.closeSheet();
    }

    void fromPhoto(List<Wardrobe.Piece> pieces) {
        String occasion = app.wardrobe.profile.occasion();
        request(new Wardrobe.Outfit("", "", occasion, Wardrobe.arrange(pieces)), false);
    }

    void openIdeas(String fromPiece) {
        pin = fromPiece;
        ideaOccasion = board == null ? app.wardrobe.profile.occasion() : board.occasion;
        cool = true;
        configureIdeas("");
    }

    private void configureIdeas(String error) {
        ideaRequest++;
        suggestions.clear();
        ideaIndex = 0;
        app.showSheet("ideas", "Outfit ideas", 0, content -> {
            List<Wardrobe.Piece> available = app.wardrobe.forStyling(pin);
            if (available.isEmpty()) {
                content.addView(app.components.empty("hanger", "No pieces to style", "Add clothes to start building looks.",
                    app.components.primary("Add clothes", "camera", () -> app.photoFlow.choose(PhotoFlow.Mode.CLOSET))));
                return;
            }
            Wardrobe.Piece pinned = app.wardrobe.piece(pin);
            if (pinned != null) ui.add(content, ui.body("Style " + pinned.name), 5);
            if (!app.stylist.paired()) {
                ui.add(content, ui.body("Connect ChatGPT from your computer to generate outfits."), 8);
                return;
            }
            LinearLayout settings = ui.row();
            ui.equal(settings, app.components.choice(ideaOccasion, Wardrobe.OCCASIONS, value -> { ideaOccasion = value; configureIdeas(""); }),
                app.components.choice(cool ? "Cool weather" : "Warm weather", Arrays.asList("Cool weather", "Warm weather"),
                    value -> { cool = value.equals("Cool weather"); configureIdeas(""); }), 8);
            ui.add(content, settings, 9);
            if (!error.isEmpty()) ui.add(content, ui.body(error), 9);
            ui.add(content, app.components.primary(error.isEmpty() ? "Generate outfits" : "Try again", "spark", () -> generate(available)), 10);
        });
    }

    private void generate(List<Wardrobe.Piece> available) {
        Map<String,Wardrobe.Piece> ids = new HashMap<>();
        JSONObject request;
        try {
            JSONArray inventory = new JSONArray();
            available.sort(java.util.Comparator.comparing(piece -> !piece.favorite));
            Wardrobe.Piece pinned = app.wardrobe.piece(pin);
            List<Wardrobe.Piece> candidates = new ArrayList<>();
            if (pinned != null) candidates.add(pinned);
            for (Wardrobe.Piece piece : available) if (!piece.id.equals(pin) && candidates.size() < 180) candidates.add(piece);
            String pinToken = "";
            for (Wardrobe.Piece piece : candidates) {
                String token = Integer.toString(ids.size() + 1);
                ids.put(token, piece);
                if (piece.id.equals(pin)) pinToken = token;
                inventory.put(StyleMemory.describe(piece).put("id", token).put("favorite", piece.favorite));
            }
            request = app.wardrobe.memory.context(app.wardrobe).put("wardrobe", inventory)
                .put("occasion", ideaOccasion).put("weather", cool ? "cool" : "warm").put("pin", pinToken);
        } catch (JSONException error) {
            configureIdeas("Couldn’t read the wardrobe. Try again.");
            return;
        }
        int requestId = ++ideaRequest;
        app.showSheet("ideas", "Creating outfits", 0, content -> {
            content.addView(ui.body("ChatGPT is styling your wardrobe."));
            android.widget.ProgressBar bar = new android.widget.ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
            bar.setIndeterminate(true);
            ui.add(content, bar, 8);
        });
        app.stylist.ask(Stylist.Action.IDEAS, request, response -> {
            if (app.isDestroyed() || requestId != ideaRequest || !app.sheetIs("ideas")) return;
            JSONArray looks = response.optJSONArray("looks");
            Set<Set<String>> seen = new HashSet<>();
            suggestions.clear();
            if (looks != null) for (int index = 0; index < Math.min(5, looks.length()); index++) {
                JSONObject look = looks.optJSONObject(index);
                if (look == null || look.optJSONArray("ids") == null) continue;
                JSONArray keys = look.optJSONArray("ids");
                if (keys.length() == 0 || keys.length() > BoardRules.PIECE_LIMIT) continue;
                ArrayList<Wardrobe.Piece> pieces = new ArrayList<>();
                Set<String> used = new HashSet<>();
                for (int k = 0; k < keys.length(); k++) {
                    Wardrobe.Piece piece = ids.get(keys.optString(k));
                    if (piece != null && used.add(piece.id)) pieces.add(piece);
                }
                if (pieces.size() != keys.length() || (!pin.isEmpty() && !used.contains(pin)) || !seen.add(used)) continue;
                String title = Wardrobe.clean(look.optString("title"), 60);
                String note = Wardrobe.clean(look.optString("note"), 330);
                if (!title.isEmpty() && !note.isEmpty()) suggestions.add(new Idea(title, note, pieces));
            }
            if (suggestions.isEmpty()) configureIdeas("ChatGPT didn’t return a usable outfit. Try again.");
            else ideas(1);
        }, error -> {
            if (!app.isDestroyed() && requestId == ideaRequest && app.sheetIs("ideas")) configureIdeas(error);
        });
    }

    private void ideas(int direction) {
        if (ideaIndex < 0 || ideaIndex >= suggestions.size()) return;
        Idea idea = suggestions.get(ideaIndex);
        app.showSheet("ideas", idea.title, direction, content -> {
            OutfitCanvas preview = app.collage(idea.pieces, true);
            ui.add(content, preview, 4);
            preview.getLayoutParams().height = ui.dp(199);
            if (suggestions.size() > 1) preview.setOnTouchListener(new SwipeAction(preview,
                () -> { if (ideaIndex > 0) { ideaIndex--; ideas(-1); } },
                () -> { if (ideaIndex + 1 < suggestions.size()) { ideaIndex++; ideas(1); } }));
            ui.add(content, ui.body(idea.note), 8);
            if (suggestions.size() > 1) {
                LinearLayout controls = ui.row();
                View previous = ui.iconButton("Previous idea", "back", ui.white, ui.ink, () -> { ideaIndex--; ideas(-1); });
                ui.enable(previous, ideaIndex > 0);
                controls.addView(previous);
                TextView count = ui.text((ideaIndex + 1) + " of " + suggestions.size(), 12, 670, ui.muted);
                count.setGravity(Gravity.CENTER);
                controls.addView(count, new LinearLayout.LayoutParams(0,-2,1));
                View next = ui.iconButton("Next idea", "next", ui.white, ui.ink, () -> { ideaIndex++; ideas(1); });
                ui.enable(next, ideaIndex + 1 < suggestions.size());
                controls.addView(next);
                ui.add(content, controls, 7);
            }
            ui.add(content, app.components.primary("Use this outfit", "arrow", () ->
                request(new Wardrobe.Outfit("", idea.title, ideaOccasion, Wardrobe.arrange(idea.pieces)), false)), 8);
            int vote = app.wardrobe.memory.vote(idea.pieces, ideaOccasion);
            LinearLayout reactions = ui.row();
            View like = vote == 1 ? app.components.primary("Liked", "heartFill", () -> vote(idea, 0)) :
                app.components.secondary("Like", "heart", () -> vote(idea, 1));
            View dislike = vote == -1 ? app.components.primary("Less like this", "check", () -> vote(idea, 0)) :
                app.components.secondary("Less like this", null, () -> vote(idea, -1));
            ui.equal(reactions, like, dislike, 8);
            ui.add(content, reactions, 8);
            ui.add(content, app.components.secondary("Change occasion or weather", null, () -> configureIdeas("")), 8);
        });
    }

    private void vote(Idea idea, int rating) {
        try {
            app.wardrobe.memory.vote(idea.pieces, ideaOccasion, rating);
            if (app.saveState("")) ideas(0);
        } catch (JSONException error) { app.notifyUser("Couldn’t save feedback. Try again."); }
    }
}
