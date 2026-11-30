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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

final class Wardrobe {
    static final List<String> CATEGORIES = Arrays.asList("Tops", "Bottoms", "Outerwear", "Shoes", "Headwear", "Accessories");
    static final List<String> COLORS = Arrays.asList("Ivory", "Black", "Blue", "Olive", "Brown", "Beige", "Burgundy", "Gray");
    static final List<String> OCCASIONS = Arrays.asList("Everyday", "Work", "Evening", "Outdoors");
    static final List<String> STYLES = Arrays.asList("Minimal", "Classic", "Streetwear", "Soft tailoring", "Vintage", "Sporty");
    static final List<String> BRANDS = Arrays.asList("Acne Studios", "Adidas", "A.P.C.", "Arket", "ASOS", "Carhartt WIP",
        "COS", "Everlane", "Ganni", "Levi’s", "Mango", "Massimo Dutti", "New Balance", "Nike", "Patagonia", "Uniqlo", "Zara");
    static final int[][] VOTE_LOOKS = {{2,3,4}, {1,7,3,4}, {2,8,9,5}, {7,3,4}, {2,3,9,6}, {1,2,8,4}};
    static final List<Piece> CATALOG = Arrays.asList(
        sample(1, "Canvas chore jacket", "Outerwear", "Black", "Outdoors", "jacket", "Vintage", "Streetwear"),
        sample(2, "Ribbed crewneck", "Tops", "Ivory", "Everyday", "sweater", "Minimal", "Classic"),
        sample(3, "Straight-leg jeans", "Bottoms", "Blue", "Everyday", "jeans", "Classic", "Vintage", "Streetwear"),
        sample(4, "Suede trainers", "Shoes", "Ivory", "Everyday", "sneakers", "Sporty", "Minimal", "Streetwear"),
        sample(5, "Leather shoulder bag", "Accessories", "Brown", "Work", "bag", "Classic", "Vintage"),
        sample(6, "Leather strap watch", "Accessories", "Brown", "Work", "watch", "Classic", "Soft tailoring"),
        sample(7, "Washed cotton tee", "Tops", "Burgundy", "Everyday", "tee", "Streetwear", "Sporty", "Vintage"),
        sample(8, "Pleated trousers", "Bottoms", "Beige", "Work", "trousers", "Soft tailoring", "Minimal", "Classic"),
        sample(9, "Penny loafers", "Shoes", "Brown", "Evening", "loafers", "Classic", "Soft tailoring", "Vintage"));
    private static final List<String> CORE = Arrays.asList("Tops", "Bottoms", "Shoes");
    private static final Set<String> NEUTRALS = new HashSet<>(Arrays.asList("Ivory", "Black", "Blue", "Beige", "Gray"));

    static final class Piece {
        final String id, name, category, color, occasion, brand, asset, photo;
        final List<String> tags;
        final boolean sample, favorite;

        Piece(String id, String name, String category, String color, String occasion, String brand,
              String asset, String photo, List<String> tags, boolean sample, boolean favorite) {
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
        }

        Piece(JSONObject j) {
            this(j.optString("id"), j.optString("name"), option(j.optString("category"), CATEGORIES),
                option(j.optString("color"), COLORS), option(j.optString("occasion"), OCCASIONS),
                j.optString("brand"), j.optString("asset"), j.optString("photo"), strings(j.optJSONArray("tags")),
                j.optBoolean("sample"), j.optBoolean("favorite"));
        }

        Piece copy(boolean sample, boolean favorite) {
            return new Piece(id, name, category, color, occasion, brand, asset, photo, tags, sample, favorite);
        }

        JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("name", name).put("category", category).put("color", color)
                .put("occasion", occasion).put("brand", brand).put("asset", asset).put("photo", photo)
                .put("tags", new JSONArray(tags)).put("sample", sample).put("favorite", favorite);
        }
    }

    static final class Slot {
        final String id;
        final float x, y, w, h;

        Slot(String id, float x, float y, float w, float h) {
            this.id = id;
            this.w = limit(w, 8, 90);
            this.h = limit(h, 8, 90);
            this.x = limit(x, this.w / 2, 100 - this.w / 2);
            this.y = limit(y, this.h / 2, 100 - this.h / 2);
        }

        Slot(JSONObject j) {
            this(j.optString("id"), (float) j.optDouble("x", 50), (float) j.optDouble("y", 50),
                (float) j.optDouble("w", 46), (float) j.optDouble("h", 48));
        }

        Slot move(float x, float y) { return new Slot(id, x, y, w, h); }
        Slot withId(String replacement) { return new Slot(replacement, x, y, w, h); }

        Slot scale(float by, float x, float y) {
            float factor = limit(by, 8 / Math.min(w, h), 90 / Math.max(w, h));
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
        boolean complete;

        Profile() {}
        Profile(Profile source) {
            styles.addAll(source.styles);
            brands.addAll(source.brands);
            occasions.addAll(source.occasions);
            votes.putAll(source.votes);
            complete = source.complete;
        }

        Profile(JSONObject j) {
            styles.addAll(strings(j.optJSONArray("styles")));
            brands.addAll(strings(j.optJSONArray("brands")));
            occasions.addAll(strings(j.optJSONArray("occasions")));
            JSONObject answers = j.optJSONObject("votes");
            if (answers != null) for (int i = 0; i < VOTE_LOOKS.length; i++) {
                int vote = answers.optInt(String.valueOf(i));
                if (vote == -1 || vote == 1) votes.put(i, vote);
            }
            complete = j.optBoolean("complete");
        }

        JSONObject json() throws JSONException {
            JSONObject answers = new JSONObject();
            for (Map.Entry<Integer, Integer> vote : votes.entrySet()) answers.put(vote.getKey().toString(), vote.getValue());
            return new JSONObject().put("styles", new JSONArray(styles)).put("brands", new JSONArray(brands))
                .put("occasions", new JSONArray(occasions)).put("votes", answers).put("complete", complete);
        }

        String occasion() { return occasions.isEmpty() ? "Everyday" : occasions.iterator().next(); }
    }

    private final AtomicFile file;
    private boolean readable = true;
    private JSONObject committed;
    List<Piece> pieces = new ArrayList<>(CATALOG);
    List<Outfit> outfits = new ArrayList<>();
    List<Check> checks = new ArrayList<>();
    Profile profile = new Profile();

    Wardrobe(Context context) {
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
        return new JSONObject().put("pieces", clothes).put("outfits", looks).put("checks", feedback).put("profile", profile.json());
    }

    private void restore(JSONObject j) {
        pieces = decode(j.optJSONArray("pieces"), Piece::new);
        outfits = decode(j.optJSONArray("outfits"), Outfit::new);
        checks = decode(j.optJSONArray("checks"), Check::new);
        profile = new Profile(j.optJSONObject("profile") == null ? new JSONObject() : j.optJSONObject("profile"));
    }

    Piece piece(String id) {
        for (Piece piece : pieces) if (piece.id.equals(id)) return piece;
        for (Piece piece : CATALOG) if (piece.id.equals(id)) return piece;
        return null;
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
        for (Outfit outfit : outfits) outfit.layout.removeIf(slot -> slot.id.equals(piece.id));
        outfits.removeIf(outfit -> outfit.layout.isEmpty());
    }

    List<Piece> forStyling(String pin) {
        List<Piece> owned = new ArrayList<>();
        for (Piece piece : pieces) if (!piece.sample) owned.add(piece);
        Piece pinned = piece(pin);
        return owned.isEmpty() || (pinned != null && pinned.sample) ? pieces : owned;
    }

    List<List<Piece>> ideas(String occasion, boolean cool, String pin) {
        Piece pinned = piece(pin);
        List<Piece> available = new ArrayList<>(forStyling(pin));
        if (pinned != null && !available.contains(pinned)) available.add(pinned);
        List<String> roles = new ArrayList<>(CORE);
        if (cool) roles.add("Outerwear");
        if (pinned != null && !roles.contains(pinned.category)) roles.add(pinned.category);

        List<Match> matches = new ArrayList<>();
        matches.add(new Match(new ArrayList<>(), 0));
        for (String role : roles) {
            List<Piece> pool = new ArrayList<>();
            if (pinned != null && role.equals(pinned.category)) pool.add(pinned);
            else for (Piece piece : available) if (piece.category.equals(role)) pool.add(piece);
            pool.sort(Comparator.comparingDouble(piece -> -score(piece, occasion)));
            if (pool.isEmpty()) continue;

            List<Match> next = new ArrayList<>();
            for (Match entry : matches) for (Piece piece : pool.subList(0, Math.min(7, pool.size()))) {
                boolean clash = !NEUTRALS.contains(piece.color) && entry.pieces.stream()
                    .anyMatch(other -> !NEUTRALS.contains(other.color) && !other.color.equals(piece.color));
                List<Piece> combined = new ArrayList<>(entry.pieces);
                combined.add(piece);
                next.add(new Match(combined, entry.score + score(piece, occasion) - (clash ? 2 : 0)));
            }
            next.sort(Comparator.comparingDouble(match -> -match.score));
            matches = next.subList(0, Math.min(24, next.size()));
        }

        List<List<Piece>> results = new ArrayList<>();
        for (Match match : matches) if (!match.pieces.isEmpty() && results.size() < 20) results.add(match.pieces);
        return results;
    }

    private static final class Match {
        final List<Piece> pieces;
        final double score;
        Match(List<Piece> pieces, double score) { this.pieces = pieces; this.score = score; }
    }

    private double score(Piece piece, String occasion) {
        double score = piece.occasion.equals(occasion) ? 3 : piece.occasion.equals("Everyday") ? 1 : -1;
        if (piece.favorite) score += 1;
        if (profile.brands.contains(piece.brand)) score += 2;
        for (String tag : piece.tags) if (profile.styles.contains(tag)) score += 2.5;
        for (Map.Entry<Integer, Integer> entry : profile.votes.entrySet()) {
            for (int index : VOTE_LOOKS[entry.getKey()]) {
                Piece votePiece = CATALOG.get(index - 1);
                if (votePiece.color.equals(piece.color)) score += entry.getValue() * .2;
                for (String tag : votePiece.tags) if (piece.tags.contains(tag)) score += entry.getValue() * .35;
            }
        }
        return score;
    }

    static String name(List<Piece> look, String occasion) {
        Piece top = null, bottom = null;
        for (Piece piece : look) {
            if (piece.category.equals("Tops")) top = piece;
            if (piece.category.equals("Bottoms")) bottom = piece;
        }
        if (top == null || bottom == null) return occasion + " layers";
        String leading = bottom.name.toLowerCase(Locale.ROOT).contains("jeans") ? "Denim" : bottom.color;
        return leading + " & " + top.color.toLowerCase(Locale.ROOT);
    }

    static String outfitTip(List<Piece> look, boolean cool) {
        if (look.isEmpty()) return "Add a piece to get a styling suggestion.";
        String first = look.get(0).name.toLowerCase(Locale.ROOT);
        if (look.size() < 2) return "Pair the " + first + " with a contrasting neutral.";
        String second = look.get(1).name.toLowerCase(Locale.ROOT);
        return "Start with the " + first + " and " + second + ". " +
            (cool ? "Keep a layer handy if you’ll be outside." : "Keep your outer layer light.");
    }

    static Slot first(Piece piece) {
        return rank(piece) == 0 ? new Slot(piece.id, 28, 40, 46, 66) : new Slot(piece.id, 72, 57, 46, 66);
    }

    static List<Slot> arrange(List<Piece> pieces) {
        List<Piece> ordered = new ArrayList<>(pieces);
        ordered.sort(Comparator.comparingInt(Wardrobe::rank));
        List<Slot> result = new ArrayList<>();
        int count = ordered.size();
        if (count == 0) return result;
        if (count == 1) { result.add(first(ordered.get(0))); return result; }
        if (count == 2) {
            result.add(new Slot(ordered.get(0).id, 28, 40, 46, 66));
            result.add(new Slot(ordered.get(1).id, 72, 57, 46, 66));
            return result;
        }
        if (count > 5) {
            int rows = (count + 2) / 3;
            for (int i = 0; i < count; i++)
                result.add(new Slot(ordered.get(i).id, (i % 3 + .5f) * 100 / 3, (i / 3 + .5f) * 100 / rows, 88f / 3, 86f / rows));
            return result;
        }
        boolean bottoms = ordered.stream().anyMatch(piece -> rank(piece) == 1);
        boolean clothes = ordered.stream().anyMatch(piece -> rank(piece) < 2);
        boolean[] free = {true, true, true, true, true};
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
        float[][] boxes = {{28,31,48,52}, {72,53,46,65}, {28,80,38,30}, {74,19,32,30}, {45,57,25,23}};
        for (int i = 0; i < count; i++) {
            Piece piece = ordered.get(i);
            float[] box = boxes[assigned[i]];
            boolean shifted = assigned[i] == 1 && rank(piece) == 1 && !free[3];
            result.add(new Slot(piece.id, box[0], shifted ? 64 : box[1], box[2], shifted ? 58 : box[3]));
        }
        return result;
    }

    private static int rank(Piece piece) {
        switch (piece.category) {
            case "Tops": case "Outerwear": return 0;
            case "Bottoms": return 1;
            case "Shoes": return 2;
            default: return 3;
        }
    }

    private static Piece sample(int id, String name, String category, String color, String occasion, String asset, String... tags) {
        return new Piece("sample-" + id, name, category, color, occasion, "", asset, "", Arrays.asList(tags), true, false);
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

    static String clean(String value, int max) {
        String text = value.trim().replaceAll("[\\s\\p{Z}]+", " ").trim();
        if (text.length() <= max) return text;
        return text.substring(0, Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max).trim();
    }

    static String option(String value, List<String> options) { return options.contains(value) ? value : options.get(0); }
    static String id() { return UUID.randomUUID().toString(); }
    static float limit(float value, float low, float high) { return Math.max(low, Math.min(high, value)); }
}
