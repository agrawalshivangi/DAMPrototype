package com.example.dam.ai;

import com.example.dam.asset.Asset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Simulated suggester for the prototype: derives tags from the file name, title and type.
 * Swap this bean for a Smart Tags or AI-service implementation without changing the API.
 */
@Component
public class KeywordMetadataSuggester implements MetadataSuggester {
    private static final Map<String, String> VOCAB = Map.ofEntries(
            Map.entry("shoe", "footwear"), Map.entry("shoes", "footwear"), Map.entry("sneaker", "footwear"),
            Map.entry("running", "running"), Map.entry("trail", "trail running"), Map.entry("campaign", "campaign"),
            Map.entry("banner", "banner"), Map.entry("brief", "campaign brief"), Map.entry("hero", "hero image"),
            Map.entry("packshot", "packshot"), Map.entry("spec", "specification"), Map.entry("report", "report"),
            Map.entry("test", "test report"), Map.entry("drawing", "technical drawing"), Map.entry("catalogue", "catalogue"),
            Map.entry("logo", "logo"), Map.entry("spring", "spring launch"));
    private static final List<String> COLOURS = List.of("red", "blue", "green", "black", "white", "yellow", "orange");

    @Override
    public Suggestion suggest(Asset asset) {
        String base = asset.getFileName().replaceAll("\\.[^.]+$", "");
        String text = (base + " " + nz(asset.getTitle()) + " " + nz(asset.getProduct())).toLowerCase(Locale.ROOT);
        String[] words = text.split("[^a-z0-9]+");

        Map<String, Double> tags = new LinkedHashMap<>();
        String colour = null;
        for (String w : words) {
            if (COLOURS.contains(w) && colour == null) colour = w;
            String t = VOCAB.get(w);
            if (t != null) tags.merge(t, 0.82, (a, b) -> Math.min(0.97, a + 0.06));
        }
        if (colour != null && tags.containsKey("footwear")) tags.put(colour + " running shoe", 0.95);
        String mime = nz(asset.getMimeType());
        String typeTag = mime.startsWith("image/") ? "product imagery" : mime.contains("pdf") ? "document" : "design file";
        tags.putIfAbsent(typeTag, 0.9);
        if (tags.size() < 4) tags.putIfAbsent("marketing", 0.61);

        List<TagSuggestion> out = new ArrayList<>();
        tags.forEach((t, c) -> out.add(new TagSuggestion(t, Math.round(c * 100) / 100.0)));
        out.sort((a, b) -> Double.compare(b.confidence(), a.confidence()));

        String readable = String.join(" ", base.split("[^A-Za-z0-9]+")).trim();
        String title = readable.isEmpty() ? asset.getFileName() : Character.toUpperCase(readable.charAt(0)) + readable.substring(1);
        String kind = mime.startsWith("image/") ? "Image" : mime.contains("pdf") ? "PDF document" : "File";
        String description = kind + " of " + readable.toLowerCase(Locale.ROOT)
                + (asset.getProduct() != null ? " for product " + asset.getProduct() : "") + ".";
        return new Suggestion(title, description, out, "simulated (keyword-based); production: AEM Smart Tags");
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
