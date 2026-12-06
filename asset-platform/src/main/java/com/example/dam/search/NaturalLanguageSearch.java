package com.example.dam.search;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private static final Logger log = LoggerFactory.getLogger(NaturalLanguageSearch.class);
    private static final Map<String, String> SYNONYMS = Map.ofEntries(
            Map.entry("sneaker", "shoe"), Map.entry("sneakers", "shoe"), Map.entry("trainer", "shoe"), Map.entry("trainers", "shoe"),
            Map.entry("shoes", "shoe"), Map.entry("footwear", "shoe"), Map.entry("images", "image"), Map.entry("photo", "image"), Map.entry("photos", "image"),
            Map.entry("picture", "image"), Map.entry("pictures", "image"), Map.entry("imagery", "image"), Map.entry("marketing", "campaign"),
            Map.entry("newest", "latest"), Map.entry("recent", "latest"), Map.entry("runner", "running"));
    private static final Set<String> STOP = Set.of("the", "a", "an", "for", "of", "with", "show", "me", "find", "i", "need", "our",
            "and", "in", "on", "to", "please", "all", "some", "that", "is", "are", "most",
            "approved", "released", "final", "draft"); // no status lifecycle: these words do not filter anything

    public record Criteria(List<String> keywords, boolean imagesOnly, boolean latestFirst) {}
    public record Hit(AssetView asset, int score, List<String> matched) {}
    public record Result(String query, Criteria understood, String queryBuilderEquivalent, List<Hit> hits) {}

    private final AssetService assets;

    public NaturalLanguageSearch(AssetService assets) {
        this.assets = assets;
    }

    public Result search(String query) {
        Criteria c = parse(query);
        List<Hit> hits = new ArrayList<>();
        for (AssetView a : assets.list()) {
            if (c.imagesOnly() && (a.mimeType() == null || !a.mimeType().startsWith("image/"))) continue;
            List<String> words = words(String.join(" ", nz(a.title()), nz(a.description()), nz(a.fileName()), String.join(" ", a.tags())));
            String joined = String.join("", words); // spaces, '_' and '-' removed: "black_logo" -> "blacklogo"
            List<String> matched = c.keywords().stream().filter(k -> matches(k, words, joined)).toList();
            if (!c.keywords().isEmpty() && matched.isEmpty()) continue;
            int score = c.keywords().isEmpty() ? 100 : Math.round(100f * matched.size() / c.keywords().size());
            hits.add(new Hit(a, score, matched));
        }
        Comparator<Hit> order = Comparator.comparingInt(Hit::score).reversed();
        if (c.latestFirst()) order = order.thenComparing((Hit h) -> h.asset().updatedAt(), Comparator.reverseOrder());
        hits.sort(order);
        List<Hit> top = hits.stream().limit(5).toList();
        log.info("Search \"" + query + "\" understood as " + c + ": " + top.size() + " hit(s)");
        return new Result(query, c, queryBuilder(c), top);
    }

    /**
     * Human-friendly matching: a query word matches the start of a word ("logo" -> "logos", "run" -> "running", plural "logos" -> "logo"),
     * or, ignoring spaces, part of the asset text ("blacklogo" finds "black logo" and the other way round).
     */
    private static boolean matches(String word, List<String> words, String joined) {
        String keyword = word.length() > 3 && word.endsWith("s") ? word.substring(0, word.length() - 1) : word; // "logos" -> "logo"
        if (words.stream().anyMatch(w -> w.startsWith(keyword))) return true;
        return keyword.length() >= 4 && joined.contains(keyword); // min length avoids matches like "art" in "smartphone"
    }

    Criteria parse(String query) {
        List<String> keywords = new ArrayList<>();
        boolean images = false, latest = false;
        for (String w : words(query)) {
            if (STOP.contains(w)) continue;
            switch (w) {
                case "latest" -> latest = true;
                case "image" -> images = true;
                default -> keywords.add(w);
            }
        }
        return new Criteria(keywords, images, latest);
    }

    private static String queryBuilder(Criteria c) {
        List<String> q = new ArrayList<>(List.of("path=/content/dam", "type=dam:Asset"));
        int i = 1;
        if (c.imagesOnly()) { q.add(i + "_property=jcr:content/metadata/dc:format"); q.add(i + "_property.value=image/%"); q.add(i + "_property.operation=like"); }
        if (!c.keywords().isEmpty()) q.add("fulltext=" + String.join(" ", c.keywords().stream().map(k -> k + "*").toList()));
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
