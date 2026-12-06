package com.example.dam.events;

import com.example.dam.DamProperties;
import com.example.dam.activity.ActivityLog;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Turns raw journal events into the three business events apps subscribe to.
 * Technical events are filtered out. Key = asset ID, so all events for one asset stay in order.
 */
@Component
public class EventProcessor {
    private static final Map<String, String> MAPPING = Map.of(
            "asset.created", "AssetCreated",
            "asset.updated", "AssetUpdated",
            "asset.metadata_updated", "AssetUpdated",
            "asset.deleted", "AssetDeleted");

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final ActivityLog activity;
    private final String businessTopic;

    public EventProcessor(KafkaTemplate<String, String> kafka, ObjectMapper json, ActivityLog activity, DamProperties props) {
        this.kafka = kafka;
        this.json = json;
        this.activity = activity;
        this.businessTopic = props.topics().business();
    }

    @KafkaListener(topics = "${dam.topics.raw}", groupId = "event-processor")
    public void process(ConsumerRecord<String, String> record) throws Exception {
        JsonNode raw = json.readTree(record.value());
        String rawType = raw.path("type").asText();
        String businessType = MAPPING.get(rawType);
        if (businessType == null) {
            activity.ok("Event processor", "Filtered " + rawType + " (technical event, not for consumers)");
            return;
        }
        JsonNode data = raw.path("data");
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", UUID.randomUUID().toString());
        event.put("type", businessType);
        event.put("schemaVersion", 1);
        event.put("assetId", raw.path("assetId").asText());
        event.put("path", data.path("path").asText());
        event.put("version", raw.path("version").asInt());
        event.put("title", data.path("title").asText(null));
        event.put("occurredAt", data.path("occurredAt").asText());
        event.put("sourcePosition", raw.path("position").asLong());
        var r = kafka.send(businessTopic, record.key(), json.writeValueAsString(event)).get(6, TimeUnit.SECONDS);
        String path = data.path("path").asText();
        activity.event(businessType, record.key(), path.substring(path.lastIndexOf('/') + 1), detail(rawType, raw.path("version").asInt()));
        activity.ok("Kafka business", businessType + " for " + shortId(record.key()) + " v" + raw.path("version").asInt()
                + " (partition " + r.getRecordMetadata().partition() + ", offset " + r.getRecordMetadata().offset() + ")");
    }

    private static String detail(String rawType, int version) {
        return switch (rawType) {
            case "asset.created" -> "v1";
            case "asset.updated" -> "new version v" + version;
            case "asset.metadata_updated" -> "metadata changed";
            default -> "";
        };
    }

    static String shortId(String id) { return id == null ? "" : id.substring(0, Math.min(8, id.length())); }
}
