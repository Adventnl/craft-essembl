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
        CLOSET("closet"), CHECK("check"), OUTFIT("outfit"), BOARD("board"), COMPARE("compare"), FIND("find");

        private final String savedValue;

        Mode(String savedValue) { this.savedValue = savedValue; }

        static Mode restore(String value) {
            for (Mode mode : values()) if (mode.savedValue.equals(value)) return mode;
            return CLOSET;
        }
    }

    private static final int CAMERA = 81, PICKER = 82, LABEL_PICKER = 83, FORM_PICKER = 84, FRONT_PICKER = 85;
    private static final int ANALYSIS_BATCH = 6;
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
    private final java.util.Set<String> staged = new java.util.LinkedHashSet<>();
    private PieceForm form;
    private Mode purpose = Mode.CLOSET;
    private boolean waiting, savedForRotation, active;
    private int generation, processed, unread;
    private Detection labelTarget;
    private Wardrobe.Check check;
    private boolean checkSaved;
    private String newCategory = "Tops";

    private static final class Detection {
        Garments.Type type;
        String color, hex, file, brand = "";
        String original;
        PhotoCrop.Bounds crop = PhotoCrop.Bounds.FULL;
        boolean include = true;

        Detection(Garments.Type type, String color, String hex, String file) {
            this.type = type;
            this.color = color;
            this.hex = hex;
            this.file = file;
            original = file;
        }

        Wardrobe.Piece piece(String id) {
            return new Wardrobe.Piece(id, type.name, type.category, color, "Everyday",
                brand, type.asset(hex), file, java.util.Collections.emptyList(), false, false, "", "All-season",
                original.equals(file) ? "" : original, crop);
        }

        Bundle bundle() {
            Bundle bundle = new Bundle();
            bundle.putString("type", type.id);
            bundle.putString("color", color);
            bundle.putString("hex", hex);
            bundle.putString("file", file);
            bundle.putString("original", original);
            bundle.putString("brand", brand);
            bundle.putIntArray("crop", crop.array());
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
        state.putStringArrayList("photoStaged", new ArrayList<>(staged));
        if (form != null) state.putBundle("photoForm", form.bundle());
        state.putInt("photoProcessed", processed);
        state.putInt("photoUnread", unread);
        state.putInt("photoLabelTarget", pieces.indexOf(labelTarget));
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
            piece.original = result.getString("original", piece.file);
            piece.brand = result.getString("brand", "");
            piece.crop = PhotoCrop.Bounds.read(result.getIntArray("crop"));
            pieces.add(piece);
        }
        ArrayList<String> pending = state.getStringArrayList("photoStaged");
        if (pending != null) staged.addAll(pending);
        Bundle draft = state.getBundle("photoForm");
        if (draft != null && restoreForm(draft)) return;
        int target = state.getInt("photoLabelTarget", -1);
        if (target >= 0 && target < pieces.size()) {
            labelTarget = pieces.get(target);
            reviewPiece(labelTarget);
            return;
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
        for (Detection piece : pieces) deleteUnused(piece.file);
        pieces.clear();
        clearForm();
        processed = 0;
        unread = 0;
        check = null;
        labelTarget = null;
    }

    private void clearForm() {
        form = null;
        for (String file : staged) deleteUnused(file);
        staged.clear();
    }

    private void discardStaged(String file) {
        if (staged.remove(file)) deleteUnused(file);
    }

    private void deleteUnused(String file) {
        if (!app.wardrobe.usesPhoto(file)) app.photos.delete(file);
    }

    void choose(Mode mode) { choose(mode, "Tops"); }

    void choose(Mode mode, String category) {
        if (waiting) return;
        reset();
        purpose = mode;
        newCategory = category;
        active = true;
        showChoice();
        if (mode == Mode.CLOSET) camera();
    }

    private void showChoice() {
        String title;
        switch (purpose) {
            case CHECK: title = "Check your outfit"; break;
            case COMPARE: title = "Should I buy this?"; break;
            case FIND: title = "Find similar pieces"; break;
            case OUTFIT: title = "Make an outfit from a photo"; break;
            default: title = "Add clothes";
        }
        app.showSheet(FLOW, title, 0, content -> {
            content.addView(app.components.primary("Take a photo", "camera", this::camera));
            ui.add(content, app.components.secondary("Choose a photo", "photo", () -> pickPhotos(PICKER, 1)), 8);
            if (purpose == Mode.BOARD)
                ui.add(content, app.components.secondary("Enter manually", "plus", () -> enter("")), 8);
            if (!allowsManual()) ui.add(content, app.components.secondary("ChatGPT connection", "spark",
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

    private void pickPhotos(int request, int limit) {
        if (waiting) return;
        if (Build.VERSION.SDK_INT >= 33) {
            Intent pick = new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
            if (limit > 1) pick.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX,
                Math.min(limit, MediaStore.getPickImagesMaxLimit()));
            try {
                app.startActivityForResult(pick, request);
                waiting = true;
                return;
            } catch (ActivityNotFoundException ignored) {}
        }
        try {
            app.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, limit > 1), request);
            waiting = true;
        } catch (ActivityNotFoundException unavailable) {
            app.notifyUser("Photo picker unavailable.");
        }
    }

    void result(int request, int result, Intent data) {
        if (request == FORM_PICKER || request == FRONT_PICKER || (request == CAMERA && form != null)) {
            waiting = false;
            boolean camera = request == CAMERA;
            if (result == Activity.RESULT_OK && form != null) {
                List<Uri> uris = camera ? java.util.Collections.singletonList(CaptureProvider.URI) : selectedPhotos(data, Integer.MAX_VALUE);
                if (!uris.isEmpty()) readFormPhotos(form, uris, request == FRONT_PICKER, camera);
                else app.notifyUser("Choose a photo and try again.");
            } else if (camera) CaptureProvider.file(app).delete();
            return;
        }
        if (request == LABEL_PICKER) {
            waiting = false;
            Detection target = labelTarget;
            if (active && target != null && result == Activity.RESULT_OK && data != null && data.getData() != null)
                analyzeLabel(target, data.getData());
            else labelTarget = null;
            return;
        }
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
        List<Uri> uris = camera ? java.util.Collections.singletonList(CaptureProvider.URI)
            : selectedPhotos(data, 1);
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
                    String error = "Couldn’t open the photo. Try again.";
                    if (files.isEmpty()) {
                        showChoice();
                        app.notifyUser(error);
                    } else photoReady(error);
                } else photoReady("");
            });
        });
    }

    private List<Uri> selectedPhotos(Intent data, int limit) {
        List<Uri> uris = new ArrayList<>();
        if (data == null) return uris;
        ClipData clip = data.getClipData();
        if (clip != null) for (int index = 0; index < Math.min(limit, clip.getItemCount()); index++) {
            Uri uri = clip.getItemAt(index).getUri();
            if (uri != null) uris.add(uri);
        }
        if (uris.isEmpty() && data.getData() != null) uris.add(data.getData());
        return uris;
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

    private boolean allowsManual() {
        return purpose == Mode.BOARD || purpose == Mode.OUTFIT;
    }

    private void photoReady(String error) {
        if (purpose == Mode.CLOSET) {
            showCapturedPiece(error);
            return;
        }
        if (processed >= files.size()) { review(); return; }
        String file = files.get(processed);
        boolean manual = allowsManual();
        String title;
        switch (purpose) {
            case CHECK: title = "Check outfit"; break;
            case COMPARE: title = "Compare with wardrobe"; break;
            case FIND: title = "Find similar pieces"; break;
            default: title = "Add from photo";
        }
        app.showSheet(FLOW, title, 0, content -> {
            content.addView(app.components.image("", file, 200, false), ui.match());
            if (!error.isEmpty()) ui.add(content, ui.body(error), 9);
            boolean paired = app.stylist.paired();
            String action = !paired ? "Connect ChatGPT" : !error.isEmpty() ? "Retry with ChatGPT"
                : purpose == Mode.CHECK ? "Check with ChatGPT" : "Identify clothes";
            Runnable help = () -> app.connectionHelp(FLOW, () -> photoReady(error));
            if (paired || !manual) ui.add(content, app.components.primary(action, "spark", paired ? this::analyze : help), 8);
            if (manual) {
                ui.add(content, app.components.secondary("Enter details", "plus", () -> enter(file)), 9);
                if (!paired) ui.add(content, app.components.secondary(action, "spark", help), 8);
            }
            if (paired && !error.isEmpty()) {
                if (files.size() == 1) ui.add(content, app.components.secondary("Choose another photo", "photo", () -> choose(purpose)), 8);
                ui.add(content, app.components.secondary("Connection help", null, help), 8);
            }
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

    private void showCapturedPiece(String error) {
        app.showSheet(FLOW, "Photo captured", 0, content -> {
            int count = files.size();
            content.addView(app.components.image("", files.get(count - 1), 200, false), ui.match());
            if (count > 1) ui.add(content, ui.body(count + " photos of this piece"), 8);
            if (!error.isEmpty()) ui.add(content, ui.body(error), 8);
            ui.add(content, app.components.primary("Next piece", "plus", () -> identifyCapturedPiece(true)), 10);
            ui.add(content, app.components.secondary("Take another of this piece", "camera", this::camera), 8);
            ui.add(content, app.components.secondary("Done", "check", () -> identifyCapturedPiece(false)), 8);
        });
    }

    private void identifyCapturedPiece(boolean next) {
        if (!app.stylist.paired()) {
            app.connectionHelp(FLOW, () -> showCapturedPiece(""));
            return;
        }
        List<String> views = new ArrayList<>(files);
        identifyBatch(++generation, views, 0, null, result -> {
            Garments.Type type = app.garments.find(result.optString("type_id"));
            String color = Wardrobe.clean(result.optString("color"), 35);
            if (type == null || !Wardrobe.CLOTHING.contains(type.category) || color.isEmpty()) {
                showCapturedPiece("Couldn’t identify the piece. Take a clearer photo and try again.");
                return;
            }
            String occasion = result.optString("occasion");
            if (!Wardrobe.OCCASIONS.contains(occasion)) occasion = "Everyday";
            int colorIndex = COLORS.indexOf(color);
            Wardrobe.Piece piece = new Wardrobe.Piece(Wardrobe.id(), type.name, type.category, color, occasion,
                Wardrobe.clean(result.optString("brand"), 80), type.asset(colorIndex < 0 ? Garments.WHITE : HEX[colorIndex]),
                views.get(0), java.util.Collections.emptyList(), false, false, "", "All-season", "", PhotoCrop.Bounds.FULL,
                new Wardrobe.PieceDetails(views.subList(1, views.size()), Wardrobe.clean(result.optString("material"), 40),
                    "", Wardrobe.clean(result.optString("description"), 600),
                    result.optBoolean("patterned"), result.optBoolean("printed")));
            app.wardrobe.put(piece);
            if (!app.wardrobe.save()) {
                showCapturedPiece("Couldn’t save the piece. Check available storage and try again.");
                return;
            }
            app.notifyUser("Piece added");
            if (next) {
                files.clear();
                app.refresh();
                showChoice();
                camera();
            } else finishAdding(java.util.Collections.singletonList(piece));
        }, this::showCapturedPiece);
    }

    private void identifyBatch(int requestId, List<String> views, int start, JSONObject previous,
                               Consumer<JSONObject> identified, Consumer<String> failed) {
        int end = Math.min(start + ANALYSIS_BATCH, views.size());
        progress("Identifying piece", views.size() > ANALYSIS_BATCH
            ? "Photos " + (start + 1) + "–" + end + " of " + views.size() : "");
        worker.execute(() -> {
            JSONObject body = new JSONObject();
            try {
                JSONArray images = new JSONArray();
                for (String file : views.subList(start, end))
                    images.put(Base64.encodeToString(app.photos.analysisBytes(file), Base64.NO_WRAP));
                body.put("images", images);
                if (previous != null) body.put("previous", previous);
            } catch (IOException | JSONException | RuntimeException error) {
                app.runOnUiThread(() -> {
                    if (current(requestId)) failed.accept("Couldn’t read a photo. Try again.");
                });
                return;
            }
            app.runOnUiThread(() -> {
                if (!current(requestId)) return;
                app.stylist.ask(Stylist.Action.GARMENT, body, result -> {
                    if (!current(requestId)) return;
                    if (end < views.size()) identifyBatch(requestId, views, end, result, identified, failed);
                    else identified.accept(result);
                }, error -> { if (current(requestId)) failed.accept(error); });
            });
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
                        prepareDetections(response.optJSONArray("garments"), file, requestId);
                    }
                }, message -> { if (current(requestId)) analysisError(message); });
            });
        });
    }

    private void prepareDetections(JSONArray results, String file, int requestId) {
        List<Detection> found = new ArrayList<>();
        if (results != null) readDetections(results, file, found);
        if (found.isEmpty()) {
            photoReady(allowsManual() ? "No clothing identified. Enter details or choose another photo."
                : "No clothing identified. Choose another photo.");
            return;
        }
        worker.execute(() -> {
            boolean failed = false;
            try {
                for (Detection piece : found) piece.file = app.photos.crop(file, piece.crop);
            } catch (IOException | RuntimeException error) {
                failed = true;
            }
            final boolean cropFailed = failed;
            app.runOnUiThread(() -> {
                if (cropFailed || !current(requestId)) {
                    for (Detection piece : found) if (!file.equals(piece.file)) app.photos.delete(piece.file);
                    if (current(requestId)) photoReady("Couldn’t crop this photo. Try again or enter details.");
                    return;
                }
                pieces.addAll(found);
                processed++;
                photoReady("");
            });
        });
    }

    private void readDetections(JSONArray results, String file, List<Detection> found) {
        for (int index = 0; index < Math.min(8, results.length()); index++) {
            JSONObject result = results.optJSONObject(index);
            if (result == null) continue;
            Garments.Type type = app.garments.find(result.optString("type_id"));
            String hex = result.optString("hex");
            String color = Wardrobe.clean(result.optString("color"), 32);
            if (type == null || !Wardrobe.CLOTHING.contains(type.category) || !hex.matches("#[a-fA-F0-9]{6}") || color.isEmpty()) continue;
            Detection piece = new Detection(type, color, hex, file);
            piece.brand = Wardrobe.clean(result.optString("brand"), 80);
            piece.crop = PhotoCrop.Bounds.read(result.optJSONObject("bounds"));
            found.add(piece);
        }
    }

    private void analysisError(String message) { photoReady(message); }

    private void review() {
        if (purpose == Mode.COMPARE && !pieces.isEmpty()) {
            compare(pieces.get(0));
            return;
        }
        if (purpose == Mode.FIND && !pieces.isEmpty()) {
            findMatches(pieces.get(0));
            return;
        }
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
            content.addView(app.components.image(piece.type.asset(piece.hex), piece.file, 210, false), ui.match());
            ui.add(content, app.components.actionLine(piece.type.name, "hanger", () -> chooseType("", type -> {
                piece.type = type;
                reviewPiece(piece);
            }, () -> reviewPiece(piece))), 9);
            ui.add(content, app.components.actionLine(piece.color, "filter", () -> app.components.choiceDialog("Color", COLORS, color -> {
                piece.color = color;
                piece.hex = HEX[COLORS.indexOf(color)];
                reviewPiece(piece);
            })), 8);
            android.widget.EditText brand = ui.input("Brand", piece.brand, 80);
            app.components.watch(brand, value -> piece.brand = Wardrobe.clean(value, 80));
            ui.add(content, brand, 8);
            if (app.stylist.paired()) ui.add(content, app.components.secondary("Read brand label", "photo", () -> pickLabel(piece)), 8);
            ui.add(content, app.components.secondary("Crop photo", null, () ->
                crop(piece.original, piece.crop, (file, bounds) -> {
                    if (!piece.file.equals(piece.original)) deleteUnused(piece.file);
                    piece.file = file;
                    piece.crop = bounds;
                    reviewPiece(piece);
                }, () -> reviewPiece(piece))), 8);
            ui.add(content, app.components.primary("Done", "check", this::review), 10);
            ui.add(content, app.components.secondary(piece.include ? "Skip this piece" : "Include this piece",
                piece.include ? "close" : "plus", () -> { piece.include = !piece.include; review(); }), 8);
        });
    }

    private void pickLabel(Detection piece) {
        if (waiting) return;
        try {
            app.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*"), LABEL_PICKER);
            labelTarget = piece;
            waiting = true;
        } catch (ActivityNotFoundException unavailable) {
            app.notifyUser("Photo picker unavailable.");
        }
    }

    private void analyzeLabel(Detection piece, Uri uri) {
        int requestId = ++generation;
        progress("Reading label", "");
        worker.execute(() -> {
            JSONObject body = new JSONObject();
            String file = null;
            try {
                file = app.photos.read(uri, false);
                body.put("image", Base64.encodeToString(app.photos.bytes(file), Base64.NO_WRAP));
            } catch (IOException | JSONException | RuntimeException error) {
                app.runOnUiThread(() -> finishLabel(requestId, piece, "", "Couldn’t open that photo. Try another."));
                return;
            } finally {
                if (file != null) app.photos.delete(file);
            }
            app.runOnUiThread(() -> {
                if (!current(requestId)) return;
                app.stylist.ask(Stylist.Action.LABEL, body, response -> {
                    String brand = Wardrobe.clean(response.optString("brand"), 80);
                    finishLabel(requestId, piece, brand, brand.isEmpty() ? "Brand unclear. Try a closer photo or enter the brand." : "");
                }, message -> finishLabel(requestId, piece, "", message));
            });
        });
    }

    private void finishLabel(int requestId, Detection piece, String brand, String message) {
        if (!current(requestId)) return;
        labelTarget = null;
        if (!brand.isEmpty()) piece.brand = brand;
        reviewPiece(piece);
        if (!message.isEmpty()) app.notifyUser(message);
    }

    private void findMatches(Detection detected) {
        List<Garments.Type> matches = app.garments.search(detected.type.category, "");
        matches.remove(detected.type);
        matches.sort(java.util.Comparator.comparing(type -> !type.shape.equals(detected.type.shape)));
        app.showSheet(FLOW, "Similar clothing types", 0, content -> {
            content.addView(app.components.image(detected.type.asset(detected.hex), detected.file, 180, false), ui.match());
            ui.add(content, ui.body(detected.type.name + " · " + detected.color), 8);
            if (!matches.isEmpty()) {
                ui.add(content, app.components.sectionTitle("Catalog matches"), 10);
                app.components.grid(content, matches.subList(0, Math.min(6, matches.size())), 3, type ->
                    app.components.product(type.template(), false, 85, () -> {
                        app.showSheet(FLOW, type.name, 1, detail -> {
                            detail.addView(app.components.image(type.asset(detected.hex), "", 200, false), ui.match());
                            ui.add(detail, ui.body(type.category), 8);
                            ui.add(detail, app.components.secondary("Back", "back", () -> findMatches(detected)), 8);
                        });
                    }), false);
            }
            ui.add(content, app.components.primary("Review scanned piece", "check", () -> {
                purpose = Mode.CLOSET;
                review();
            }), 8);
            ui.add(content, app.components.secondary("Choose another photo", "photo", () -> choose(Mode.FIND)), 8);
        });
    }

    private void compare(Detection detected) {
        List<Wardrobe.Piece> similar = new ArrayList<>();
        List<Wardrobe.Piece> matches = new ArrayList<>();
        boolean hasCategory = false, hasClothes = false;
        for (Wardrobe.Piece piece : app.wardrobe.pieces) {
            if (piece.sample || !Wardrobe.clothing(piece)) continue;
            hasClothes = true;
            boolean category = piece.category.equals(detected.type.category);
            boolean color = piece.color.equalsIgnoreCase(detected.color);
            boolean type = piece.asset.startsWith("garment:" + detected.type.id + ":")
                || piece.name.equalsIgnoreCase(detected.type.name);
            hasCategory |= category;
            if (category && (color || type)) similar.add(piece);
            else if (!category && (color || Arrays.asList("Black", "White", "Ivory", "Gray", "Navy", "Beige").stream()
                .anyMatch(neutral -> neutral.equalsIgnoreCase(piece.color)))) matches.add(piece);
        }
        String title = !hasClothes ? "Add clothes to compare" : !similar.isEmpty() ? "You own something similar"
            : !hasCategory ? "Fills a gap in your wardrobe" : !matches.isEmpty() ? "Works with pieces you own" : "No close matches";
        boolean emptyWardrobe = !hasClothes;
        app.showSheet(FLOW, title, 0, content -> {
            content.addView(app.components.image(detected.type.asset(detected.hex), detected.file, 180, false), ui.match());
            String description = detected.type.name + " · " + detected.color;
            if (!detected.brand.isEmpty()) description += " · " + detected.brand;
            ui.add(content, ui.body(description), 8);
            comparisonGroup(content, "Similar in your wardrobe", similar);
            comparisonGroup(content, "Pair it with", matches);
            ui.add(content, app.components.secondary("Check another piece", "camera", () -> choose(Mode.COMPARE)), 8);
            if (emptyWardrobe) ui.add(content, app.components.primary("Add clothes", "plus", () -> choose(Mode.CLOSET)), 8);
        });
    }

    private void comparisonGroup(LinearLayout content, String title, List<Wardrobe.Piece> pieces) {
        if (pieces.isEmpty()) return;
        ui.add(content, app.components.sectionTitle(title), 10);
        app.components.grid(content, pieces.subList(0, Math.min(3, pieces.size())), 3,
            piece -> app.components.product(piece, false, 80, () -> {
                reset();
                piece(piece);
            }), false);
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

    void piece(Wardrobe.Piece piece) { piece(piece, 0); }

    private void piece(Wardrobe.Piece piece, int index) {
        if (piece == null) return;
        app.showSheet("pieceDetail", piece.name, 1, content -> {
            photoPreview(content, piece.asset, piece.photo, piece.details.extraPhotos, index, 196,
                selected -> piece(piece, selected));
            ui.add(content, ui.body(piece.category + "  ·  " + piece.color), 8);
            if (!piece.details.material.isEmpty()) ui.add(content, ui.body(piece.details.material), 5);
            if (!piece.details.conditions.isEmpty()) ui.add(content, ui.body("Best worn in · " + piece.details.conditions), 5);
            if (piece.details.patterned || piece.details.printed) {
                List<String> finish = new ArrayList<>();
                if (piece.details.patterned) finish.add("Patterned");
                if (piece.details.printed) finish.add("Has a print");
                ui.add(content, ui.body(String.join(" · ", finish)), 5);
            }
            if (!piece.details.description.isEmpty()) ui.add(content, ui.body(piece.details.description), 5);
            if (!piece.fit.isEmpty() || !piece.brand.isEmpty())
                ui.add(content, ui.body(String.join(" · ", java.util.stream.Stream.of(piece.fit, piece.brand)
                    .filter(value -> !value.isEmpty()).collect(java.util.stream.Collectors.toList()))), 5);
            LinearLayout first = ui.row();
            ui.equal(first, app.components.primary("Style this piece", "spark", () -> app.suggestions.open(false, piece.id, app.wardrobe.profile.occasion())),
                app.components.secondary(piece.favorite ? "Unfavorite" : "Favorite", piece.favorite ? "heartFill" : "heart", () -> {
                    Wardrobe.Piece updated = piece.copy(piece.sample, !piece.favorite);
                    app.wardrobe.put(updated);
                    if (app.saveState(piece.favorite ? "Favorite removed" : "Piece favorited")) { app.refresh(); piece(updated, index); }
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

    private void photoPreview(LinearLayout content, String asset, String cover, List<String> extra,
                              int index, int height, Consumer<Integer> select) {
        content.addView(app.components.image(index == 0 ? asset : "", index == 0 ? cover : extra.get(index - 1),
            height, false), ui.match());
        if (extra.isEmpty()) return;
        ui.add(content, ui.body(index == 0 ? "Cover · 1 of " + (extra.size() + 1)
            : "Photo " + (index + 1) + " of " + (extra.size() + 1)), 5);
        LinearLayout controls = ui.row();
        if (index > 0)
            controls.addView(app.components.secondary("Previous", "back", () -> select.accept(index - 1)),
                new LinearLayout.LayoutParams(0, -2, 1));
        if (index < extra.size())
            controls.addView(app.components.secondary("Next photo", null, () -> select.accept(index + 1)),
                new LinearLayout.LayoutParams(0, -2, 1));
        ui.add(content, controls, 5);
    }

    private void crop(String source, PhotoCrop.Bounds initial, java.util.function.BiConsumer<String, PhotoCrop.Bounds> apply,
                      Runnable back) {
        app.hideKeyboard();
        android.graphics.Bitmap bitmap = app.photos.bitmap("", source);
        if (bitmap == null) {
            app.notifyUser("Couldn’t open that photo.");
            return;
        }
        app.showSheet(FLOW, "Crop photo", 0, content -> {
            PhotoCrop editor = new PhotoCrop(app, bitmap, initial);
            content.addView(editor, new LinearLayout.LayoutParams(-1, ui.dp(235)));
            editor.addControls(content, ui);
            ui.add(content, app.components.primary("Apply crop", "check", () -> {
                PhotoCrop.Bounds bounds = editor.bounds();
                int requestId = ++generation;
                progress("Cropping photo", "");
                worker.execute(() -> {
                    String cropped;
                    try { cropped = app.photos.crop(source, bounds); }
                    catch (IOException | RuntimeException error) { cropped = null; }
                    String result = cropped;
                    app.runOnUiThread(() -> {
                        if (!active || !current(requestId)) {
                            if (result != null && !result.equals(source)) app.photos.delete(result);
                        } else if (result == null) {
                            back.run();
                            app.notifyUser("Couldn’t crop this photo. Try again.");
                        } else apply.accept(result, bounds);
                    });
                });
            }), 8);
            ui.add(content, app.components.secondary("Back", "back", back), 8);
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

    private void enter(String file) {
        Wardrobe.Piece blank = new Wardrobe.Piece(Wardrobe.id(), "", newCategory, "", "Everyday", "", "", file,
            java.util.Collections.emptyList(), false, false);
        new PieceForm(blank, true).show();
    }

    private void editPiece(Wardrobe.Piece piece) { new PieceForm(piece, false).show(); }

    private boolean restoreForm(Bundle draft) {
        try {
            Wardrobe.Piece original = new Wardrobe.Piece(new JSONObject(draft.getString("original", "{}")));
            PieceForm restored = new PieceForm(original, draft.getBoolean("adding"));
            restored.restore(draft);
            restored.show();
            return true;
        } catch (JSONException error) {
            clearForm();
            return false;
        }
    }

    private void readFormPhotos(PieceForm target, List<Uri> uris, boolean replaceCover, boolean camera) {
        int requestId = ++generation;
        progress("Opening photos", "");
        worker.execute(() -> {
            List<String> opened = new ArrayList<>();
            for (Uri uri : uris) {
                try { opened.add(app.photos.read(uri, camera)); }
                catch (IOException | RuntimeException ignored) {}
            }
            if (camera) CaptureProvider.file(app).delete();
            app.runOnUiThread(() -> {
                if (!current(requestId)) {
                    for (String file : opened) app.photos.delete(file);
                    return;
                }
                staged.addAll(opened);
                for (String file : opened) {
                    if (replaceCover || target.photo.isEmpty()) {
                        target.setCover(file);
                    } else {
                        target.extraPhotos.add(file);
                        target.photoIndex = target.extraPhotos.size();
                    }
                }
                target.show();
                if (opened.size() != uris.size())
                    app.notifyUser(opened.isEmpty() ? "Couldn’t open photos. Choose again." : "Some photos couldn’t be opened.");
            });
        });
    }

    private final class PieceForm {
        private final Wardrobe.Piece original;
        private final boolean adding;
        private String name, category, color, occasion, brand, tags, fit, warmth;
        private String photo, sourcePhoto, material, conditions, description;
        private final List<String> extraPhotos;
        private int photoIndex;
        private boolean patterned, printed;
        private PhotoCrop.Bounds crop;

        PieceForm(Wardrobe.Piece original, boolean adding) {
            this.original = original;
            this.adding = adding;
            extraPhotos = new ArrayList<>(original.details.extraPhotos);
            material = original.details.material;
            conditions = original.details.conditions;
            description = original.details.description;
            patterned = original.details.patterned;
            printed = original.details.printed;
            photo = original.photo;
            sourcePhoto = original.originalPhoto.isEmpty() ? photo : original.originalPhoto;
            crop = original.crop;
            name = original.name;
            category = original.category;
            color = original.color;
            occasion = original.occasion;
            brand = original.brand;
            tags = String.join(", ", original.tags);
            fit = original.fit;
            warmth = original.warmth;
        }

        Bundle bundle() {
            Bundle state = new Bundle();
            try { state.putString("original", original.json().toString()); }
            catch (JSONException error) { throw new IllegalStateException(error); }
            state.putBoolean("adding", adding);
            state.putStringArray("fields", new String[] {name, category, color, occasion, brand, tags, fit, warmth,
                photo, "", material, conditions, description, sourcePhoto});
            state.putStringArrayList("extraPhotos", new ArrayList<>(extraPhotos));
            state.putInt("photoIndex", photoIndex);
            state.putBoolean("patterned", patterned);
            state.putBoolean("printed", printed);
            state.putIntArray("crop", crop.array());
            return state;
        }

        void restore(Bundle state) {
            String[] fields = state.getStringArray("fields");
            if (fields == null || fields.length != 14) return;
            name = fields[0]; category = fields[1]; color = fields[2]; occasion = fields[3]; brand = fields[4];
            tags = fields[5]; fit = fields[6]; warmth = fields[7]; photo = fields[8];
            ArrayList<String> savedPhotos = state.getStringArrayList("extraPhotos");
            extraPhotos.clear();
            if (savedPhotos != null) extraPhotos.addAll(savedPhotos);
            else if (!fields[9].isEmpty()) extraPhotos.add(fields[9]);
            photoIndex = Math.min(state.getInt("photoIndex"), extraPhotos.size());
            material = fields[10]; conditions = fields[11]; description = fields[12];
            sourcePhoto = fields[13];
            patterned = state.getBoolean("patterned");
            printed = state.getBoolean("printed");
            crop = PhotoCrop.Bounds.read(state.getIntArray("crop"));
        }

        void show() {
            form = this;
            active = true;
            app.showSheet(FLOW, adding ? "Piece details" : "Edit piece", 0, content -> {
                if (!photo.isEmpty()) {
                    photoPreview(content, original.asset, photo, extraPhotos, photoIndex, 135, index -> {
                        photoIndex = index;
                        show();
                    });
                    if (photoIndex == 0) {
                        ui.add(content, app.components.secondary("Crop cover", null, () ->
                            crop(sourcePhoto, crop, (file, bounds) -> {
                                if (!photo.equals(sourcePhoto)) discardStaged(photo);
                                if (!file.equals(sourcePhoto)) staged.add(file);
                                photo = file;
                                crop = bounds;
                                show();
                            }, this::show)), 6);
                        ui.add(content, app.components.secondary("Replace cover", "photo",
                            () -> pickPhotos(FRONT_PICKER, 1)), 6);
                    }
                    ui.add(content, app.components.secondary("Remove photo", null, () -> {
                        if (photoIndex == 0) setCover(extraPhotos.isEmpty() ? "" : extraPhotos.remove(0));
                        else {
                            discardStaged(extraPhotos.remove(photoIndex - 1));
                            photoIndex = Math.min(photoIndex, extraPhotos.size());
                        }
                        show();
                    }), 6);
                } else {
                    ui.add(content, ui.body("Add front, back, or detail photos of the same piece."), 4);
                }
                LinearLayout actions = ui.row();
                ui.equal(actions, app.components.secondary("Take photo", "camera", PhotoFlow.this::camera),
                    app.components.secondary("Choose photos", "photo", () -> pickPhotos(FORM_PICKER, Integer.MAX_VALUE)), 8);
                ui.add(content, actions, 8);
                if (!photo.isEmpty()) ui.add(content, app.components.secondary("Identify with ChatGPT", "spark",
                    () -> {
                        if (app.stylist.paired()) identify();
                        else app.connectionHelp(FLOW, this::show);
                    }), 8);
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
                field(content, "Tags", tags, 160, value -> tags = value);
                field(content, "Material", material, 40, value -> material = value);
                field(content, "Best worn in", conditions, 120, value -> conditions = value);
                checkField(content, "Patterned", patterned, value -> patterned = value);
                checkField(content, "Has a print", printed, value -> printed = value);
                field(content, "Description", description, 600, value -> description = value);
                ui.add(content, app.components.primary("Save piece", "check", () -> save(nameInput)), 12);
                ui.add(content, app.components.secondary("Back", "back", this::back), 8);
            });
        }

        private void setCover(String file) {
            discardStaged(photo);
            discardStaged(sourcePhoto);
            photo = sourcePhoto = file;
            crop = PhotoCrop.Bounds.FULL;
            photoIndex = 0;
        }

        private void identify() {
            app.hideKeyboard();
            List<String> views = new ArrayList<>();
            views.add(photo);
            views.addAll(extraPhotos);
            identifyBatch(++generation, views, 0, null, this::applyIdentification, this::identifyError);
        }

        private void identifyError(String message) {
            show();
            app.notifyUser(message);
        }

        private void applyIdentification(JSONObject result) {
            Garments.Type type = app.garments.find(result.optString("type_id"));
            if (type == null) {
                identifyError("No piece identified. Try a clearer photo or enter details.");
                return;
            }
            if (name.isEmpty()) name = type.name;
            if (color.isEmpty()) color = result.optString("color");
            if (brand.isEmpty()) brand = result.optString("brand");
            if (material.isEmpty()) material = result.optString("material");
            if (description.isEmpty()) {
                description = result.optString("description");
                patterned = patterned || result.optBoolean("patterned");
                printed = printed || result.optBoolean("printed");
            }
            if (adding && original.name.isEmpty() && category.equals(original.category)) category = type.category;
            show();
            app.notifyUser("Review the suggested details before saving.");
        }

        private void back() {
            clearForm();
            if (!adding) piece(original);
            else if (original.photo.isEmpty()) showChoice();
            else photoReady("");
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
                photo, labels, false, original.favorite, fit, warmth,
                photo.equals(sourcePhoto) ? "" : sourcePhoto, crop,
                new Wardrobe.PieceDetails(extraPhotos, Wardrobe.clean(material, 40), Wardrobe.clean(conditions, 120),
                    Wardrobe.clean(description, 600), patterned, printed));
            app.wardrobe.put(piece);
            if (!app.saveState(adding ? "Piece added" : "Piece updated")) {
                if (adding) app.wardrobe.pieces.remove(piece);
                else app.wardrobe.put(original);
                return;
            }
            if (!adding) deleteUnused(original.photo);
            deleteUnused(original.originalPhoto);
            for (String file : original.details.extraPhotos) deleteUnused(file);
            clearForm();
            app.hideKeyboard();
            if (!adding) {
                app.refresh();
                piece(piece);
            } else {
                if (!original.photo.isEmpty()) processed++;
                if (purpose == Mode.OUTFIT || purpose == Mode.BOARD) finishAdding(java.util.Collections.singletonList(piece));
                else if (processed < files.size()) photoReady("");
                else if (pieces.isEmpty()) finishAdding(java.util.Collections.singletonList(piece));
                else review();
            }
        }

        private void checkField(LinearLayout content, String label, boolean value, Consumer<Boolean> change) {
            android.widget.CheckBox check = new android.widget.CheckBox(app);
            check.setText(label);
            check.setChecked(value);
            check.setOnCheckedChangeListener((button, checked) -> change.accept(checked));
            content.addView(check, ui.match());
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
            deleteUnused(piece.photo);
            deleteUnused(piece.originalPhoto);
            for (String file : piece.details.extraPhotos) deleteUnused(file);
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
