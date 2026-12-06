package com.example.dam.activity;

import com.example.dam.events.JournalProducer;
import com.example.dam.events.JournalRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Demo endpoints: event pipeline status and the business events shown in the demo view. */
@RestController
@RequestMapping("/api/ops")
@Tag(name = "Demo / ops", description = "Event pipeline status and the demo view. Not part of the Asset API.")
public class OpsController {
    private final JournalRepository journal;
    private final JournalProducer producer;
    private final EventFeed feed;

    public OpsController(JournalRepository journal, JournalProducer producer, EventFeed feed) {
        this.journal = journal;
        this.producer = producer;
        this.feed = feed;
    }

    @Operation(summary = "Event pipeline status",
            description = "journalPosition = changes recorded; savedPosition = sent to Kafka and confirmed; eventsWaiting = the difference.")
    @GetMapping("/status")
    public Map<String, Object> status() {
        long latest = journal.latestPosition();
        long saved = producer.savedPosition();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("journalPosition", latest);
        m.put("savedPosition", saved);
        m.put("eventsWaiting", latest - saved);
        m.put("kafkaReachable", producer.isKafkaReachable());
        return m;
    }

    @Operation(summary = "Business events for the demo view", description = "AssetCreated, AssetUpdated and AssetDeleted as published to Kafka.")
    @GetMapping("/events")
    public List<EventFeed.BusinessEvent> events(@RequestParam(defaultValue = "0") long after) { return feed.since(after); }
}
