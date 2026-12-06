package com.example.dam.activity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Step-by-step details go to the application log only (ok / warn / error).
 * The demo UI shows just the business events that apps receive from Kafka (event).
 */
@Component
public class ActivityLog {
    private static final Logger log = LoggerFactory.getLogger(ActivityLog.class);
    private static final int MAX = 200;

    /** One business event as shown in the demo view. */
    public record BusinessEvent(long seq, Instant at, String type, String assetId, String fileName, String detail) {}

    private final Deque<BusinessEvent> events = new ConcurrentLinkedDeque<>();
    private final AtomicLong seq = new AtomicLong();

    public void ok(String component, String message) { log.info("[{}] {}", component, message); }
    public void warn(String component, String message) { log.warn("[{}] {}", component, message); }
    public void error(String component, String message) { log.error("[{}] {}", component, message); }

    public void event(String type, String assetId, String fileName, String detail) {
        events.addLast(new BusinessEvent(seq.incrementAndGet(), Instant.now(), type, assetId, fileName, detail));
        while (events.size() > MAX) events.pollFirst();
    }

    public List<BusinessEvent> since(long afterSeq) {
        List<BusinessEvent> out = new ArrayList<>();
        for (BusinessEvent e : events) if (e.seq() > afterSeq) out.add(e);
        return out;
    }
}
