package com.fittingroom.android;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class OutfitRanking {
    static final List<String> CLIMATES = Arrays.asList("Mild", "Hot", "Cold", "Variable");
    static final List<String> COMFORT = Arrays.asList("Mild", "Hot", "Cold");
    static final List<String> SILHOUETTES = Arrays.asList("Straight lines", "Roomy layers", "Defined waist",
        "Wide-leg bottoms", "Tapered bottoms", "Long layers");
    static final List<String> AVOIDS = Arrays.asList("Oversized", "Slim", "Formalwear", "Heels", "Leather",
        "Bright colors", "Logos", "Wool", "Shorts", "Dresses");
    private static final Set<String> NEUTRALS = new HashSet<>(Arrays.asList("white", "ivory", "black", "navy", "gray", "grey",
        "brown", "tan", "beige", "cream", "charcoal", "stone"));
    private static final Set<String> CLASSIC = new HashSet<>(Arrays.asList("Classic", "Minimal", "Soft tailoring", "Formal",
        "Business casual", "Preppy", "Ivy", "Parisian", "Scandi"));
    private static final Set<String> CASUAL = new HashSet<>(Arrays.asList("Streetwear", "Sporty", "Athleisure", "Workwear",
        "Grunge", "Techwear", "Utility", "Outdoor", "Punk", "Y2K"));

    static final class Look {
        final List<Wardrobe.Piece> pieces;
        final List<String> gaps;
        final double score;
        final String key;

        Look(List<Wardrobe.Piece> pieces, String occasion, String comfort, double score) {
            this.pieces = Collections.unmodifiableList(new ArrayList<>(pieces));
            gaps = gaps(pieces, comfort);
            this.score = score;
            key = StyleMemory.key(pieces, occasion);
        }
    }

    static String defaultComfort(Wardrobe.Profile profile) {
        return COMFORT.contains(profile.climate) ? profile.climate : "Mild";
    }

    static boolean formal(Wardrobe.Piece piece) {
        String traits = traits(piece);
        return piece.fit.equals("Tailored") || contains(traits, "blazer", "loafer", "suit", "formal", "oxford");
    }

    static boolean streetProfile(Wardrobe.Profile profile) {
        return profile.styles.stream().filter(CASUAL::contains).count() >
            profile.styles.stream().filter(CLASSIC::contains).count();
    }

    static boolean allowed(Wardrobe.Profile profile, Wardrobe.Piece piece) {
        if (!Wardrobe.clothing(piece)) return false;
        String traits = traits(piece);
        for (String avoid : profile.avoids) {
            String key = lower(avoid);
            switch (key) {
                case "formalwear": if (formal(piece)) return false; break;
                case "bright colors": if (contains(lower(piece.color), "red", "pink", "yellow", "orange", "neon", "bright")) return false; break;
                case "heels": if (contains(traits, "heel", "stiletto", "pump")) return false; break;
                case "dresses": if (piece.category.equals("One-pieces") && contains(traits, "dress", "gown")) return false; break;
                case "slim": if (contains(traits, "slim", "skinny")) return false; break;
                case "logos": if (contains(traits, "logo", "monogram", "graphic")) return false; break;
                default:
                    String phrase = words(key);
                    if (!phrase.isEmpty() && (" " + words(traits) + " ").contains(" " + phrase + " ")) return false;
            }
        }
        return true;
    }

    static List<String> gaps(List<Wardrobe.Piece> pieces, String comfort) {
        Set<String> roles = pieces.stream().map(piece -> piece.category).collect(Collectors.toSet());
        List<String> missing = new ArrayList<>();
        if (!roles.contains("One-pieces")) {
            if (!roles.contains("Tops")) missing.add("Tops");
            if (!roles.contains("Bottoms")) missing.add("Bottoms");
        }
        if (!roles.contains("Shoes")) missing.add("Shoes");
        if (comfort.equals("Cold") && !roles.contains("Outerwear")) missing.add("Outerwear");
        return missing;
    }

    static Map<String, Double> eligible(Wardrobe wardrobe, String occasion, String comfort, long now) {
        Map<String, Double> scores = new HashMap<>();
        Map<String, Integer> saves = new HashMap<>();
        for (Wardrobe.Outfit outfit : wardrobe.outfits)
            for (Wardrobe.Slot slot : outfit.layout) saves.merge(slot.id, 1, Integer::sum);
        for (Wardrobe.Piece piece : wardrobe.pieces) {
            if (piece.sample || !allowed(wardrobe.profile, piece)) continue;
            double score = profileScore(wardrobe.profile, piece, occasion, comfort) + sampleFeedback(wardrobe, piece)
                + wardrobe.memory.pieceScore(piece, now) + Math.min(3, saves.getOrDefault(piece.id, 0)) * .65;
            scores.put(piece.id, score);
        }
        return scores;
    }

    static List<Look> rank(Wardrobe wardrobe, String occasion, String comfort, String pin, long now) {
        Map<String, Double> scores = eligible(wardrobe, occasion, comfort, now);
        Wardrobe.Piece pinned = wardrobe.owned(pin);
        if (!pin.isEmpty() && (pinned == null || !scores.containsKey(pin))) return Collections.emptyList();
        Map<String, List<Wardrobe.Piece>> roles = new HashMap<>();
        for (String category : Wardrobe.CLOTHING) roles.put(category, new ArrayList<>());
        for (Wardrobe.Piece piece : wardrobe.pieces) if (scores.containsKey(piece.id)) roles.get(piece.category).add(piece);
        for (List<Wardrobe.Piece> options : roles.values()) {
            options.sort(byScore(scores));
            if (options.size() > 6) options.subList(6, options.size()).clear();
        }
        if (pinned != null) roles.put(pinned.category, Arrays.asList(pinned));

        List<List<Wardrobe.Piece>> bases = new ArrayList<>();
        if (pinned == null || !pinned.category.equals("One-pieces")) {
            for (Wardrobe.Piece top : choices(roles.get("Tops"), true))
                for (Wardrobe.Piece bottom : choices(roles.get("Bottoms"), true)) bases.add(combine(top, bottom));
        }
        if (pinned == null || !Arrays.asList("Tops", "Bottoms").contains(pinned.category))
            for (Wardrobe.Piece one : roles.get("One-pieces")) bases.add(Arrays.asList(one));

        List<Look> results = new ArrayList<>();
        for (List<Wardrobe.Piece> base : bases)
            for (Wardrobe.Piece shoe : choices(roles.get("Shoes"), true))
                for (Wardrobe.Piece layer : choices(roles.get("Outerwear"), comfort.equals("Cold") || (pinned != null && pinned.category.equals("Outerwear")))) {
                    List<Wardrobe.Piece> outfit = new ArrayList<>(base);
                    outfit.addAll(combine(shoe, layer));
                    if (!outfit.isEmpty()) results.add(assess(wardrobe, outfit, occasion, comfort, scores));
                }
        results.sort(Comparator.comparingInt((Look look) -> look.gaps.size())
            .thenComparing(Comparator.comparingDouble((Look look) -> look.score).reversed()).thenComparing(look -> look.key));
        return results.subList(0, Math.min(8, results.size()));
    }

    private static List<Wardrobe.Piece> choices(List<Wardrobe.Piece> pieces, boolean required) {
        if (required && !pieces.isEmpty()) return pieces;
        List<Wardrobe.Piece> options = new ArrayList<>(pieces);
        options.add(null);
        return options;
    }

    private static List<Wardrobe.Piece> combine(Wardrobe.Piece a, Wardrobe.Piece b) {
        List<Wardrobe.Piece> list = new ArrayList<>(2);
        if (a != null) list.add(a);
        if (b != null) list.add(b);
        return list;
    }

    static Look assess(Wardrobe wardrobe, List<Wardrobe.Piece> pieces, String occasion, String comfort,
                       Map<String, Double> scores) {
        double score = wardrobe.memory.lookScore(pieces, occasion);
        Set<String> accents = new LinkedHashSet<>();
        int colors = 0;
        for (Wardrobe.Piece piece : pieces) {
            score += scores.get(piece.id);
            String color = lower(piece.color);
            if (!color.isEmpty() && !NEUTRALS.contains(color)) { accents.add(color); colors++; }
            if (piece.category.equals("Outerwear") && !comfort.equals("Cold")) score -= comfort.equals("Hot") ? 11 : 5;
        }
        score += (colors - accents.size()) * .8 - Math.max(0, accents.size() - 1) * 1.75;
        return new Look(pieces, occasion, comfort, score);
    }

    static Comparator<Wardrobe.Piece> byScore(Map<String, Double> scores) {
        return Comparator.comparingDouble((Wardrobe.Piece piece) -> scores.get(piece.id)).reversed()
            .thenComparing(piece -> piece.id);
    }

    static List<Wardrobe.Piece> starters(Wardrobe wardrobe) {
        Map<String, Double> scores = new HashMap<>();
        List<Wardrobe.Piece> pieces = new ArrayList<>();
        for (Wardrobe.Piece piece : wardrobe.samples.pieces) {
            if (!allowed(wardrobe.profile, piece) && !wardrobe.profile.starters.contains(piece.id)) continue;
            pieces.add(piece);
            scores.put(piece.id, profileScore(wardrobe.profile, piece, wardrobe.profile.occasion(), defaultComfort(wardrobe.profile))
                + sampleFeedback(wardrobe, piece));
        }
        pieces.sort(byScore(scores));
        return pieces;
    }

    static int nextLook(Wardrobe wardrobe) {
        Wardrobe.Profile profile = wardrobe.profile;
        List<SampleCatalog.Look> examples = wardrobe.samples.looks;
        int best = -1;
        double bestScore = -Double.MAX_VALUE;
        for (int i = 0; i < examples.size(); i++) {
            if (profile.seenLooks.contains(i) || profile.votes.containsKey(i)) continue;
            List<Wardrobe.Piece> pieces = examples.get(i).pieces;
            if (pieces.stream().anyMatch(piece -> !allowed(profile, piece))) continue;
            double score = pieces.stream().mapToDouble(piece -> profileScore(profile, piece, profile.occasion(), defaultComfort(profile))
                + sampleFeedback(wardrobe, piece)).average().orElse(0);
            for (int seen : profile.seenLooks) {
                long overlap = pieces.stream().filter(examples.get(seen).pieces::contains).count();
                score -= overlap == pieces.size() ? 2 : overlap * .22;
            }
            if (score > bestScore) { bestScore = score; best = i; }
        }
        return best;
    }

    private static double sampleFeedback(Wardrobe wardrobe, Wardrobe.Piece piece) {
        double score = 0;
        for (Map.Entry<Integer, Integer> vote : wardrobe.profile.votes.entrySet()) {
            double best = 0;
            String reason = wardrobe.profile.voteReasons.getOrDefault(vote.getKey(), "");
            for (Wardrobe.Piece example : wardrobe.samples.looks.get(vote.getKey()).pieces) {
                double similarity = 0;
                if (piece.category.equals(example.category)) {
                    if (piece.id.equals(example.id) || piece.name.equalsIgnoreCase(example.name)) similarity += 1.5;
                    if (!piece.fit.isEmpty() && piece.fit.equals(example.fit)) similarity += .55;
                    if (piece.color.equalsIgnoreCase(example.color)) similarity += .45;
                    if (piece.tags.stream().anyMatch(example.tags::contains)) similarity += .7;
                }
                if ((reason.equals("Wrong fit") && !piece.fit.isEmpty() && piece.fit.equals(example.fit))
                    || (reason.equals("Don’t like this color") && piece.color.equalsIgnoreCase(example.color))
                    || (reason.equals("Too formal") && formal(piece) && formal(example))
                    || (reason.equals("Too casual") && !formal(piece) && !formal(example))) similarity += 1.6;
                best = Math.max(best, similarity);
            }
            score += best * vote.getValue();
        }
        return Math.max(-8, Math.min(8, score));
    }

    private static double profileScore(Wardrobe.Profile profile, Wardrobe.Piece piece, String occasion, String comfort) {
        String traits = traits(piece);
        double score = piece.occasion.equals(occasion) ? 2.1 : piece.occasion.equals("Everyday") ? .8 : 0;
        if (occasion.equals("Work") || occasion.equals("Events")) score += formal(piece) ? 1 : 0;
        long styleMatches = profile.styles.stream()
            .filter(style -> piece.tags.stream().anyMatch(style::equalsIgnoreCase)).count();
        score += Math.min(2, styleMatches) * 2.4;
        if (styleMatches == 0 && !profile.styles.isEmpty()) {
            if (streetProfile(profile) && contains(traits, "hoodie", "sneaker", "trainer", "cargo", "chore", "oversized", "jogger")) score += 2.5;
            if (profile.styles.stream().anyMatch(CLASSIC::contains) && formal(piece)) score += 2;
        }
        if (profile.colors.stream().anyMatch(color -> color.equalsIgnoreCase(piece.color))) score += 2;
        if (profile.fits.contains(piece.fit)) score += 4.0;
        if (!piece.brand.isEmpty() && profile.brands.stream().anyMatch(brand -> SampleCatalog.brandKey(brand).equals(SampleCatalog.brandKey(piece.brand)))) score += 1.2;
        if (profile.silhouettes.contains("Straight lines") && contains(traits, "straight", "regular")) score += 1.7;
        if (profile.silhouettes.contains("Roomy layers") && contains(traits, "oversized", "relaxed", "boxy")) score += 1.7;
        if (profile.silhouettes.contains("Defined waist") && contains(traits, "tailored", "belted", "fitted")) score += 1.7;
        if (profile.silhouettes.contains("Wide-leg bottoms") && contains(traits, "wide-leg", "wide leg", "palazzo")) score += 1.7;
        if (profile.silhouettes.contains("Tapered bottoms") && contains(traits, "tapered", "slim", "jogger")) score += 1.7;
        if (profile.silhouettes.contains("Long layers") && contains(traits, "longline", "overcoat", "trench")) score += 1.7;
        if (comfort.equals("Hot")) score += piece.warmth.equals("Lightweight") ? 3 : piece.warmth.equals("Warm") ? -4 : 0;
        if (comfort.equals("Cold")) score += piece.warmth.equals("Warm") ? 3 : piece.warmth.equals("Lightweight") ? -3 : 0;
        return score + (piece.favorite ? 2.4 : 0);
    }

    private static String traits(Wardrobe.Piece piece) {
        return lower(String.join(" ", piece.name, piece.fit, piece.category, piece.color, piece.brand, String.join(" ", piece.tags)));
    }

    private static boolean contains(String value, String... phrases) {
        for (String phrase : phrases) if (value.contains(phrase)) return true;
        return false;
    }

    private static String words(String value) { return value.replaceAll("[^\\p{L}\\p{N}]+", " ").trim(); }

    private static String lower(String value) { return value.toLowerCase(Locale.ROOT); }
}
