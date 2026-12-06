package com.example.dam.activity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/** Keeps the last business events in memory for the demo view (the "Asset events" panel). Not part of the solution. */
@Component
public class EventFeed {
    private static final int MAX = 200;

    public record BusinessEvent(long seq, Instant at, String type, String assetId, String fileName, String detail) {}

    private final Deque<BusinessEvent> events = new ConcurrentLinkedDeque<>();
    private final AtomicLong seq = new AtomicLong();

    public void add(String type, String assetId, String fileName, String detail) {
        events.addLast(new BusinessEvent(seq.incrementAndGet(), Instant.now(), type, assetId, fileName, detail));
        while (events.size() > MAX) events.pollFirst();
    }

    public List<BusinessEvent> since(long afterSeq) {
        List<BusinessEvent> out = new ArrayList<>();
        for (BusinessEvent e : events) if (e.seq() > afterSeq) out.add(e);
        return out;
    }
}
