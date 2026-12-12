package com.fittingroom.android;

import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

final class Studio {
    private final MainActivity app;
    private final Ui ui;
    private OutfitCanvas canvas;
    private LinearLayout tools;
    private View undo, redo, arrange, save;
    private boolean boardArrival;
    Draft board;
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

        ui.add(page, app.components.primary("Start a blank board", "plus", () -> request(null, false)), 14);
        ui.add(page, app.actionLine(QuickAction.OUTFIT_IDEAS), 8);
        ui.add(page, app.actionLine(QuickAction.FROM_PHOTO), 8);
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
        ui.equal(primary, app.components.primary("Pick pieces", "hanger", () -> picker(false)),
            app.components.secondary("Add clothes", "plus", () -> {
            if (remaining() == 0) app.notifyUser("The board is full. Remove or swap a piece.");
            else app.photoFlow.choose(PhotoFlow.Mode.BOARD);
        }), 8);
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

        if (!board.id.isEmpty()) {
            List<Wardrobe.Piece> pieces = boardPieces();
            if (!pieces.isEmpty()) {
                app.suggestions.ratingButtons(page, pieces, board.occasion, app::refresh);
                if (pieces.size() == board.slots.size() && pieces.stream().noneMatch(piece -> piece.sample)
                    && OutfitRanking.gaps(pieces, "Mild").isEmpty())
                    app.suggestions.wearButton(page, pieces, board.occasion, app::refresh);
            }
            ui.add(page, ui.button("Delete outfit", "trash", ui.white, ui.danger, false,
                () -> app.confirm("Delete this outfit?", "", "Delete outfit", this::delete)), 13);
        }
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

    private List<Wardrobe.Piece> boardPieces() {
        List<Wardrobe.Piece> pieces = new ArrayList<>();
        for (Wardrobe.Slot slot : board.slots) {
            Wardrobe.Piece piece = app.wardrobe.piece(slot.id);
            if (piece != null) pieces.add(piece);
        }
        return pieces;
    }

    private void autoArrange() {
        List<Wardrobe.Slot> next = Wardrobe.arrange(boardPieces());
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
        available.sort(java.util.Comparator.comparing((Wardrobe.Piece piece) -> old != null && !piece.category.equals(old.category))
            .thenComparing(piece -> !Wardrobe.clothing(piece)));
        app.showSheet("boardPicker", swap ? "Swap a piece" : "Add pieces", 0, content -> {
            if (available.isEmpty()) content.addView(app.components.empty("hanger", "No more pieces", "Add clothes to expand your wardrobe.",
                app.components.primary("Add clothes", "plus", () -> app.photoFlow.choose(PhotoFlow.Mode.BOARD))));
            else if (swap) app.screens.piecePicker(content, available, this::swap);
            else batchPicker(content, available);
        });
    }

    private void batchPicker(LinearLayout content, List<Wardrobe.Piece> available) {
        List<Wardrobe.Piece> selected = new ArrayList<>();
        LinearLayout action = ui.column();
        content.addView(action, ui.match());
        Runnable updateAction = () -> {
            action.removeAllViews();
            int count = selected.size();
            String label = count == 0 ? "Add pieces" : "Add " + count + (count == 1 ? " piece" : " pieces");
            View add = app.components.primary(label, "check", () -> {
                if (board == null || selected.size() > remaining() || selected.stream().anyMatch(piece -> index(piece.id) >= 0)) return;
                board.selected = selected.get(selected.size() - 1).id;
                addCaptured(selected);
            });
            ui.enable(add, count > 0);
            action.addView(add, ui.match());
        };
        updateAction.run();
        LinearLayout picker = ui.column();
        ui.add(content, picker, 9);
        app.screens.searchablePieces(picker, available, piece -> {
            LinearLayout holder = ui.column();
            fillPickCard(holder, piece, selected, updateAction);
            return holder;
        });
    }

    private void fillPickCard(LinearLayout holder, Wardrobe.Piece piece, List<Wardrobe.Piece> selected, Runnable updateAction) {
        holder.removeAllViews();
        holder.addView(app.components.product(piece, selected.contains(piece), app.photoHeight(), () -> {
            if (!selected.remove(piece)) {
                if (selected.size() >= remaining()) {
                    app.notifyUser("The board is full. Deselect a piece first.");
                    return;
                }
                selected.add(piece);
            }
            fillPickCard(holder, piece, selected, updateAction);
            updateAction.run();
        }), ui.match());
    }

    private void swap(Wardrobe.Piece piece) {
        if (index(piece.id) >= 0) return;
        int selected = index(board.selected);
        if (selected < 0) return;
        Wardrobe.Piece previous = app.wardrobe.piece(board.selected);
        if (previous != null && !previous.sample) {
            try {
                app.wardrobe.memory.swap(previous, piece);
                if (!app.saveState("")) return;
            } catch (JSONException error) {
                app.notifyUser("Couldn’t save the swap.");
                return;
            }
        }
        List<Wardrobe.Slot> next = new ArrayList<>(board.slots);
        next.set(selected, next.get(selected).withId(piece.id));
        board.selected = piece.id;
        commit(next, true);
        app.closeSheet();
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

    private List<Wardrobe.Slot> withAdded(List<Wardrobe.Piece> added) {
        List<Wardrobe.Piece> all = boardPieces();
        boolean arranged = same(board.slots, Wardrobe.arrange(all));
        all.addAll(added);
        List<Wardrobe.Slot> layout = Wardrobe.arrange(all);
        if (arranged) return layout;

        List<Wardrobe.Slot> result = new ArrayList<>(board.slots);
        for (Wardrobe.Slot slot : layout) {
            if (index(slot.id) >= 0) continue;
            boolean occupied = result.stream().anyMatch(item -> Math.abs(item.x - slot.x) < 7 && Math.abs(item.y - slot.y) < 7);
            result.add(occupied ? slot.move(slot.x + (slot.x > 50 ? -11 : 11), slot.y + (slot.y > 50 ? -11 : 11)) : slot);
        }
        return result;
    }

    void addCaptured(List<Wardrobe.Piece> pieces) {
        if (board == null || pieces.size() > remaining()) return;
        commit(withAdded(pieces), true);
        app.closeSheet();
    }

    void fromPhoto(List<Wardrobe.Piece> pieces) {
        String occasion = app.wardrobe.profile.occasion();
        request(new Wardrobe.Outfit("", "", occasion, Wardrobe.arrange(pieces)), false);
    }

    void openIdeas(String pin) {
        app.suggestions.open(false, pin, board == null ? app.wardrobe.profile.occasion() : board.occasion);
    }
}
