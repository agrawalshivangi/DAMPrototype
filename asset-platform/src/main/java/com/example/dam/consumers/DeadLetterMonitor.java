package com.example.dam.consumers;

import com.example.dam.activity.ActivityLog;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Watches the dead letter topic and raises an alert. Messages there can be replayed after the fix. */
@Component
public class DeadLetterMonitor {
    private final ObjectMapper json;
    private final ActivityLog activity;
    private final AtomicInteger count = new AtomicInteger();

    public DeadLetterMonitor(ObjectMapper json, ActivityLog activity) {
        this.json = json;
        this.activity = activity;
    }

    @KafkaListener(topics = "${dam.topics.dead-letter}", groupId = "dlq-monitor")
    public void onDeadLetter(ConsumerRecord<String, String> record) throws Exception {
        count.incrementAndGet();
        var e = json.readTree(record.value());
        activity.warn("Dead letter queue", e.path("type").asText() + " for " + e.path("assetId").asText().substring(0, 8)
                + " parked after retries. Alert raised; replay after the fix.");
    }

    public int count() { return count.get(); }
}
