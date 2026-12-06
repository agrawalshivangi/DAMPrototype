package com.example.dam.events;

import com.example.dam.DamProperties;
import com.example.dam.activity.ActivityLog;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reads the journal from the last saved position and publishes each entry to the raw Kafka topic.
 * The position is saved only after Kafka confirms (acks=all), so an outage never skips an event:
 * the backlog waits in the journal and is replayed in order when Kafka is back. Delivery is at-least-once.
 */
@Component
public class JournalProducer {
    static final String NAME = "journal-producer";

    private final JournalRepository journal;
    private final ProducerPositionRepository positions;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final ActivityLog activity;
    private final String rawTopic;
    private final AtomicBoolean kafkaReachable = new AtomicBoolean(true);

    public JournalProducer(JournalRepository journal, ProducerPositionRepository positions, KafkaTemplate<String, String> kafka,
                           ObjectMapper json, ActivityLog activity, DamProperties props) {
        this.journal = journal;
        this.positions = positions;
        this.kafka = kafka;
        this.json = json;
        this.activity = activity;
        this.rawTopic = props.topics().raw();
    }

    @Scheduled(fixedDelayString = "${dam.producer.poll-ms}")
    public void publishPending() {
        ProducerPosition pos = positions.findById(NAME).orElseGet(() -> positions.save(new ProducerPosition(NAME)));
        List<JournalEvent> pending = journal.findTop100ByIdGreaterThanOrderByIdAsc(pos.getPosition());
        if (pending.isEmpty()) return;

        if (!kafkaReachable.get()) {
            // probe quietly; announce recovery only once it works
        } else {
            activity.ok("Event producer", "Read journal since position " + pos.getPosition() + ": " + pending.size() + " new");
        }
        for (JournalEvent e : pending) {
            try {
                SendResult<String, String> r = kafka.send(rawTopic, e.getAssetId().toString(), toMessage(e)).get(6, TimeUnit.SECONDS);
                if (kafkaReachable.compareAndSet(false, true)) {
                    activity.ok("Event producer", "Kafka reachable again: replaying backlog from position " + pos.getPosition());
                }
                pos.moveTo(e.getId());
                positions.save(pos);
                activity.ok("Kafka raw", "#" + e.getId() + " " + e.getType() + " -> " + rawTopic
                        + " (partition " + r.getRecordMetadata().partition() + ", offset " + r.getRecordMetadata().offset()
                        + "); position saved " + e.getId());
            } catch (Exception ex) {
                if (kafkaReachable.compareAndSet(true, false)) {
                    activity.error("Event producer", "Kafka unavailable: position NOT saved, stays at " + pos.getPosition()
                            + ". Will retry.");
                }
                return;
            }
        }
    }

    public boolean isKafkaReachable() { return kafkaReachable.get(); }

    public long savedPosition() { return positions.findById(NAME).map(ProducerPosition::getPosition).orElse(0L); }

    private String toMessage(JournalEvent e) throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("position", e.getId());
        m.put("type", e.getType());
        m.put("assetId", e.getAssetId().toString());
        m.put("version", e.getVersion());
        m.put("data", json.readTree(e.getPayload()));
        return json.writeValueAsString(m);
    }
}
