package com.example.dam.events;

import com.example.dam.DamProperties;
import com.example.dam.activity.EventFeed;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Turns raw journal events into the three business events apps subscribe to.
 * Technical events are filtered out. Key = asset ID, so all events for one asset stay in order.
 */
@Component
public class EventProcessor {
    private static final Logger log = LoggerFactory.getLogger(EventProcessor.class);
    private static final Map<String, String> MAPPING = Map.of(
            "asset.created", "AssetCreated",
            "asset.updated", "AssetUpdated",
            "asset.metadata_updated", "AssetUpdated",
            "asset.deleted", "AssetDeleted");

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final EventFeed feed;
    private final String businessTopic;

    public EventProcessor(KafkaTemplate<String, String> kafka, ObjectMapper json, EventFeed feed, DamProperties props) {
        this.kafka = kafka;
        this.json = json;
        this.feed = feed;
        this.businessTopic = props.topics().business();
    }

    @KafkaListener(topics = "${dam.topics.raw}", groupId = "event-processor")
    public void process(ConsumerRecord<String, String> record) throws Exception {
        JsonNode raw = json.readTree(record.value());
        String rawType = raw.path("type").asText();
        String businessType = MAPPING.get(rawType);
        if (businessType == null) {
            log.info("Filtered {} (technical event, not for consumers)", rawType);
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
        kafka.send(businessTopic, record.key(), json.writeValueAsString(event)).get(6, TimeUnit.SECONDS);
        log.info("Published {} for {}", businessType, record.key());

        String path = data.path("path").asText();
        feed.add(businessType, record.key(), path.substring(path.lastIndexOf('/') + 1), detail(rawType, raw.path("version").asInt()));
    }

    private static String detail(String rawType, int version) {
        return switch (rawType) {
            case "asset.created" -> "v1";
            case "asset.updated" -> "new version v" + version;
            case "asset.metadata_updated" -> "metadata changed";
            default -> "";
        };
    }
}
