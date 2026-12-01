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
    final List<String> styles;
    final List<String> brands;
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
                    strings(entry.getJSONArray("tags")), true, false);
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

            List<String> styleNames = new ArrayList<>();
            JSONArray styleEntries = data.getJSONArray("styles");
            for (int i = 0; i < styleEntries.length(); i++) styleNames.add(styleEntries.getJSONObject(i).getString("name"));
            styles = Collections.unmodifiableList(styleNames);
            brands = Collections.unmodifiableList(strings(data.getJSONArray("brands")));
        } catch (IOException | JSONException error) {
            throw new IllegalStateException("Could not open the bundled sample catalog.", error);
        }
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
