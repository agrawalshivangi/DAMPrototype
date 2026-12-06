package com.example.dam.search;

import com.example.dam.activity.ActivityLog;
import com.example.dam.asset.AssetService;
import com.example.dam.asset.Dtos.AssetView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Turns a plain-language question into structured search criteria.
 * Simulated semantic layer (synonyms + filters); it also shows the equivalent AEM QueryBuilder query
 * that the target solution would run. In production an AI or vector search service could replace parse().
 */
@Service
public class NaturalLanguageSearch {
    private static final Map<String, String> SYNONYMS = Map.ofEntries(
            Map.entry("sneaker", "shoe"), Map.entry("sneakers", "shoe"), Map.entry("trainer", "shoe"), Map.entry("trainers", "shoe"),
            Map.entry("shoes", "shoe"), Map.entry("footwear", "shoe"), Map.entry("images", "image"), Map.entry("photo", "image"), Map.entry("photos", "image"),
            Map.entry("picture", "image"), Map.entry("pictures", "image"), Map.entry("imagery", "image"), Map.entry("marketing", "campaign"),
            Map.entry("released", "approved"), Map.entry("newest", "latest"), Map.entry("recent", "latest"), Map.entry("runner", "running"));
    private static final Set<String> STOP = Set.of("the", "a", "an", "for", "of", "with", "show", "me", "find", "i", "need", "our",
            "and", "in", "on", "to", "please", "all", "some", "that", "is", "are", "most");

    public record Criteria(List<String> keywords, String status, boolean imagesOnly, boolean latestFirst) {}
    public record Hit(AssetView asset, int score, List<String> matched) {}
    public record Result(String query, Criteria understood, String queryBuilderEquivalent, List<Hit> hits) {}

    private final AssetService assets;
    private final ActivityLog activity;

    public NaturalLanguageSearch(AssetService assets, ActivityLog activity) {
        this.assets = assets;
        this.activity = activity;
    }

    public Result search(String query) {
        Criteria c = parse(query);
        List<Hit> hits = new ArrayList<>();
        for (AssetView a : assets.list()) {
            if (c.status() != null && !(a.status().equals(c.status()) || ("APPROVED".equals(c.status()) && "RELEASED".equals(a.status())))) continue;
            if (c.imagesOnly() && (a.mimeType() == null || !a.mimeType().startsWith("image/"))) continue;
            List<String> words = words(String.join(" ", nz(a.title()), nz(a.description()), nz(a.fileName()), String.join(" ", a.tags())));
            List<String> matched = c.keywords().stream().filter(words::contains).toList();
            if (!c.keywords().isEmpty() && matched.isEmpty()) continue;
            int score = c.keywords().isEmpty() ? 100 : Math.round(100f * matched.size() / c.keywords().size());
            hits.add(new Hit(a, score, matched));
        }
        Comparator<Hit> order = Comparator.comparingInt(Hit::score).reversed();
        if (c.latestFirst()) order = order.thenComparing((Hit h) -> h.asset().updatedAt(), Comparator.reverseOrder());
        hits.sort(order);
        List<Hit> top = hits.stream().limit(5).toList();
        activity.ok("Asset API", "Search \"" + query + "\" understood as " + c + ": " + top.size() + " hit(s)");
        return new Result(query, c, queryBuilder(c), top);
    }

    Criteria parse(String query) {
        List<String> keywords = new ArrayList<>();
        String status = null;
        boolean images = false, latest = false;
        for (String w : words(query)) {
            if (STOP.contains(w)) continue;
            switch (w) {
                case "latest" -> latest = true;
                case "approved" -> status = "APPROVED";
                case "draft" -> status = "DRAFT";
                case "image" -> images = true;
                default -> keywords.add(w);
            }
        }
        return new Criteria(keywords, status, images, latest);
    }

    private static String queryBuilder(Criteria c) {
        List<String> q = new ArrayList<>(List.of("path=/content/dam", "type=dam:Asset"));
        int i = 1;
        if (c.status() != null) { q.add(i + "_property=jcr:content/metadata/status"); q.add(i + "_property.value=" + c.status()); i++; }
        if (c.imagesOnly()) { q.add(i + "_property=jcr:content/metadata/dc:format"); q.add(i + "_property.value=image/%"); q.add(i + "_property.operation=like"); }
        if (!c.keywords().isEmpty()) q.add("fulltext=" + String.join(" ", c.keywords()));
        if (c.latestFirst()) { q.add("orderby=@jcr:content/jcr:lastModified"); q.add("orderby.sort=desc"); }
        q.add("p.limit=5");
        return String.join("\n", q);
    }

    private static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        for (String w : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) if (!w.isEmpty()) out.add(SYNONYMS.getOrDefault(w, w));
        return out;
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
