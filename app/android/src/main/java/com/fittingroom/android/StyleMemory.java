package com.fittingroom.android;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class StyleMemory {
    private static final int FEEDBACK_LIMIT = 40;
    private final List<JSONObject> feedback = new ArrayList<>();

    StyleMemory() {}

    StyleMemory(JSONArray saved) {
        if (saved == null) return;
        for (int index = 0; index < Math.min(FEEDBACK_LIMIT, saved.length()); index++) {
            JSONObject entry = saved.optJSONObject(index);
            if (entry != null && !entry.optString("key").isEmpty()) feedback.add(entry);
        }
    }

    JSONArray json() { return new JSONArray(feedback); }

    private static String key(List<Wardrobe.Piece> look, String occasion) {
        return occasion + ":" + look.stream().map(piece -> piece.id).sorted().collect(Collectors.joining(","));
    }

    int vote(List<Wardrobe.Piece> look, String occasion) {
        String key = key(look, occasion);
        return feedback.stream().filter(entry -> key.equals(entry.optString("key")))
            .findFirst().map(entry -> entry.optInt("rating")).orElse(0);
    }

    void vote(List<Wardrobe.Piece> look, String occasion, int rating) throws JSONException {
        String key = key(look, occasion);
        feedback.removeIf(entry -> key.equals(entry.optString("key")));
        if (rating == 0) return;
        JSONArray pieces = new JSONArray();
        for (Wardrobe.Piece piece : look) pieces.put(describe(piece));
        feedback.add(0, new JSONObject().put("key", key).put("occasion", occasion)
            .put("rating", rating).put("pieces", pieces));
        if (feedback.size() > FEEDBACK_LIMIT) feedback.remove(FEEDBACK_LIMIT);
    }

    JSONObject context(Wardrobe wardrobe) throws JSONException {
        JSONArray favorites = new JSONArray(), saved = new JSONArray(), votes = new JSONArray();
        for (Wardrobe.Piece piece : wardrobe.pieces)
            if (piece.favorite && !piece.sample && favorites.length() < 35) favorites.put(describe(piece));
        for (Wardrobe.Outfit outfit : wardrobe.outfits) {
            if (saved.length() == 15) break;
            JSONArray pieces = new JSONArray();
            for (Wardrobe.Slot slot : outfit.layout) {
                Wardrobe.Piece piece = wardrobe.piece(slot.id);
                if (piece != null && !piece.sample) pieces.put(describe(piece));
            }
            if (pieces.length() > 0) saved.put(new JSONObject().put("occasion", outfit.occasion).put("pieces", pieces));
        }
        for (JSONObject entry : feedback.subList(0, Math.min(18, feedback.size()))) {
            votes.put(new JSONObject().put("occasion", entry.optString("occasion"))
                .put("reaction", entry.optInt("rating") > 0 ? "liked" : "disliked").put("pieces", entry.optJSONArray("pieces")));
        }
        return new JSONObject().put("profile", wardrobe.profile.json())
            .put("favorite_pieces", favorites).put("saved_looks", saved).put("look_feedback", votes);
    }

    static JSONObject describe(Wardrobe.Piece piece) throws JSONException {
        return new JSONObject().put("name", piece.name).put("category", piece.category).put("color", piece.color)
            .put("occasion", piece.occasion).put("brand", piece.brand);
    }
}
