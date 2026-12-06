package com.example.dam.activity;

import com.example.dam.consumers.DeadLetterMonitor;
import com.example.dam.consumers.ProductAppConsumer;
import com.example.dam.events.JournalProducer;
import com.example.dam.events.JournalRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Demo and operations endpoints: pipeline status, activity trace, and the consumer failure switch. */
@RestController
@RequestMapping("/api/ops")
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

    @GetMapping("/status")
    public Map<String, Object> status() {
        long latest = journal.latestPosition();
        long saved = producer.savedPosition();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("journalPosition", latest);
        m.put("savedPosition", saved);
        m.put("lag", latest - saved);
        m.put("kafkaReachable", producer.isKafkaReachable());
        m.put("deadLetterCount", dlq.count());
        m.put("productAppFailing", productApp.isFailing());
        m.put("productAppReferences", productApp.references());
        return m;
    }

    @GetMapping("/activity")
    public List<ActivityLog.Entry> activity(@RequestParam(defaultValue = "0") long after) { return activity.since(after); }

    @PostMapping("/product-app/failing")
    public Map<String, Object> setFailing(@RequestBody Map<String, Boolean> body) {
        boolean on = Boolean.TRUE.equals(body.get("failing"));
        productApp.setFailing(on);
        if (on) activity.warn("Product app", "Simulated outage switched ON: its database is unavailable");
        else activity.ok("Product app", "Simulated outage switched OFF");
        return Map.of("productAppFailing", on);
    }
}
