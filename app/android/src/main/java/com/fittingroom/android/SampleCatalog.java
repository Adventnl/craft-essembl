package com.fittingroom.android;

import android.content.res.AssetManager;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class SampleCatalog {
    static final class Look {
        final String name;
        final List<Wardrobe.Piece> pieces;

        Look(String name, List<Wardrobe.Piece> pieces) {
            this.name = name;
            this.pieces = Collections.unmodifiableList(pieces);
        }
    }

    final List<Wardrobe.Piece> pieces;
    final List<Look> looks;
    final Map<String, String> styles;
    private final Map<String, List<String>> brands = new LinkedHashMap<>();
    private final Map<String, Wardrobe.Piece> byId = new LinkedHashMap<>();

    SampleCatalog(AssetManager assets) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                assets.open("sample-catalog.json"), StandardCharsets.UTF_8))) {
            StringBuilder source = new StringBuilder();
            for (String line; (line = reader.readLine()) != null;) source.append(line);
            JSONObject data = new JSONObject(source.toString());
            JSONObject colors = data.getJSONObject("colors");
            JSONArray entries = data.getJSONArray("pieces");
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.getJSONObject(i);
                Wardrobe.Piece piece = new Wardrobe.Piece(entry.getString("id"), entry.getString("name"),
                    androidCategory(entry.getString("category")), colors.getString(entry.getString("color")),
                    entry.getString("occasion"), "", entry.getString("asset"), "",
                    strings(entry.getJSONArray("tags")), true, false, entry.optString("fit"),
                    entry.optString("warmth", "All-season"));
                byId.put(piece.id, piece);
            }
            pieces = Collections.unmodifiableList(new ArrayList<>(byId.values()));

            List<Look> samples = new ArrayList<>();
            JSONArray examples = data.getJSONArray("taste_looks");
            for (int i = 0; i < examples.length(); i++) {
                JSONObject entry = examples.getJSONObject(i);
                List<Wardrobe.Piece> layout = new ArrayList<>();
                for (String id : strings(entry.getJSONArray("ids"))) {
                    Wardrobe.Piece piece = piece(id);
                    if (piece == null) throw new JSONException("Unknown sample piece " + id);
                    layout.add(piece);
                }
                samples.add(new Look(entry.getString("name"), layout));
            }
            looks = Collections.unmodifiableList(samples);

            Map<String, String> styleNames = new LinkedHashMap<>();
            JSONArray styleEntries = data.getJSONArray("styles");
            for (int i = 0; i < styleEntries.length(); i++) {
                JSONObject style = styleEntries.getJSONObject(i);
                styleNames.put(style.getString("name"), style.getString("description"));
            }
            styles = Collections.unmodifiableMap(styleNames);
            for (String brand : strings(data.getJSONArray("brands"))) brands.put(brand, Collections.emptyList());
            try (BufferedReader names = new BufferedReader(new InputStreamReader(assets.open("brands.txt"), StandardCharsets.UTF_8))) {
                for (String row; (row = names.readLine()) != null;) {
                    String[] parts = row.split("\\|");
                    brands.put(parts[0], java.util.Arrays.asList(parts));
                }
            }
        } catch (IOException | JSONException error) {
            throw new IllegalStateException("Could not open the bundled sample catalog.", error);
        }
    }

    List<String> brands(String query, java.util.Set<String> selected) {
        String key = brandKey(query);
        Map<String, List<String>> names = new LinkedHashMap<>(brands);
        for (String name : selected) names.putIfAbsent(name, Collections.emptyList());
        List<String> matches = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : names.entrySet()) {
            String name = entry.getKey();
            if (brandKey(name).contains(key) || entry.getValue().stream().anyMatch(alias -> brandKey(alias).contains(key)))
                matches.add(name);
        }
        matches.sort(java.util.Comparator.comparingInt((String name) -> {
            if (selected.contains(name)) return 0;
            if (brandKey(name).equals(key) || names.get(name).stream().anyMatch(alias -> brandKey(alias).equals(key))) return 1;
            return brandKey(name).startsWith(key) ? 2 : 3;
        }).thenComparing(String.CASE_INSENSITIVE_ORDER));
        return matches;
    }

    static String brandKey(String brand) {
        return java.text.Normalizer.normalize(brand, java.text.Normalizer.Form.NFKD)
            .toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    Wardrobe.Piece piece(String id) { return byId.get(id); }

    private static List<String> strings(JSONArray values) throws JSONException {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < values.length(); i++) names.add(values.getString(i));
        return names;
    }

    private static String androidCategory(String category) throws JSONException {
        switch (category) {
            case "Top": return "Tops";
            case "Bottom": return "Bottoms";
            case "Layer": return "Outerwear";
            case "Shoes": return "Shoes";
            case "Hat": return "Headwear";
            case "Accessory": return "Accessories";
            default: throw new JSONException("Unknown sample category " + category);
        }
    }

}
