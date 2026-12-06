package com.example.dam.ai;

import com.example.dam.asset.Asset;
import java.util.List;

/**
 * Suggests metadata for a new asset. Suggestions are never saved automatically:
 * a person reviews and approves them through the Asset API.
 * In the target solution this is AEM Smart Tags (tags with confidence), optionally an AI service for title and description.
 */
public interface MetadataSuggester {
    record TagSuggestion(String tag, double confidence) {}
    record Suggestion(String title, String description, List<TagSuggestion> tags, String source) {}

    Suggestion suggest(Asset asset);
}
