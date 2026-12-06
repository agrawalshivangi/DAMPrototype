package com.example.dam.consumers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Second, independent consumer group: it gets every event too, and keeps working even if the product app fails. */
@Component
public class SearchIndexConsumer {
    private static final Logger log = LoggerFactory.getLogger(SearchIndexConsumer.class);
    private final ObjectMapper json;

    public SearchIndexConsumer(ObjectMapper json) { this.json = json; }

    @KafkaListener(topics = "${dam.topics.business}", groupId = "search-index")
    public void onEvent(ConsumerRecord<String, String> record) throws Exception {
        JsonNode e = json.readTree(record.value());
        log.info("Search index: {} for {} v{}", e.path("type").asText(), e.path("assetId").asText(), e.path("version").asInt());
    }
}
