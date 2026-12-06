package com.example.dam.consumers;

import com.example.dam.activity.ActivityLog;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Example downstream app. It keeps only a reference (asset ID + current version), never a copy of the file
 * or metadata. A switch simulates an outage of its database to show retry and the dead letter queue.
 */
@Component
public class ProductAppConsumer {
    private final ObjectMapper json;
    private final ActivityLog activity;
    private final AtomicBoolean failing = new AtomicBoolean(false);
    private final Map<String, Integer> references = new ConcurrentHashMap<>();

    public ProductAppConsumer(ObjectMapper json, ActivityLog activity) {
        this.json = json;
        this.activity = activity;
    }

    @KafkaListener(topics = "${dam.topics.business}", groupId = "product-app", containerFactory = "retryWithDeadLetterFactory")
    public void onEvent(ConsumerRecord<String, String> record) throws Exception {
        JsonNode e = json.readTree(record.value());
        String type = e.path("type").asText();
        String id = e.path("assetId").asText();
        if (failing.get()) {
            activity.error("Product app", "Failed to process " + type + " for " + id.substring(0, 8) + " (database unavailable, simulated)");
            throw new IllegalStateException("Product app database unavailable (simulated)");
        }
        if ("AssetDeleted".equals(type)) {
            references.remove(id);
            activity.ok("Product app", "Reference removed for " + id.substring(0, 8));
        } else {
            references.put(id, e.path("version").asInt());
            activity.ok("Product app", ("AssetCreated".equals(type) ? "Reference saved" : "Reference refreshed") + " for "
                    + id.substring(0, 8) + " -> v" + e.path("version").asInt() + " (offset " + record.offset() + " committed)");
        }
    }

    public void setFailing(boolean value) { failing.set(value); }
    public boolean isFailing() { return failing.get(); }
    public Map<String, Integer> references() { return references; }
}
