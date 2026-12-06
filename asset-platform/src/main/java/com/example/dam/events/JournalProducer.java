package com.example.dam.events;

import com.example.dam.DamProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reads the journal from the last saved position and publishes each entry to the raw Kafka topic.
 * The position is saved only after Kafka confirms (acks=all), so an outage never skips an event:
 * the backlog waits in the journal and is replayed in order when Kafka is back. Delivery is at-least-once.
 */
@Component
public class JournalProducer {
    private static final Logger log = LoggerFactory.getLogger(JournalProducer.class);
    static final String NAME = "journal-producer";

    private final JournalRepository journal;
    private final ProducerPositionRepository positions;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String rawTopic;
    private final AtomicBoolean kafkaReachable = new AtomicBoolean(true);

    public JournalProducer(JournalRepository journal, ProducerPositionRepository positions, KafkaTemplate<String, String> kafka,
                           ObjectMapper json, DamProperties props) {
        this.journal = journal;
        this.positions = positions;
        this.kafka = kafka;
        this.json = json;
        this.rawTopic = props.topics().raw();
    }

    @Scheduled(fixedDelayString = "${dam.producer.poll-ms}")
    public void publishPending() {
        ProducerPosition pos = positions.findById(NAME).orElseGet(() -> positions.save(new ProducerPosition(NAME)));
        List<JournalEvent> pending = journal.findTop100ByIdGreaterThanOrderByIdAsc(pos.getPosition());
        for (JournalEvent e : pending) {
            try {
                // key = asset ID: all events of one asset go to the same partition, so they stay in order
                kafka.send(rawTopic, e.getAssetId().toString(), toMessage(e)).get(6, TimeUnit.SECONDS);
            } catch (Exception ex) {
                if (kafkaReachable.compareAndSet(true, false)) {
                    log.warn("Kafka unavailable: position stays at {}, will retry", pos.getPosition());
                }
                return; // position not moved: this event and the rest are sent again on the next run
            }
            if (kafkaReachable.compareAndSet(false, true)) log.info("Kafka reachable again: replaying from position {}", pos.getPosition());
            pos.moveTo(e.getId()); // only after Kafka confirmed
            positions.save(pos);
            log.info("Sent journal #{} ({}) to {}", e.getId(), e.getType(), rawTopic);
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
