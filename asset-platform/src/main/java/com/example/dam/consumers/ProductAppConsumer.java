package com.example.dam.consumers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Example downstream app. It keeps only a reference (asset ID -> current version), never a copy of the file
 * or metadata. If processing fails, the message is retried and then parked on the dead letter topic (see ConsumerConfig).
 * Applying the same event twice gives the same result, so at-least-once delivery is safe.
 */
@Component
public class ProductAppConsumer {
    private static final Logger log = LoggerFactory.getLogger(ProductAppConsumer.class);
    private final ObjectMapper json;
    private final Map<String, Integer> references = new ConcurrentHashMap<>();

    public ProductAppConsumer(ObjectMapper json) { this.json = json; }

    @KafkaListener(topics = "${dam.topics.business}", groupId = "product-app", containerFactory = "retryWithDeadLetterFactory")
    public void onEvent(ConsumerRecord<String, String> record) throws Exception {
        JsonNode e = json.readTree(record.value());
        String id = e.path("assetId").asText();
        if ("AssetDeleted".equals(e.path("type").asText())) {
            references.remove(id);
            log.info("Product app: reference removed for {}", id);
        } else {
            references.put(id, e.path("version").asInt());
            log.info("Product app: reference for {} now points to v{}", id, e.path("version").asInt());
        }
    }
}
