package com.fittingroom.android;

import android.content.Context;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

final class Wardrobe {
    static final List<String> CATEGORIES = Arrays.asList("Tops", "Bottoms", "Outerwear", "Shoes", "Headwear", "Accessories", "One-pieces", "Intimates");
    static final List<String> CLOTHING = Arrays.asList("Tops", "Bottoms", "Outerwear", "Shoes", "One-pieces");
    static final List<String> OCCASIONS = Arrays.asList("Everyday", "Work", "Evening", "Outdoors", "Exercise", "Travel", "Events");
    static final List<String> FITS = Arrays.asList("Regular", "Relaxed", "Oversized", "Slim", "Tailored");
    static final List<String> WARMTH = Arrays.asList("All-season", "Lightweight", "Warm");

    static final class PieceDetails {
        static final PieceDetails EMPTY = new PieceDetails(java.util.Collections.emptyList(), "", "", "", false, false);
        final List<String> extraPhotos;
        final String material, conditions, description;
        final boolean patterned, printed;

        PieceDetails(List<String> extraPhotos, String material, String conditions, String description, boolean patterned, boolean printed) {
            this.extraPhotos = java.util.Collections.unmodifiableList(new ArrayList<>(extraPhotos));
            this.material = material;
            this.conditions = conditions;
            this.description = description;
            this.patterned = patterned;
            this.printed = printed;
        }

        static PieceDetails read(JSONObject json) {
            if (json == null) return EMPTY;
            List<String> photos = strings(json.optJSONArray("extraPhotos"));
            String legacyBack = json.optString("backPhoto");
            if (!legacyBack.isEmpty() && !photos.contains(legacyBack)) photos.add(0, legacyBack);
            return new PieceDetails(photos, json.optString("material"), json.optString("conditions"),
                json.optString("description"), json.optBoolean("patterned"), json.optBoolean("printed"));
        }

        JSONObject json() throws JSONException {
            return new JSONObject().put("extraPhotos", new JSONArray(extraPhotos)).put("material", material).put("conditions", conditions)
                .put("description", description).put("patterned", patterned).put("printed", printed);
        }
    }

    static final class Piece {
        final String id, name, category, color, occasion, brand, asset, photo, fit, warmth;
        final String originalPhoto;
        final PhotoCrop.Bounds crop;
        final PieceDetails details;
        final List<String> tags;
        final boolean sample, favorite;

        Piece(String id, String name, String category, String color, String occasion, String brand,
              String asset, String photo, List<String> tags, boolean sample, boolean favorite) {
            this(id, name, category, color, occasion, brand, asset, photo, tags, sample, favorite, "", "All-season");
        }

        Piece(String id, String name, String category, String color, String occasion, String brand,
              String asset, String photo, List<String> tags, boolean sample, boolean favorite, String fit, String warmth) {
            this(id, name, category, color, occasion, brand, asset, photo, tags, sample, favorite, fit, warmth,
                "", PhotoCrop.Bounds.FULL);
        }

        Piece(String id, String name, String category, String color, String occasion, String brand,
              String asset, String photo, List<String> tags, boolean sample, boolean favorite, String fit, String warmth,
              String originalPhoto, PhotoCrop.Bounds crop) {
            this(id, name, category, color, occasion, brand, asset, photo, tags, sample, favorite,
                fit, warmth, originalPhoto, crop, PieceDetails.EMPTY);
        }

        Piece(String id, String name, String category, String color, String occasion, String brand,
              String asset, String photo, List<String> tags, boolean sample, boolean favorite, String fit, String warmth,
              String originalPhoto, PhotoCrop.Bounds crop, PieceDetails details) {
            this.details = details;
            this.originalPhoto = originalPhoto;
            this.crop = crop;
            this.id = id;
            this.name = name;
            this.category = category;
            this.color = color;
            this.occasion = occasion;
            this.brand = brand;
            this.asset = asset;
            this.photo = photo;
            this.tags = tags;
            this.sample = sample;
            this.favorite = favorite;
            this.fit = fit;
            this.warmth = warmth;
        }

