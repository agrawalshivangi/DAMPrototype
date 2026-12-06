package com.example.dam.consumers;

import com.example.dam.activity.ActivityLog;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Second, independent consumer group: keeps working even when the product app fails. */
@Component
public class SearchIndexConsumer {
    private final ObjectMapper json;
    private final ActivityLog activity;

    public SearchIndexConsumer(ObjectMapper json, ActivityLog activity) {
        this.json = json;
        this.activity = activity;
    }

    @KafkaListener(topics = "${dam.topics.business}", groupId = "search-index")
    public void onEvent(ConsumerRecord<String, String> record) throws Exception {
        JsonNode e = json.readTree(record.value());
        String type = e.path("type").asText();
        String verb = switch (type) {
            case "AssetCreated" -> "Indexed";
            case "AssetDeleted" -> "Removed from index";
            default -> "Index updated for";
        };
        activity.ok("Search index", verb + " " + e.path("assetId").asText().substring(0, 8) + " v" + e.path("version").asInt());
    }
}
