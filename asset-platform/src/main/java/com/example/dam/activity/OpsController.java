package com.example.dam.activity;

import com.example.dam.consumers.DeadLetterMonitor;
import com.example.dam.consumers.ProductAppConsumer;
import com.example.dam.events.JournalProducer;
import com.example.dam.events.JournalRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Demo and operations endpoints: event pipeline status and the business events shown in the demo view. */
@RestController
@RequestMapping("/api/ops")
@Tag(name = "Demo / ops", description = "Event pipeline status and the demo view. Not part of the Asset API.")
public class OpsController {
    private final JournalRepository journal;
    private final JournalProducer producer;
    private final DeadLetterMonitor dlq;
    private final ProductAppConsumer productApp;
    private final ActivityLog activity;

    public OpsController(JournalRepository journal, JournalProducer producer, DeadLetterMonitor dlq, ProductAppConsumer productApp, ActivityLog activity) {
        this.journal = journal;
        this.producer = producer;
        this.dlq = dlq;
        this.productApp = productApp;
        this.activity = activity;
    }

    @Operation(summary = "Event pipeline status",
            description = "journalPosition = changes recorded; savedPosition = sent to Kafka and confirmed; eventsWaiting = the difference (lag).")
    @GetMapping("/status")
    public Map<String, Object> status() {
        long latest = journal.latestPosition();
        long saved = producer.savedPosition();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("journalPosition", latest);
        m.put("savedPosition", saved);
        m.put("eventsWaiting", latest - saved);
        m.put("kafkaReachable", producer.isKafkaReachable());
        m.put("deadLetterCount", dlq.count());
        return m;
    }

    @Operation(summary = "Business events for the demo view", description = "AssetCreated, AssetUpdated and AssetDeleted as published to Kafka.")
    @GetMapping("/events")
    public List<ActivityLog.BusinessEvent> events(@RequestParam(defaultValue = "0") long after) { return activity.since(after); }

    @Operation(summary = "Simulate a product app outage",
            description = "Body: {\"failing\": true}. The product app consumer then fails, retries twice and the message goes to the dead letter topic assets.business.DLT.")
    @PostMapping("/product-app/failing")
    public Map<String, Object> setFailing(@RequestBody Map<String, Boolean> body) {
        boolean on = Boolean.TRUE.equals(body.get("failing"));
        productApp.setFailing(on);
        activity.warn("Product app", "Simulated outage switched " + (on ? "ON" : "OFF"));
        return Map.of("productAppFailing", on);
    }
}