        Piece(JSONObject j) {
            this(j.optString("id"), j.optString("name"), option(j.optString("category"), CATEGORIES),
                j.optString("color", "Ivory"), option(j.optString("occasion"), OCCASIONS),
                j.optString("brand"), j.optString("asset"), j.optString("photo"), strings(j.optJSONArray("tags")),
                j.optBoolean("sample"), j.optBoolean("favorite"), j.optString("fit"), j.optString("warmth", "All-season"),
                j.optString("originalPhoto"), PhotoCrop.Bounds.read(j.optJSONObject("crop")), PieceDetails.read(j.optJSONObject("details")));
        }

        Piece copy(boolean sample, boolean favorite) {
            return new Piece(id, name, category, color, occasion, brand, asset, photo, tags, sample, favorite, fit, warmth, originalPhoto, crop, details);
        }

        JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("name", name).put("category", category).put("color", color)
                .put("occasion", occasion).put("brand", brand).put("asset", asset).put("photo", photo)
                .put("tags", new JSONArray(tags)).put("sample", sample).put("favorite", favorite)
                .put("fit", fit).put("warmth", warmth).put("originalPhoto", originalPhoto).put("crop", crop.json()).put("details", details.json());
        }
    }

    static final class Slot {
        final String id;
        final float x, y, w, h;

        Slot(String id, float x, float y, float w, float h) {
            this.id = id;
            this.w = limit(w, BoardRules.MIN_PIECE_SIZE, BoardRules.MAX_PIECE_SIZE);
            this.h = limit(h, BoardRules.MIN_PIECE_SIZE, BoardRules.MAX_PIECE_SIZE);
            this.x = limit(x, this.w / 2, 100 - this.w / 2);
            this.y = limit(y, this.h / 2, 100 - this.h / 2);
        }

        Slot(String id, float[] bounds) {
            this(id, bounds[0], bounds[1], bounds[2], bounds[3]);
        }

        Slot(JSONObject j) {
            this(j.optString("id"), (float) j.optDouble("x", BoardRules.SLOT_DEFAULTS[0]),
                (float) j.optDouble("y", BoardRules.SLOT_DEFAULTS[1]),
                (float) j.optDouble("w", BoardRules.SLOT_DEFAULTS[2]),
                (float) j.optDouble("h", BoardRules.SLOT_DEFAULTS[3]));
        }

        Slot move(float x, float y) { return new Slot(id, x, y, w, h); }
        Slot withId(String replacement) { return new Slot(replacement, x, y, w, h); }

        Slot scale(float by, float x, float y) {
            float factor = limit(by, BoardRules.MIN_PIECE_SIZE / Math.min(w, h), BoardRules.MAX_PIECE_SIZE / Math.max(w, h));
            return new Slot(id, x, y, w * factor, h * factor);
        }

        JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("x", x).put("y", y).put("w", w).put("h", h);
        }
    }

    static final class Outfit {
        final String id, name, occasion;
        final List<Slot> layout;

        Outfit(String id, String name, String occasion, List<Slot> layout) {
            this.id = id;
            this.name = name;
            this.occasion = occasion;
            this.layout = new ArrayList<>(layout);
        }

        Outfit(JSONObject j) {
            this(j.optString("id"), j.optString("name"), option(j.optString("occasion"), OCCASIONS),
                decode(j.optJSONArray("layout"), Slot::new));
        }

        JSONObject json() throws JSONException {
            JSONArray slots = new JSONArray();
            for (Slot slot : layout) slots.put(slot.json());
            return new JSONObject().put("id", id).put("name", name).put("occasion", occasion).put("layout", slots);
        }
    }

    static final class Check {
        final String id, name, photo, color, note;

        Check(String id, String name, String photo, String color, String note) {
            this.id = id;
            this.name = name;
            this.photo = photo;
            this.color = color;
            this.note = note;
        }

        Check(JSONObject j) {
            this(j.optString("id"), j.optString("name"), j.optString("photo"), j.optString("color"), j.optString("note"));
        }

        JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("name", name).put("photo", photo).put("color", color).put("note", note);
        }
    }

    static final class Profile {
        final Set<String> styles = new LinkedHashSet<>();
        final Set<String> brands = new LinkedHashSet<>();
        final Set<String> occasions = new LinkedHashSet<>();
        final Map<Integer, Integer> votes = new HashMap<>();
        final Map<Integer, String> voteReasons = new HashMap<>();
        final Set<String> colors = new LinkedHashSet<>(), fits = new LinkedHashSet<>(),
            silhouettes = new LinkedHashSet<>(), avoids = new LinkedHashSet<>(), starters = new LinkedHashSet<>();
        final Set<Integer> seenLooks = new LinkedHashSet<>();
        String climate = "";
        int setupStep;
        boolean complete;

        Profile() {}
        Profile(JSONObject j, int voteCount) {
            styles.addAll(strings(j.optJSONArray("styles")));
            brands.addAll(strings(j.optJSONArray("brands")));
            occasions.addAll(strings(j.optJSONArray("occasions")));
            JSONObject answers = j.optJSONObject("votes");
            if (answers != null) for (int i = 0; i < voteCount; i++) {
                int vote = answers.optInt(String.valueOf(i));
                if (vote == -1 || vote == 1) votes.put(i, vote);
            }
            JSONObject reasons = j.optJSONObject("voteReasons");
            if (reasons != null) for (int index : votes.keySet()) {
                String reason = reasons.optString(String.valueOf(index));
                if (!reason.isEmpty()) voteReasons.put(index, reason);
            }
            colors.addAll(strings(j.optJSONArray("colors")));
            fits.addAll(strings(j.optJSONArray("fits")));
            silhouettes.addAll(strings(j.optJSONArray("silhouettes")));
            avoids.addAll(strings(j.optJSONArray("avoids")));
            starters.addAll(strings(j.optJSONArray("starters")));
            JSONArray seen = j.optJSONArray("seenLooks");
            if (seen != null) for (int i = 0; i < seen.length(); i++) {
                int index = seen.optInt(i, -1);
                if (index >= 0 && index < voteCount) seenLooks.add(index);
            }
            climate = j.optString("climate");
            setupStep = j.optInt("setupStep");
            complete = j.optBoolean("complete");
        }

        JSONObject json() throws JSONException {
            JSONObject answers = new JSONObject(), reasons = new JSONObject();
            for (Map.Entry<Integer, Integer> vote : votes.entrySet()) answers.put(vote.getKey().toString(), vote.getValue());
            for (Map.Entry<Integer, String> reason : voteReasons.entrySet()) reasons.put(reason.getKey().toString(), reason.getValue());
            return new JSONObject().put("styles", new JSONArray(styles)).put("brands", new JSONArray(brands))
                .put("occasions", new JSONArray(occasions)).put("votes", answers).put("voteReasons", reasons)
                .put("colors", new JSONArray(colors)).put("fits", new JSONArray(fits)).put("climate", climate)
                .put("silhouettes", new JSONArray(silhouettes)).put("avoids", new JSONArray(avoids))
                .put("starters", new JSONArray(starters)).put("seenLooks", new JSONArray(seenLooks))
                .put("setupStep", setupStep).put("complete", complete);
        }

        String occasion() { return occasions.isEmpty() ? "Everyday" : occasions.iterator().next(); }
    }

    final SampleCatalog samples;
    private String pinned = "";
    private final AtomicFile file;
    private boolean readable = true;
    private JSONObject committed;
    List<Piece> pieces = new ArrayList<>();
    List<Outfit> outfits = new ArrayList<>();
    List<Check> checks = new ArrayList<>();
    Profile profile = new Profile();
    StyleMemory memory = new StyleMemory();

    Wardrobe(Context context) {
        samples = new SampleCatalog(context.getAssets());
        file = new AtomicFile(new File(context.getFilesDir(), "wardrobe.json"));
        try {
            committed = snapshot();
            JSONObject disk = new JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
            if (disk.optJSONArray("pieces") == null) throw new JSONException("Missing wardrobe");
            restore(disk);
            committed = disk;
        } catch (FileNotFoundException missing) {
            readable = !file.getBaseFile().exists();
        } catch (IOException | JSONException e) {
            readable = false;
        }
    }

    boolean readable() { return readable; }

    boolean save() {
        FileOutputStream stream = null;
        try {
            if (!readable) throw new IOException("Wardrobe could not be opened");
            JSONObject next = snapshot();
            stream = file.startWrite();
            stream.write(next.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(stream);
            committed = next;
            return true;
        } catch (IOException | JSONException e) {
            if (stream != null) file.failWrite(stream);
            if (committed != null) restore(committed);
            return false;
        }
    }

    private JSONObject snapshot() throws JSONException {
        JSONArray clothes = new JSONArray(), looks = new JSONArray(), feedback = new JSONArray();
        for (Piece piece : pieces) clothes.put(piece.json());
        for (Outfit outfit : outfits) looks.put(outfit.json());
        for (Check check : checks) feedback.put(check.json());
        return new JSONObject().put("pieces", clothes).put("outfits", looks).put("checks", feedback).put("profile", profile.json()).put("styleFeedback", memory.json()).put("wearHistory", memory.wearJson())
            .put("swapHistory", memory.swapJson()).put("pinned", pinned);
    }

    private void restore(JSONObject j) {
        pieces = decode(j.optJSONArray("pieces"), Piece::new);
        outfits = decode(j.optJSONArray("outfits"), Outfit::new);
        checks = decode(j.optJSONArray("checks"), Check::new);
        memory = new StyleMemory(j.optJSONArray("styleFeedback"), j.optJSONArray("wearHistory"), j.optJSONArray("swapHistory"));
        pinned = j.optString("pinned");
        profile = new Profile(j.optJSONObject("profile") == null ? new JSONObject() : j.optJSONObject("profile"), samples.looks.size());
    }

    Piece piece(String id) {
        Piece owned = findStored(id);
        return owned == null ? samples.piece(id) : owned;
    }

    private Piece findStored(String id) {
        for (Piece piece : pieces) if (piece.id.equals(id)) return piece;
        return null;
    }

    Piece owned(String id) {
        Piece piece = findStored(id);
        return piece == null || piece.sample ? null : piece;
    }

    String pin() { return owned(pinned) == null ? "" : pinned; }
    void pin(String id) { pinned = owned(id) == null ? "" : id; }

    static boolean clothing(Piece piece) { return CLOTHING.contains(piece.category); }

    List<Piece> resolveOwned(List<Piece> references) {
        List<Piece> current = new ArrayList<>();
        for (Piece reference : references) {
            Piece piece = owned(reference.id);
            if (piece == null) return java.util.Collections.emptyList();
            current.add(piece);
        }
        return current;
    }

    void put(Piece piece) {
        for (int i = 0; i < pieces.size(); i++) {
            if (pieces.get(i).id.equals(piece.id)) { pieces.set(i, piece); return; }
        }
        pieces.add(0, piece);
    }

    void put(Outfit outfit) {
        outfits.removeIf(existing -> existing.id.equals(outfit.id));
        outfits.add(0, outfit);
    }

    void remove(Piece piece) {
        pieces.removeIf(current -> current.id.equals(piece.id));
        if (pinned.equals(piece.id)) pinned = "";
        for (Outfit outfit : outfits) outfit.layout.removeIf(slot -> slot.id.equals(piece.id));
        outfits.removeIf(outfit -> outfit.layout.isEmpty());
    }

    static Slot first(Piece piece) {
        return new Slot(piece.id, rank(piece) == 0 ? BoardRules.FIRST_UPPER : BoardRules.FIRST_OTHER);
    }

    static List<Slot> arrange(List<Piece> pieces) {
        List<Piece> ordered = new ArrayList<>(pieces);
        ordered.sort(Comparator.comparingInt(Wardrobe::rank));
        List<Slot> result = new ArrayList<>();
        int count = ordered.size();
        if (count == 0) return result;
        if (count == 1) { result.add(first(ordered.get(0))); return result; }
        if (count == 2) {
            result.add(new Slot(ordered.get(0).id, BoardRules.FIRST_UPPER));
            result.add(new Slot(ordered.get(1).id, BoardRules.FIRST_OTHER));
            return result;
        }
        if (count > BoardRules.ARRANGEMENT_SLOTS.length) {
            int columns = BoardRules.GRID_COLUMNS;
            int rows = (count + columns - 1) / columns;
            for (int i = 0; i < count; i++)
                result.add(new Slot(ordered.get(i).id, (i % columns + .5f) * 100 / columns, (i / columns + .5f) * 100 / rows,
                    (float) BoardRules.GRID_WIDTH / columns, (float) BoardRules.GRID_HEIGHT / rows));
            return result;
        }
        boolean bottoms = ordered.stream().anyMatch(piece -> rank(piece) == 1);
        boolean clothes = ordered.stream().anyMatch(piece -> rank(piece) < 2);
        boolean[] free = new boolean[BoardRules.ARRANGEMENT_SLOTS.length];
        Arrays.fill(free, true);
        int[] assigned = new int[count];
        for (int i = 0; i < count; i++) {
            int role = rank(ordered.get(i));
            int preferred;
            switch (role) {
                case 0: preferred = free[0] ? 0 : !bottoms && free[1] ? 1 : 3; break;
                case 1: preferred = 1; break;
                case 2: preferred = 2; break;
                default: preferred = clothes ? (!bottoms && free[1] ? 1 : 4) : -1;
            }
            if (preferred == -1 || !free[preferred]) {
                preferred = 0;
                while (!free[preferred]) preferred++;
            }
            assigned[i] = preferred;
            free[preferred] = false;
        }
        for (int i = 0; i < count; i++) {
            Piece piece = ordered.get(i);
            boolean shifted = assigned[i] == 1 && rank(piece) == 1 && !free[3];
            result.add(new Slot(piece.id, shifted ? BoardRules.LAYERED_BOTTOM : BoardRules.ARRANGEMENT_SLOTS[assigned[i]]));
        }
        return result;
    }

    private static int rank(Piece piece) {
        switch (piece.category) {
            case "Tops": case "Outerwear": case "One-pieces": return 0;
            case "Bottoms": return 1;
            case "Shoes": return 2;
            default: return 3;
        }
    }

    private static <T> List<T> decode(JSONArray array, Function<JSONObject, T> mapper) {
        List<T> entries = new ArrayList<>();
        if (array != null) for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object != null) entries.add(mapper.apply(object));
        }
        return entries;
    }

    private static List<String> strings(JSONArray array) {
        List<String> list = new ArrayList<>();
        if (array != null) for (int i = 0; i < array.length(); i++) {
            String value = array.optString(i);
            if (!value.isEmpty()) list.add(value);
        }
        return list;
    }

    boolean usesPhoto(String file) {
        return pieces.stream().anyMatch(piece -> piece.photo.equals(file) || piece.originalPhoto.equals(file) || piece.details.extraPhotos.contains(file))
            || checks.stream().anyMatch(check -> check.photo.equals(file));
    }

    static String clean(String value, int max) {
        String text = value.trim().replaceAll("[\\s\\p{Z}]+", " ").trim();
        if (text.length() <= max) return text;
        return text.substring(0, Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max).trim();
    }

    static String option(String value, List<String> options) { return options.contains(value) ? value : options.get(0); }
    static String id() { return UUID.randomUUID().toString(); }
    static float limit(float value, float low, float high) { return Math.max(low, Math.min(high, value)); }
}
