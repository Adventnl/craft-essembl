package com.fittingroom.android;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class StyleMemory {
    static final List<String> REASONS = java.util.Arrays.asList("Too formal", "Too casual", "Wrong fit", "Don’t like this color");
    private static final long DAY = 86_400_000L;
    private final List<JSONObject> feedback, wears, swaps;

    StyleMemory() { this(null, null, null); }

    StyleMemory(JSONArray feedback, JSONArray wears, JSONArray swaps) {
        this.feedback = restore(feedback);
        this.wears = restore(wears);
        this.swaps = restore(swaps);
    }

    private static List<JSONObject> restore(JSONArray saved) {
        List<JSONObject> entries = new ArrayList<>();
        if (saved != null) for (int i = 0; i < Math.min(120, saved.length()); i++) {
            JSONObject entry = saved.optJSONObject(i);
            if (entry != null && !entry.optString("key").isEmpty()) entries.add(entry);
        }
        return entries;
    }

    JSONArray json() { return new JSONArray(feedback); }
    JSONArray wearJson() { return new JSONArray(wears); }
    JSONArray swapJson() { return new JSONArray(swaps); }
    List<JSONObject> ratings() { return Collections.unmodifiableList(feedback); }
    List<JSONObject> wearHistory() { return Collections.unmodifiableList(wears); }
    List<JSONObject> swapHistory() { return Collections.unmodifiableList(swaps); }

    void forget(String kind, String key) {
        List<JSONObject> entries = kind.equals("wear") ? wears : kind.equals("swap") ? swaps : feedback;
        entries.removeIf(entry -> key.equals(entry.optString("key")));
    }

    static String key(List<Wardrobe.Piece> look, String occasion) {
        return occasion + ":" + look.stream().map(piece -> piece.id).sorted().collect(Collectors.joining(","));
    }

    JSONObject rating(List<Wardrobe.Piece> look, String occasion) {
        String key = key(look, occasion);
        for (JSONObject entry : feedback) if (key.equals(entry.optString("key"))) return entry;
        return new JSONObject();
    }

    void vote(List<Wardrobe.Piece> look, String occasion, int rating, String reason) throws JSONException {
        String key = key(look, occasion);
        forget("rating", key);
        if (rating != 0) append(feedback, new JSONObject().put("key", key).put("occasion", occasion)
            .put("rating", rating).put("reason", reason).put("pieces", describe(look)), 60);
    }

    boolean wear(List<Wardrobe.Piece> look, String occasion, long now) throws JSONException {
        String date = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString();
        String key = date + ":" + key(look, occasion);
        if (wears.stream().anyMatch(entry -> key.equals(entry.optString("key")))) return false;
        append(wears, new JSONObject().put("key", key).put("time", now)
            .put("occasion", occasion).put("pieces", describe(look)), 120);
        return true;
    }

    void swap(Wardrobe.Piece from, Wardrobe.Piece to) throws JSONException {
        String key = from.id + ":" + to.id;
        forget("swap", key);
        forget("swap", to.id + ":" + from.id);
        append(swaps, new JSONObject().put("key", key).put("pieces", describe(java.util.Arrays.asList(from,to))), 40);
    }

    private static void append(List<JSONObject> entries, JSONObject entry, int limit) {
        entries.add(0, entry);
        if (entries.size() > limit) entries.remove(limit);
    }

    double pieceScore(Wardrobe.Piece piece, long now) {
        double score = 0;
        for (JSONObject entry : feedback) {
            JSONArray items = entry.optJSONArray("pieces");
            if (items == null) continue;
            double strongest = 0;
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) continue;
                strongest = Math.max(strongest, resemblance(piece, item, entry.optString("reason")));
            }
            score += strongest * entry.optInt("rating");
        }
        for (JSONObject entry : swaps) {
            JSONArray items = entry.optJSONArray("pieces");
            if (items == null || items.length() != 2) continue;
            if (matches(piece, items.optJSONObject(1))) score += 1.4;
            if (matches(piece, items.optJSONObject(0))) score -= 1.4;
        }
        for (JSONObject entry : wears) {
            long age = Math.max(0, now - entry.optLong("time"));
            if (age > 7 * DAY) continue;
            JSONArray items = entry.optJSONArray("pieces");
            if (items == null) continue;
            for (int i = 0; i < items.length(); i++) {
                if (matches(piece, items.optJSONObject(i))) score -= (1.0 - age / (7.0 * DAY)) * 2.0;
            }
        }
        return Math.max(-10, Math.min(10, score));
    }

    double lookScore(List<Wardrobe.Piece> look, String occasion) {
        return rating(look, occasion).optInt("rating") * 9.0;
    }

    private static boolean matches(Wardrobe.Piece piece, JSONObject item) {
        return item != null && piece.id.equals(item.optString("id"));
    }

    static double resemblance(Wardrobe.Piece piece, JSONObject item, String reason) {
        double specific;
        switch (reason) {
            case "Wrong fit": specific = same(piece.fit, item, "fit") ? 2.2 : 0; break;
            case "Don’t like this color": specific = same(piece.color, item, "color") ? 2.2 : 0; break;
            case "Too formal": specific = OutfitRanking.formal(piece) && item.optBoolean("formal") ? 2.0 : 0; break;
            case "Too casual": specific = !OutfitRanking.formal(piece) && !item.optBoolean("formal") ? 1.5 : 0; break;
            default: specific = 0;
        }
        if (matches(piece, item)) return 2.2 + specific;
        if (!piece.category.equals(item.optString("category"))) return specific;
        double score = specific;
        if (same(piece.color, item, "color")) score += .35;
        if (same(piece.fit, item, "fit")) score += .35;
        if (same(piece.name, item, "name")) score += .75;
        JSONArray tags = item.optJSONArray("tags");
        if (tags != null) for (int i = 0; i < tags.length(); i++) {
            if (piece.tags.contains(tags.optString(i))) { score += .6; break; }
        }
        return score;
    }

    private static boolean same(String value, JSONObject item, String field) {
        return !value.isEmpty() && value.equalsIgnoreCase(item.optString(field));
    }

    JSONObject context(Wardrobe wardrobe) throws JSONException {
        JSONArray votes = new JSONArray();
        for (JSONObject entry : feedback.subList(0, Math.min(12, feedback.size()))) {
            JSONArray traits = new JSONArray();
            JSONArray pieces = entry.optJSONArray("pieces");
            if (pieces != null) for (int i = 0; i < pieces.length(); i++) {
                JSONObject source = pieces.optJSONObject(i);
                if (source == null) continue;
                JSONObject item = new JSONObject();
                for (String field : java.util.Arrays.asList("category", "color", "fit", "occasion"))
                    item.put(field, source.optString(field));
                traits.put(item);
            }
            votes.put(new JSONObject().put("occasion", entry.optString("occasion"))
                .put("rating", entry.optInt("rating")).put("reason", entry.optString("reason")).put("pieces", traits));
        }
        Wardrobe.Profile profile = wardrobe.profile;
        return new JSONObject().put("profile", new JSONObject().put("styles", new JSONArray(profile.styles))
            .put("colors", new JSONArray(profile.colors)).put("fits", new JSONArray(profile.fits))
            .put("silhouettes", new JSONArray(profile.silhouettes)).put("avoids", new JSONArray(profile.avoids)))
            .put("look_feedback", votes);
    }

    private static JSONArray describe(List<Wardrobe.Piece> pieces) throws JSONException {
        JSONArray result = new JSONArray();
        for (Wardrobe.Piece piece : pieces) result.put(describe(piece));
        return result;
    }

    static JSONObject describe(Wardrobe.Piece piece) throws JSONException {
        return new JSONObject().put("id", piece.id).put("name", piece.name).put("category", piece.category)
            .put("color", piece.color).put("occasion", piece.occasion).put("brand", piece.brand)
            .put("fit", piece.fit).put("warmth", piece.warmth).put("formal", OutfitRanking.formal(piece))
            .put("tags", new JSONArray(piece.tags));
    }
}
