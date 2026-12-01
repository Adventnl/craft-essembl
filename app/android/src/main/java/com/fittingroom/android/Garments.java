package com.fittingroom.android;

import android.content.Context;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

final class Garments {
    static final String WHITE = "#FFFFFF";
    private static final String PREFIX = "garment:";
    private static final Pattern HEX = Pattern.compile("[a-fA-F0-9]{6}");
    private final Map<String, Type> types = new LinkedHashMap<>();

    static final class Template {
        final Type type;
        final String color;

        Template(Type type, String color) {
            this.type = type;
            this.color = color;
        }
    }

    static final class Type {
        final String id, name, category, shape;

        Type(String name, String category, String shape) {
            this.id = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
            this.name = name;
            this.category = category;
            this.shape = shape;
        }

        String asset(String hex) { return PREFIX + id + ":" + hex.substring(1).toUpperCase(Locale.ROOT); }

        Wardrobe.Piece template() {
            return new Wardrobe.Piece(id, name, category, "", "Everyday", "", asset(WHITE), "",
                new ArrayList<>(), true, false);
        }
    }

    Garments(Context context) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
            context.getAssets().open("garments.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] group = line.split("\\|", 3);
                for (String name : group[2].split(";")) {
                    Type type = new Type(name, group[0], group[1]);
                    if (types.put(type.id, type) != null) throw new IllegalStateException("Duplicate garment " + type.id);
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException("Could not load garment catalog", error);
        }
    }

    List<Type> search(String category, String query) {
        String[] terms = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        List<Type> filtered = new ArrayList<>();
        for (Type type : types.values()) {
            if (!category.equals("All") && !type.category.equals(category)) continue;
            String name = (type.name + " " + type.category).toLowerCase(Locale.ROOT);
            boolean matches = true;
            for (String term : terms) matches &= name.contains(term);
            if (matches) filtered.add(type);
        }
        filtered.sort(Comparator.comparing(type -> type.name, String.CASE_INSENSITIVE_ORDER));
        return filtered;
    }

    Type find(String id) { return types.get(id); }

    Template templateForAsset(String asset) {
        if (!asset.startsWith(PREFIX)) return null;
        int end = asset.lastIndexOf(':');
        if (end <= PREFIX.length()) return null;
        Type type = find(asset.substring(PREFIX.length(), end));
        if (type == null) return null;
        String color = asset.substring(end + 1);
        return new Template(type, HEX.matcher(color).matches() ? "#" + color : WHITE);
    }
}
