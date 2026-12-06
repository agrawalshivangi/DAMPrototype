package com.example.dam.consumers;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Watches the dead letter topic and raises an alert. Parked messages can be replayed once the consumer is fixed. */
@Component
public class DeadLetterMonitor {
    private static final Logger log = LoggerFactory.getLogger(DeadLetterMonitor.class);
    private final ObjectMapper json;

    public DeadLetterMonitor(ObjectMapper json) { this.json = json; }

    @KafkaListener(topics = "${dam.topics.dead-letter}", groupId = "dlq-monitor")
    public void onDeadLetter(ConsumerRecord<String, String> record) throws Exception {
        var e = json.readTree(record.value());
        log.warn("ALERT: {} for asset {} parked on the dead letter topic after retries", e.path("type").asText(), e.path("assetId").asText());
    }
}
