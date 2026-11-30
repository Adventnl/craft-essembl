package com.fittingroom.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class PhotoFlow {
    private static final int CAMERA = 81, PICKER = 82;
    private final MainActivity app;
    private final Ui ui;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private String purpose = "closet";
    private boolean waiting;
    private int photoRead;
    private String temporary = "";
    private Form form;
    private Photos.Imported currentPhoto;
    private Wardrobe.Check currentCheck;
    private boolean savedPreview;

    private static final class Form {
        Wardrobe.Piece original;
        String name, category, color, brand, occasion, photo;

        Form(Wardrobe.Piece original, Photos.Imported imported) {
            this.original = original;
            name = original != null ? original.name : imported != null ? imported.name : "";
            category = original != null ? original.category : imported != null && !imported.category.isEmpty() ? imported.category : "Tops";
            color = original != null ? original.color : imported != null ? imported.color : "Ivory";
            brand = original != null ? original.brand : "";
            occasion = original != null ? original.occasion : "Everyday";
            photo = imported != null ? imported.file : original != null ? original.photo : "";
        }
    }

    PhotoFlow(MainActivity app) { this.app = app; ui = app.ui; }

    void save(Bundle out) {
        out.putString("photoPurpose", purpose);
        out.putBoolean("photoWaiting", waiting);
        savedPreview = false;
        if (app.sheetIs("photoForm") && form != null) {
            out.putString("photoScreen", "form");
            out.putString("photoOriginal", form.original == null ? null : form.original.id);
            out.putString("photoName", form.name);
            out.putString("photoCategory", form.category);
            out.putString("photoColor", form.color);
            out.putString("photoBrand", form.brand);
            out.putString("photoOccasion", form.occasion);
            out.putString("photoFile", form.photo);
        } else if (app.sheetIs("photoCheck") && currentCheck != null) {
            out.putString("photoScreen", "check");
            out.putString("photoCheckId", currentCheck.id);
            out.putString("photoFile", currentCheck.photo);
            out.putString("photoColor", currentCheck.color);
            out.putString("photoNote", currentCheck.note);
        } else if (currentPhoto != null && (app.sheetIs("photoMatch") || app.sheetIs("photoBuy"))) {
            out.putString("photoScreen", app.sheetIs("photoMatch") ? "match" : "buy");
            out.putString("photoFile", currentPhoto.file);
            out.putString("photoName", currentPhoto.name);
            out.putString("photoCategory", currentPhoto.category);
            out.putString("photoColor", currentPhoto.color);
        } else return;
        out.putString("photoTemporary", temporary);
        savedPreview = true;
    }

    void restore(Bundle state) {
        purpose = state.getString("photoPurpose", "closet");
        waiting = state.getBoolean("photoWaiting");
        if (waiting) { showChoice(); return; }
        temporary = state.getString("photoTemporary", "");
        String kind = state.getString("photoScreen", "");
        String file = state.getString("photoFile", "");
        String color = state.getString("photoColor", "Ivory");
        String category = state.getString("photoCategory", "");
        String name = state.getString("photoName", "");
        switch (kind) {
            case "form":
                Form restored = new Form(app.wardrobe.piece(state.getString("photoOriginal")), null);
                restored.name = name;
                restored.category = category;
                restored.color = color;
                restored.photo = file;
                restored.brand = state.getString("photoBrand", "");
                restored.occasion = state.getString("photoOccasion", "Everyday");
                showForm(restored);
                break;
            case "check":
                String id = state.getString("photoCheckId", Wardrobe.id());
                showCheck(new Wardrobe.Check(id, "Outfit check", file, color, state.getString("photoNote", "")),
                    temporary.isEmpty());
                break;
            case "match": matches(new Photos.Imported(file, name, category, color)); break;
            case "buy": buy(new Photos.Imported(file, name, category, color)); break;
            default: break;
        }
    }

    void destroy() {
        worker.shutdown();
        if (!savedPreview || app.isFinishing()) releaseTemporary();
    }

    void dismiss(String key) {
        if (key.equals("readingPhoto")) photoRead++;
        if (key.equals("photoForm") || key.equals("photoCheck") || key.equals("photoMatch") || key.equals("photoBuy"))
            releaseTemporary();
    }

    private void releaseTemporary() {
        app.photos.delete(temporary);
        temporary = "";
    }

    void choose(String mode) {
        if (waiting) return;
        releaseTemporary();
        photoRead++;
        purpose = mode;
        showChoice();
    }

    private void showChoice() {
        String title, detail;
        switch (purpose) {
            case "check": title = "Check your outfit"; detail = "Use a full-length photo in good light."; break;
            case "find": title = "Find similar pieces"; detail = "Use a photo of the piece you want to match."; break;
            case "buy": title = "Should I buy this?"; detail = "Compare a piece with the clothes in your wardrobe."; break;
            default: title = "Add clothes"; detail = "Photograph one piece at a time.";
        }
        app.showSheet("photoChoice", title, 0, content -> {
            content.addView(ui.body(detail));
            ui.add(content, app.primary("Take a photo", "camera", this::camera), 12);
            ui.add(content, app.secondary("Choose a photo", "photo", this::library), 8);
            if (purpose.equals("closet")) ui.add(content, app.secondary("Add without a photo", "plus", () -> edit(null, null)), 8);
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
            if (Build.VERSION.SDK_INT >= 33)
                app.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), PICKER);
            else openDocument();
            waiting = true;
        } catch (ActivityNotFoundException error) {
            try { openDocument(); waiting = true; }
            catch (ActivityNotFoundException unavailable) { app.notifyUser("Photo picker unavailable."); }
        }
    }

    private void openDocument() {
        app.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("image/*"), PICKER);
    }

    void result(int request, int result, Intent data) {
        if (request != CAMERA && request != PICKER) return;
        waiting = false;
        if (result != Activity.RESULT_OK) {
            if (request == CAMERA) CaptureProvider.file(app).delete();
            return;
        }
        Uri uri = request == CAMERA ? CaptureProvider.URI : data == null ? null : data.getData();
        if (uri == null) {
            app.notifyUser("Choose a photo and try again.");
            return;
        }
        String mode = purpose;
        int requestId = ++photoRead;
        app.showSheet("readingPhoto", "Opening photo", 0, content -> {
            ProgressBar progress = new ProgressBar(app);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38));
            p.gravity = Gravity.CENTER_HORIZONTAL;
            p.setMargins(0,ui.dp(9),0,ui.dp(14));
            content.addView(progress, p);
        });
        worker.execute(() -> {
            Photos.Imported imported = null;
            try { imported = app.photos.read(uri, request == CAMERA); }
            catch (IOException | RuntimeException ignored) {}
            finally { if (request == CAMERA) CaptureProvider.file(app).delete(); }
            Photos.Imported decoded = imported;
            app.runOnUiThread(() -> {
                if (app.isDestroyed() || requestId != photoRead || !app.sheetIs("readingPhoto")) {
                    if (decoded != null) app.photos.delete(decoded.file);
                    return;
                }
                if (decoded == null) {
                    showChoice();
                    app.notifyUser("Couldn’t open that image. Try a different photo.");
                    return;
                }
                temporary = decoded.file;
                switch (mode) {
                    case "check": showCheck(check(decoded), false); break;
                    case "find": matches(decoded); break;
                    case "buy": buy(decoded); break;
                    default: edit(null, decoded);
                }
            });
        });
    }

    void piece(Wardrobe.Piece piece, boolean catalog) {
        if (piece == null) return;
        app.showSheet("pieceDetail", piece.name, 1, content -> {
            content.addView(app.image(piece.asset, piece.photo, 196, false), ui.match());
            ui.add(content, ui.body(piece.category + "  ·  " + piece.color + "  ·  " + piece.occasion), 8);
            if (!piece.brand.isEmpty()) ui.add(content, ui.body(piece.brand), 5);
            if (catalog) {
                ui.add(content, app.primary("Add to wardrobe", "plus", () -> {
                    Wardrobe.Piece existing = app.wardrobe.piece(piece.id);
                    app.wardrobe.put(piece.copy(false, existing != null && existing.favorite));
                    if (app.saveState("Piece added")) { releaseTemporary(); app.screens.newPiece(); }
                }), 13);
                ui.add(content, app.secondary("Style this piece", "spark", () -> { releaseTemporary(); app.studio.openIdeas(piece.id); }), 8);
            } else {
                LinearLayout first = ui.row();
                ui.equal(first, app.primary("Style this piece", "spark", () -> app.studio.openIdeas(piece.id)),
                    app.secondary(piece.favorite ? "Unfavorite" : "Favorite", piece.favorite ? "heartFill" : "heart", () -> {
                        Wardrobe.Piece updated = piece.copy(piece.sample, !piece.favorite);
                        app.wardrobe.put(updated);
                        if (app.saveState(piece.favorite ? "Favorite removed" : "Piece favorited")) piece(updated, false);
                    }), 8);
                ui.add(content, first, 12);
                LinearLayout second = ui.row();
                ui.equal(second, app.secondary("Edit details", null, () -> edit(piece, null)),
                    ui.button("Remove", "trash", ui.white, ui.danger, false, () -> remove(piece)), 8);
                ui.add(content, second, 8);
            }
        });
    }

    private void remove(Wardrobe.Piece piece) {
        app.confirm("Remove this piece?", "It will also be removed from saved outfits.", "Remove piece", () -> {
            app.wardrobe.remove(piece);
            if (!app.saveState("Piece removed")) return;
            app.studio.removeEverywhere(piece.id);
            app.photos.delete(piece.photo);
            app.closeSheet();
            app.refresh();
        });
    }

    private void edit(Wardrobe.Piece original, Photos.Imported imported) { showForm(new Form(original, imported)); }

    private void showForm(Form model) {
        form = model;
        Wardrobe.Piece original = model.original;
        String asset = original == null ? "" : original.asset;
        app.showSheet("photoForm", original == null ? "New wardrobe piece" : "Edit piece", 1, content -> {
            if (!asset.isEmpty() || !form.photo.isEmpty()) content.addView(app.image(asset, form.photo, 147, false), ui.match());
            ui.add(content, ui.text("Name", 13, 680, ui.ink), 12);
            EditText name = ui.input("Piece name", form.name, 60);
            app.watch(name, value -> form.name = value);
            ui.add(content, name, 6);
            LinearLayout selections = ui.row();
            ui.equal(selections, field("Category", form.category, Wardrobe.CATEGORIES, value -> form.category = value),
                field("Color", form.color, Wardrobe.COLORS, value -> form.color = value), 8);
            ui.add(content, selections, 10);
            ui.add(content, field("Occasion", form.occasion, Wardrobe.OCCASIONS, value -> form.occasion = value), 10);
            ui.add(content, ui.text("Brand", 13, 680, ui.ink), 10);
            EditText brand = ui.input("Optional", form.brand, 40);
            app.watch(brand, value -> form.brand = value);
            ui.add(content, brand, 6);
            ui.add(content, app.primary("Save piece", "check", () -> savePiece(name)), 12);
        });
    }

    private LinearLayout field(String label, String value, List<String> values, Consumer<String> change) {
        LinearLayout column = ui.column();
        column.addView(ui.text(label, 13, 680, ui.ink));
        android.widget.FrameLayout holder = new android.widget.FrameLayout(app);
        updateChoice(holder, value, values, change);
        ui.add(column, holder, 6);
        return column;
    }

    private void updateChoice(android.widget.FrameLayout holder, String value, List<String> values, Consumer<String> change) {
        holder.removeAllViews();
        View button = app.choice(value, values, selected -> {
            change.accept(selected);
            updateChoice(holder, selected, values, change);
            Motion.pop(holder);
        });
        holder.addView(button, new android.widget.FrameLayout.LayoutParams(-1,-2));
    }

    private void savePiece(EditText nameInput) {
        String name = Wardrobe.clean(form.name, 60);
        if (name.isEmpty()) {
            nameInput.setError("Enter a piece name");
            Motion.reject(nameInput, ui.dp(5));
            nameInput.requestFocus();
            return;
        }
        Wardrobe.Piece old = form.original;
        Wardrobe.Piece next = new Wardrobe.Piece(old == null ? Wardrobe.id() : old.id, name, form.category, form.color,
            form.occasion, Wardrobe.clean(form.brand, 40), old == null ? "" : old.asset, form.photo,
            old == null ? new ArrayList<>() : old.tags, old != null && old.sample, old != null && old.favorite);
        app.wardrobe.put(next);
        if (!app.saveState(old == null ? "Piece added" : "Piece updated")) return;
        temporary = "";
        app.screens.newPiece();
    }

    private static Wardrobe.Check check(Photos.Imported photo) {
        boolean neutral = photo.color.equals("Black") || photo.color.equals("Ivory") || photo.color.equals("Gray") || photo.color.equals("Beige");
        String tip = neutral
            ? "Try one accent color or a contrasting texture, such as denim, suede, or a ribbed knit."
            : "Repeat the " + photo.color.toLowerCase(Locale.ROOT) + " in a small detail, or ground it with one neutral piece.";
        return new Wardrobe.Check(Wardrobe.id(), "Outfit check", photo.file, photo.color, tip);
    }

    void showCheck(Wardrobe.Check check, boolean saved) {
        currentCheck = check;
        app.showSheet("photoCheck", check.name, 1, content -> {
            content.addView(app.image("", check.photo, 218, false), ui.match());
            ui.add(content, ui.text("Dominant color · " + check.color, 13, 700, ui.olive), 11);
            ui.add(content, ui.body(check.note), 7);
            if (saved) ui.add(content, app.secondary("Delete check", "trash", () -> app.confirm("Delete this check?", "", "Delete check", () -> {
                app.wardrobe.checks.removeIf(existing -> existing.id.equals(check.id));
                if (app.saveState("Check deleted")) {
                    app.photos.delete(check.photo);
                    app.closeSheet();
                    app.refresh();
                }
            })), 11);
            else ui.add(content, app.primary("Save outfit check", "check", () -> {
                app.wardrobe.checks.add(0, check);
                if (app.saveState("Outfit check saved")) {
                    temporary = "";
                    app.screens.section = "Checks";
                    app.navigate(1);
                }
            }), 12);
        });
    }

    private void matches(Photos.Imported photo) {
        currentPhoto = photo;
        List<Wardrobe.Piece> matches = new ArrayList<>(Wardrobe.CATALOG);
        matches.sort(Comparator.comparingInt(piece -> -photoScore(photo, piece)));
        app.showSheet("photoMatch", "Similar pieces", 1, content -> {
            content.addView(app.image("", photo.file, 117, false), ui.match());
            ui.add(content, ui.body("Sample matches for " + photo.color.toLowerCase(Locale.ROOT) +
                (photo.category.isEmpty() ? " tones." : " " + photo.category.toLowerCase(Locale.ROOT) + ".")), 10);
            LinearLayout grid = ui.column();
            ui.add(content, grid, 10);
            app.grid(grid, matches.subList(0, 6), 3, item ->
                app.product(item, false, 85, () -> { releaseTemporary(); piece(item, true); }), true);
        });
    }

    private void buy(Photos.Imported photo) {
        currentPhoto = photo;
        List<Wardrobe.Piece> companions = new ArrayList<>();
        for (Wardrobe.Piece piece : app.wardrobe.forStyling(""))
            if (!piece.category.equals(photo.category) && (piece.color.equals(photo.color) ||
                piece.color.equals("Black") || piece.color.equals("Ivory") || piece.color.equals("Beige")))
                companions.add(piece);
        app.showSheet("photoBuy", "Wardrobe match", 1, content -> {
            content.addView(app.image("", photo.file, 155, false), ui.match());
            ui.add(content, ui.text("Dominant color · " + photo.color, 13, 700, ui.olive), 10);
            if (companions.isEmpty()) ui.add(content, ui.body("Add a few pieces to your wardrobe to compare this color."), 7);
            else {
                ui.add(content, ui.body("Try this color with one of these pieces."), 7);
                LinearLayout grid = ui.column();
                ui.add(content, grid, 10);
                app.grid(grid, companions.subList(0, Math.min(companions.size(), 6)), 3, item ->
                    app.product(item, false, 85, () -> { releaseTemporary(); piece(item, false); }), true);
            }
        });
    }

    private static int photoScore(Photos.Imported photo, Wardrobe.Piece piece) {
        return (piece.color.equals(photo.color) ? 3 : 0) + (piece.category.equals(photo.category) ? 5 : 0);
    }
}
