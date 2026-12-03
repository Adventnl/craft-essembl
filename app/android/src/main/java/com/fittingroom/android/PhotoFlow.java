package com.fittingroom.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class PhotoFlow {
    enum Mode {
        CLOSET("closet"), CHECK("check"), OUTFIT("outfit"), BOARD("board");

        private final String savedValue;

        Mode(String savedValue) { this.savedValue = savedValue; }

        static Mode restore(String value) {
            for (Mode mode : values()) if (mode.savedValue.equals(value)) return mode;
            return CLOSET;
        }
    }

    private static final int CAMERA = 81, PICKER = 82, MAX_PHOTOS = 8;
    private static final String FLOW = "photoFlow";
    static final List<String> COLORS = Arrays.asList("White", "Ivory", "Black", "Navy", "Blue", "Green",
        "Olive", "Brown", "Tan", "Beige", "Burgundy", "Red", "Pink", "Orange", "Yellow", "Purple", "Gray");
    private static final String[] HEX = {"#FFFFFF", "#E9DFCC", "#212124", "#26364E", "#456EB2", "#467453",
        "#646A39", "#734C3A", "#A17553", "#C4AD8C", "#77334D", "#BE4048", "#D889A3", "#D77743", "#DABA54",
        "#765697", "#888A8D"};

    private final MainActivity app;
    private final Ui ui;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayList<String> files = new ArrayList<>();
    private final ArrayList<Detection> pieces = new ArrayList<>();
    private Mode purpose = Mode.CLOSET;
    private boolean waiting, savedForRotation, active;
    private int generation, processed, unread;
    private Wardrobe.Check check;
    private boolean checkSaved;
    private String newCategory = "Tops";

    private static final class Detection {
        Garments.Type type;
        String color, hex, file;
        boolean include = true;

        Detection(Garments.Type type, String color, String hex, String file) {
            this.type = type;
            this.color = color;
            this.hex = hex;
            this.file = file;
        }

        Wardrobe.Piece piece(String id) {
            return new Wardrobe.Piece(id, type.name, type.category, color, "Everyday",
                "", type.asset(hex), file, java.util.Collections.emptyList(), false, false);
        }

        Bundle bundle() {
            Bundle bundle = new Bundle();
            bundle.putString("type", type.id);
            bundle.putString("color", color);
            bundle.putString("hex", hex);
            bundle.putString("file", file);
            bundle.putBoolean("include", include);
            return bundle;
        }
    }

    PhotoFlow(MainActivity app) { this.app = app; ui = app.ui; }

    void save(Bundle state) {
        if (!waiting && !app.sheetIs(FLOW)) return;
        savedForRotation = true;
        state.putBoolean("photoActive", true);
        state.putBoolean("photoWaiting", waiting);
        state.putString("photoPurpose", purpose.savedValue);
        state.putString("newCategory", newCategory);
        state.putStringArrayList("photoFiles", new ArrayList<>(files));
        state.putInt("photoProcessed", processed);
        state.putInt("photoUnread", unread);
        ArrayList<Bundle> results = new ArrayList<>();
        for (Detection piece : pieces) results.add(piece.bundle());
        state.putParcelableArrayList("photoPieces", results);
        if (check != null) {
            state.putBoolean("photoCheckSaved", checkSaved);
            state.putString("photoCheckId", check.id);
            state.putString("photoCheckFile", check.photo);
            state.putString("photoCheckColor", check.color);
            state.putString("photoCheckNote", check.note);
        }
    }

    void restore(Bundle state) {
        if (!state.getBoolean("photoActive")) return;
        purpose = Mode.restore(state.getString("photoPurpose"));
        newCategory = state.getString("newCategory", "Tops");
        waiting = state.getBoolean("photoWaiting");
        active = true;
        ArrayList<String> restored = state.getStringArrayList("photoFiles");
        if (restored != null) files.addAll(restored);
        processed = state.getInt("photoProcessed");
        unread = state.getInt("photoUnread");
        ArrayList<Bundle> results = state.getParcelableArrayList("photoPieces");
        if (results != null) for (Bundle result : results) {
            Garments.Type type = app.garments.find(result.getString("type"));
            if (type == null) continue;
            Detection piece = new Detection(type, result.getString("color"), result.getString("hex"), result.getString("file"));
            piece.include = result.getBoolean("include");
            pieces.add(piece);
        }
        String checkId = state.getString("photoCheckId");
        if (checkId != null) showCheck(new Wardrobe.Check(checkId, "Outfit check", state.getString("photoCheckFile"),
            state.getString("photoCheckColor"), state.getString("photoCheckNote")), state.getBoolean("photoCheckSaved"));
        else if (files.isEmpty()) showChoice();
        else if (processed < files.size()) photoReady("");
        else review();
    }

    void destroy() {
        generation++;
        worker.shutdown();
        if (!savedForRotation || app.isFinishing()) reset();
    }

    void dismiss(String key) {
        if (key.equals(FLOW)) reset();
    }

    private void reset() {
        generation++;
        active = false;
        for (String file : files) if (!app.wardrobe.usesPhoto(file)) app.photos.delete(file);
        files.clear();
        pieces.clear();
        processed = 0;
        unread = 0;
        check = null;
    }

    void choose(Mode mode) { choose(mode, "Tops"); }

    void choose(Mode mode, String category) {
        if (waiting) return;
        reset();
        purpose = mode;
        newCategory = category;
        active = true;
        showChoice();
    }

    private void showChoice() {
        String title = purpose == Mode.CHECK ? "Check your outfit" :
            purpose == Mode.CLOSET || purpose == Mode.BOARD ? "Add clothes" : "Make an outfit from a photo";
        app.showSheet(FLOW, title, 0, content -> {
            content.addView(app.components.primary("Take a photo", "camera", this::camera));
            ui.add(content, app.components.secondary(purpose == Mode.CLOSET ? "Choose photos" : "Choose a photo", "photo", this::library), 8);
            if (purpose == Mode.CLOSET || purpose == Mode.BOARD)
                ui.add(content, app.components.secondary("Enter manually", "plus", () -> enter("", this::showChoice, this::finishAdding)), 8);
            if (purpose == Mode.CHECK) ui.add(content, app.components.secondary("ChatGPT connection", "spark",
                () -> app.connectionHelp(FLOW, this::showChoice)), 8);
        });
    }

    private void camera() {
        if (waiting) return;
        CaptureProvider.file(app).delete();
        Intent capture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        capture.putExtra(MediaStore.EXTRA_OUTPUT, CaptureProvider.URI);
        capture.setClipData(ClipData.newRawUri("Photo", CaptureProvider.URI));
        capture.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            app.startActivityForResult(capture, CAMERA);
            waiting = true;
        } catch (ActivityNotFoundException | SecurityException error) {
            app.notifyUser("Camera unavailable. Choose a photo instead.");
        }
    }

    private void library() {
        if (waiting) return;
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                Intent pick = new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
                if (purpose == Mode.CLOSET) pick.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX,
                    Math.min(MAX_PHOTOS, MediaStore.getPickImagesMaxLimit()));
                app.startActivityForResult(pick, PICKER);
            } else openDocument();
            waiting = true;
        } catch (ActivityNotFoundException error) {
            try { openDocument(); waiting = true; }
            catch (ActivityNotFoundException unavailable) { app.notifyUser("Photo picker unavailable."); }
        }
    }

    private void openDocument() {
        app.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, purpose == Mode.CLOSET), PICKER);
    }

    void result(int request, int result, Intent data) {
        if (request != CAMERA && request != PICKER) return;
        waiting = false;
        boolean camera = request == CAMERA;
        if (result != Activity.RESULT_OK) {
            if (camera) CaptureProvider.file(app).delete();
            return;
        }
        if (!active) {
            if (camera) CaptureProvider.file(app).delete();
            return;
        }
        List<Uri> uris = new ArrayList<>();
        if (camera) uris.add(CaptureProvider.URI);
        else if (data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                int limit = purpose == Mode.CLOSET ? MAX_PHOTOS : 1;
                for (int index = 0; index < Math.min(limit, clip.getItemCount()); index++) {
                    Uri uri = clip.getItemAt(index).getUri();
                    if (uri != null) uris.add(uri);
                }
            }
            if (uris.isEmpty() && data.getData() != null) uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            app.notifyUser("Choose a photo and try again.");
            return;
        }
        int requestId = ++generation;
        progress("Opening photos", "");
        worker.execute(() -> {
            List<String> decoded = new ArrayList<>();
            for (Uri uri : uris) {
                try { decoded.add(app.photos.read(uri, camera)); }
                catch (IOException | RuntimeException ignored) {}
            }
            if (camera) CaptureProvider.file(app).delete();
            app.runOnUiThread(() -> {
                if (!current(requestId)) {
                    for (String file : decoded) app.photos.delete(file);
                    return;
                }
                files.addAll(decoded);
                unread = uris.size() - decoded.size();
                if (decoded.isEmpty()) {
                    showChoice();
                    app.notifyUser("Couldn’t open those photos. Choose another.");
                } else photoReady("");
            });
        });
    }

    private boolean current(int requestId) {
        return active && !app.isDestroyed() && requestId == generation && app.sheetIs(FLOW);
    }

    private void progress(String title, String detail) {
        app.showSheet(FLOW, title, 0, content -> {
            if (!detail.isEmpty()) content.addView(ui.body(detail));
            ProgressBar bar = new ProgressBar(app, null, android.R.attr.progressBarStyleHorizontal);
            bar.setIndeterminate(true);
            ui.add(content, bar, 8);
        });
    }

    private void photoReady(String error) {
        if (processed >= files.size()) { review(); return; }
        String file = files.get(processed);
        app.showSheet(FLOW, purpose == Mode.CHECK ? "Check outfit" : "Add from photo", 0, content -> {
            content.addView(app.components.image("", file, 200, false), ui.match());
            if (!error.isEmpty()) ui.add(content, ui.body(error), 9);
            if (purpose != Mode.CHECK) ui.add(content, app.components.primary("Enter details", "plus", () ->
                enter(file, () -> photoReady(error), added -> {
                    processed++;
                    if (purpose == Mode.OUTFIT || purpose == Mode.BOARD) finishAdding(added);
                    else if (processed < files.size()) photoReady("");
                    else if (pieces.isEmpty()) finishAdding(added);
                    else review();
                })), 9);
            boolean paired = app.stylist.paired();
            String action = !paired ? "Connect ChatGPT" : error.isEmpty() ? "Use ChatGPT" : "Retry with ChatGPT";
            Runnable help = () -> app.connectionHelp(FLOW, () -> photoReady(error));
            ui.add(content, app.components.secondary(action, "spark", paired ? this::analyze : help), 8);
            if (paired && !error.isEmpty())
                ui.add(content, app.components.secondary("Connection help", null, help), 8);
            if (files.size() > 1) ui.add(content, app.components.secondary("Skip photo", null, () -> {
                unread++;
                processed++;
                if (processed == files.size() && pieces.isEmpty()) {
                    reset();
                    app.closeSheet();
                    app.refresh();
                } else photoReady("");
            }), 8);
        });
    }

    private void analyze() {
        if (processed >= files.size()) { review(); return; }
        int requestId = generation;
        boolean checking = purpose == Mode.CHECK;
        String file = files.get(processed);
        progress(checking ? "Checking outfit" : "Identifying clothes",
            files.size() == 1 ? "" : "Photo " + (processed + 1) + " of " + files.size());
        JSONObject context;
        try { context = checking ? app.wardrobe.memory.context(app.wardrobe) : new JSONObject(); }
        catch (JSONException error) { analysisError("Couldn’t read the style profile."); return; }
        worker.execute(() -> {
            try { context.put("image", Base64.encodeToString(app.photos.bytes(file), Base64.NO_WRAP)); }
            catch (IOException | JSONException error) {
                app.runOnUiThread(() -> { if (current(requestId)) analysisError("Couldn’t read that photo."); });
                return;
            }
            app.runOnUiThread(() -> {
                if (!current(requestId)) return;
                app.stylist.ask(checking ? Stylist.Action.CHECK : Stylist.Action.INSPECT, context, response -> {
                    if (!current(requestId)) return;
                    if (checking) {
                        String note = Wardrobe.clean(response.optString("note"), 480);
                        if (note.isEmpty()) { analysisError("ChatGPT couldn’t check this outfit. Try again."); return; }
                        showCheck(new Wardrobe.Check(Wardrobe.id(), "Outfit check", file,
                            Wardrobe.clean(response.optString("color"), 32), note), false);
                    } else {
                        int before = pieces.size();
                        addDetections(response.optJSONArray("garments"), file);
                        if (pieces.size() == before) { photoReady("No clothing identified. Enter details or try another photo."); return; }
                        processed++;
                        photoReady("");
                    }
                }, message -> { if (current(requestId)) analysisError(message); });
            });
        });
    }

    private void addDetections(JSONArray results, String file) {
        if (results == null) return;
        for (int index = 0; index < Math.min(8, results.length()); index++) {
            JSONObject result = results.optJSONObject(index);
            if (result == null) continue;
            Garments.Type type = app.garments.find(result.optString("type_id"));
            String hex = result.optString("hex");
            String color = Wardrobe.clean(result.optString("color"), 32);
            if (type != null && Wardrobe.CLOTHING.contains(type.category) && hex.matches("#[a-fA-F0-9]{6}") && !color.isEmpty())
                pieces.add(new Detection(type, color, hex, file));
        }
    }

    private void analysisError(String message) { photoReady(message); }

    private void review() {
        if (pieces.isEmpty()) {
            app.showSheet(FLOW, "No clothes found", 0, content -> {
                content.addView(ui.body("Try a brighter photo with the clothes in view."));
                ui.add(content, app.components.primary("Choose another photo", "camera", () -> choose(purpose)), 12);
                if (!files.isEmpty()) ui.add(content, app.components.secondary("Choose a clothing type", "grid", () ->
                    chooseType("", type -> {
                        pieces.add(new Detection(type, "White", Garments.WHITE, files.get(0)));
                        review();
                    }, this::review)), 8);
            });
            return;
        }
        boolean closet = purpose == Mode.CLOSET;
        app.showSheet(FLOW, closet ? "Review clothes" : "Review outfit pieces", 0, content -> {
            if (unread > 0) content.addView(ui.body(unread + (unread == 1 ? " photo was skipped." : " photos were skipped.")));
            List<Wardrobe.Piece> previews = new ArrayList<>();
            for (int index = 0; index < pieces.size(); index++)
                previews.add(pieces.get(index).piece(Integer.toString(index)));
            int selected = (int) pieces.stream().filter(piece -> piece.include).count();
            View save = app.components.primary(closet ? "Add " + selected + (selected == 1 ? " piece" : " pieces") :
                purpose == Mode.BOARD ? "Add to board" : "Open in Studio", "check", this::savePieces);
            ui.enable(save, selected > 0);
            ui.add(content, save, 7);
            LinearLayout grid = ui.column();
            app.components.grid(grid, previews, 3, preview -> {
                Detection piece = pieces.get(Integer.parseInt(preview.id));
                return app.components.product(preview, piece.include, 90, () -> reviewPiece(piece));
            }, false);
            ui.add(content, grid, 12);
        });
    }

    private void reviewPiece(Detection piece) {
        app.showSheet(FLOW, "Review piece", 1, content -> {
            LinearLayout preview = ui.row();
            View template = app.components.image(piece.type.asset(piece.hex), "", 119, false);
            if (piece.file.isEmpty()) preview.addView(template, ui.match());
            else ui.equal(preview, app.components.image("", piece.file, 119, false), template, 8);
            content.addView(preview, ui.match());
            ui.add(content, app.components.actionLine(piece.type.name, "hanger", () -> chooseType("", type -> {
                piece.type = type;
                reviewPiece(piece);
            }, () -> reviewPiece(piece))), 9);
            ui.add(content, app.components.actionLine(piece.color, "filter", () -> app.components.choiceDialog("Color", COLORS, color -> {
                piece.color = color;
                piece.hex = HEX[COLORS.indexOf(color)];
                reviewPiece(piece);
            })), 8);
            ui.add(content, app.components.primary("Done", "check", this::review), 10);
            ui.add(content, app.components.secondary(piece.include ? "Skip this piece" : "Include this piece",
                piece.include ? "close" : "plus", () -> { piece.include = !piece.include; review(); }), 8);
        });
    }

    private void chooseType(String initial, Consumer<Garments.Type> select, Runnable back) {
        app.showSheet(FLOW, "Choose clothing type", 0, content -> {
            LinearLayout results = ui.column();
            ui.add(content, app.components.search("Search clothing types", initial, query -> typeResults(results, query, select)), 0);
            ui.add(content, app.components.secondary("Back", "back", back), 6);
            ui.add(content, results, 9);
            typeResults(results, initial, select);
        });
    }

    private void typeResults(LinearLayout results, String query, Consumer<Garments.Type> select) {
        results.removeAllViews();
        List<Garments.Type> types = app.garments.search("All", query);
        types.removeIf(type -> !Wardrobe.CLOTHING.contains(type.category));
        if (types.isEmpty()) results.addView(ui.body("No matching clothing types."));
        else for (Garments.Type type : types.subList(0, Math.min(18, types.size())))
            ui.add(results, app.components.actionLine(type.name, "hanger", () -> select.accept(type)), 6);
    }

    private void savePieces() {
        List<Wardrobe.Piece> added = new ArrayList<>();
        int limit = purpose == Mode.OUTFIT ? BoardRules.PIECE_LIMIT : purpose == Mode.BOARD ? app.studio.remaining() : Integer.MAX_VALUE;
        long count = pieces.stream().filter(piece -> piece.include).count();
        if (count > limit) {
            app.notifyUser("There’s room for " + limit + (limit == 1 ? " more piece." : " more pieces. Skip extra pieces."));
            return;
        }
        if (count == 0) return;
        for (Detection piece : pieces) if (piece.include) {
            Wardrobe.Piece next = piece.piece(Wardrobe.id());
            added.add(next);
            app.wardrobe.put(next);
        }
        if (!app.saveState(added.size() == 1 ? "Piece added" : added.size() + " pieces added")) return;
        finishAdding(added);
    }

    void piece(Wardrobe.Piece piece) {
        if (piece == null) return;
        app.showSheet("pieceDetail", piece.name, 1, content -> {
            content.addView(app.components.image(piece.asset, piece.photo, 196, false), ui.match());
            ui.add(content, ui.body(piece.category + "  ·  " + piece.color), 8);
            if (!piece.fit.isEmpty() || !piece.brand.isEmpty())
                ui.add(content, ui.body(String.join(" · ", java.util.stream.Stream.of(piece.fit, piece.brand)
                    .filter(value -> !value.isEmpty()).collect(java.util.stream.Collectors.toList()))), 5);
            LinearLayout first = ui.row();
            ui.equal(first, app.components.primary("Style this piece", "spark", () -> app.suggestions.open(false, piece.id, app.wardrobe.profile.occasion())),
                app.components.secondary(piece.favorite ? "Unfavorite" : "Favorite", piece.favorite ? "heartFill" : "heart", () -> {
                    Wardrobe.Piece updated = piece.copy(piece.sample, !piece.favorite);
                    app.wardrobe.put(updated);
                    if (app.saveState(piece.favorite ? "Favorite removed" : "Piece favorited")) { app.refresh(); piece(updated); }
                }), 8);
            ui.add(content, first, 9);
            if (Wardrobe.clothing(piece)) {
                boolean pinned = app.wardrobe.pin().equals(piece.id);
                ui.add(content, app.components.secondary(pinned ? "Unpin from Today" : "Pin for Today", null, () -> {
                    app.wardrobe.pin(pinned ? "" : piece.id);
                    if (app.saveState("")) { app.refresh(); piece(piece); }
                }), 8);
            }
            LinearLayout second = ui.row();
            second.addView(app.components.secondary("Edit details", null, () -> editPiece(piece)), new LinearLayout.LayoutParams(0, -2, 1));
            second.addView(ui.button("Remove", "trash", ui.white, ui.danger, false, () -> remove(piece)),
                new LinearLayout.LayoutParams(0, -2, 1));
            ui.add(content, second, 8);
        });
    }

    private void finishAdding(List<Wardrobe.Piece> added) {
        Mode mode = purpose;
        reset();
        if (mode == Mode.BOARD) app.studio.addCaptured(added);
        else if (mode == Mode.OUTFIT) app.studio.fromPhoto(added);
        else if (app.style.open) { app.closeSheet(); app.refresh(); }
        else app.screens.newPiece();
    }

    private void enter(String file, Runnable back, Consumer<List<Wardrobe.Piece>> saved) {
        Wardrobe.Piece blank = new Wardrobe.Piece(Wardrobe.id(), "", newCategory, "", "Everyday", "", "", file,
            java.util.Collections.emptyList(), false, false);
        new PieceForm(blank, true, back, piece -> saved.accept(java.util.Collections.singletonList(piece))).show();
    }

    private void editPiece(Wardrobe.Piece piece) {
        new PieceForm(piece, false, () -> piece(piece), updated -> {
            app.refresh();
            piece(updated);
        }).show();
    }

    private final class PieceForm {
        private final Wardrobe.Piece original;
        private final boolean adding;
        private final Runnable back;
        private final Consumer<Wardrobe.Piece> saved;
        private String name, category, color, occasion, brand, tags, fit, warmth;

        PieceForm(Wardrobe.Piece original, boolean adding, Runnable back, Consumer<Wardrobe.Piece> saved) {
            this.original = original;
            this.adding = adding;
            this.back = back;
            this.saved = saved;
            name = original.name;
            category = original.category;
            color = original.color;
            occasion = original.occasion;
            brand = original.brand;
            tags = String.join(", ", original.tags);
            fit = original.fit;
            warmth = original.warmth;
        }

        void show() {
            app.showSheet(FLOW, adding ? "Piece details" : "Edit piece", 0, content -> {
                if (!original.photo.isEmpty())
                    content.addView(app.components.image(original.asset, original.photo, 110, false), ui.match());
                android.widget.EditText nameInput = field(content, "Name", name, 65, value -> name = value);
                field(content, "Color", color, 35, value -> color = value);
                List<String> categories = new ArrayList<>(Wardrobe.CLOTHING);
                if (!categories.contains(original.category)) categories.add(original.category);
                option(content, "Category", category, categories, value -> category = value);
                option(content, "Occasion", occasion, Wardrobe.OCCASIONS, value -> occasion = value);
                List<String> fits = new ArrayList<>(Wardrobe.FITS);
                fits.add(0, "Any fit");
                option(content, "Fit", fit.isEmpty() ? "Any fit" : fit, fits, value -> fit = value.equals("Any fit") ? "" : value);
                option(content, "Warmth", warmth, Wardrobe.WARMTH, value -> warmth = value);
                field(content, "Brand", brand, 80, value -> brand = value);
                field(content, "Tags · styles, fabrics, details", tags, 160, value -> tags = value);
                ui.add(content, app.components.primary("Save piece", "check", () -> save(nameInput)), 12);
                ui.add(content, app.components.secondary("Back", "back", back), 8);
            });
        }

        private void save(android.widget.EditText nameInput) {
            String cleanName = Wardrobe.clean(name, 65);
            if (cleanName.isEmpty()) {
                nameInput.setError("Enter a name");
                nameInput.requestFocus();
                return;
            }
            if (adding && (purpose == Mode.BOARD && app.studio.remaining() < 1)) {
                app.notifyUser("The board is full. Remove or swap a piece.");
                return;
            }
            List<String> labels = new ArrayList<>();
            for (String tag : tags.split(",")) {
                String text = Wardrobe.clean(tag, 35);
                if (!text.isEmpty() && !labels.contains(text)) labels.add(text);
            }
            String asset = original.asset;
            if (asset.isEmpty()) {
                List<Garments.Type> matching = app.garments.search(category, cleanName);
                if (!matching.isEmpty() && matching.get(0).name.equalsIgnoreCase(cleanName)) {
                    int index = COLORS.indexOf(Wardrobe.clean(color, 35));
                    asset = matching.get(0).asset(index < 0 ? Garments.WHITE : HEX[index]);
                }
            }
            Wardrobe.Piece piece = new Wardrobe.Piece(original.id, cleanName, category,
                Wardrobe.clean(color, 35), occasion, Wardrobe.clean(brand, 80), asset,
                original.photo, labels, false, original.favorite, fit, warmth);
            app.wardrobe.put(piece);
            if (app.saveState(adding ? "Piece added" : "Piece updated")) {
                app.hideKeyboard();
                saved.accept(piece);
            }
        }

        private android.widget.EditText field(LinearLayout content, String label, String value, int length, Consumer<String> change) {
            ui.add(content, ui.text(label, 13, 670, ui.ink), 9);
            android.widget.EditText field = ui.input(label, value, length);
            app.components.watch(field, change);
            ui.add(content, field, 4);
            return field;
        }

        private void option(LinearLayout content, String label, String value, List<String> options, Consumer<String> change) {
            ui.add(content, ui.text(label, 13, 670, ui.ink), 9);
            ui.add(content, app.components.choice(value, options, selected -> {
                change.accept(selected);
                app.hideKeyboard();
                show();
            }), 4);
        }
    }

    private void remove(Wardrobe.Piece piece) {
        app.confirm("Remove this piece?", "It will also be removed from saved outfits.", "Remove piece", () -> {
            app.wardrobe.remove(piece);
            if (!app.saveState("Piece removed")) return;
            app.studio.removeEverywhere(piece.id);
            if (!app.wardrobe.usesPhoto(piece.photo)) app.photos.delete(piece.photo);
            app.closeSheet();
            app.refresh();
        });
    }

    void showCheck(Wardrobe.Check item, boolean saved) {
        check = item;
        checkSaved = saved;
        app.showSheet(FLOW, item.name, 1, content -> {
            content.addView(app.components.image("", item.photo, 224, false), ui.match());
            ui.add(content, ui.body(item.note), 10);
            if (saved) ui.add(content, app.components.secondary("Delete check", "trash", () -> app.confirm("Delete this check?", "", "Delete check", () -> {
                app.wardrobe.checks.removeIf(existing -> existing.id.equals(item.id));
                if (app.saveState("Check deleted")) {
                    if (!app.wardrobe.usesPhoto(item.photo)) app.photos.delete(item.photo);
                    app.closeSheet();
                    app.refresh();
                }
            })), 11);
            else ui.add(content, app.components.primary("Save outfit check", "check", () -> {
                app.wardrobe.checks.add(0, item);
                if (app.saveState("Outfit check saved")) {
                    app.screens.showChecks();
                }
            }), 12);
        });
    }
}
