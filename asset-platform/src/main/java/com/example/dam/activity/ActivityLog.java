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

/** In-memory trace of what each component did, so the demo UI can show the flow step by step. */
@Component
public class ActivityLog {
    private static final Logger log = LoggerFactory.getLogger(ActivityLog.class);
    private static final int MAX = 300;

    public record Entry(long seq, Instant at, String component, String status, String message) {}

    private final Deque<Entry> entries = new ConcurrentLinkedDeque<>();
    private final AtomicLong seq = new AtomicLong();

    public void ok(String component, String message) { add(component, "OK", message); }
    public void warn(String component, String message) { add(component, "WARN", message); }
    public void error(String component, String message) { add(component, "ERROR", message); }

    private void add(String component, String status, String message) {
        entries.addLast(new Entry(seq.incrementAndGet(), Instant.now(), component, status, message));
        while (entries.size() > MAX) entries.pollFirst();
        log.info("[{}] {} {}", component, status, message);
    }

    public List<Entry> since(long afterSeq) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) if (e.seq() > afterSeq) out.add(e);
        return out;
    }
}
