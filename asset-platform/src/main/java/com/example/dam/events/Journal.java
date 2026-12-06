package com.example.dam.events;

import com.example.dam.asset.Asset;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Writes journal entries. Called inside the same transaction as the asset change. */
@Component
public class Journal {
    private final JournalRepository repo;
    private final ObjectMapper json;

    public Journal(JournalRepository repo, ObjectMapper json) {
        this.repo = repo;
        this.json = json;
    }

    public JournalEvent record(String type, Asset a) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("assetId", a.getId().toString());
        data.put("path", a.path());
        data.put("version", a.getCurrentVersion());
        data.put("status", a.getStatus().name());
        data.put("title", a.getTitle());
        data.put("occurredAt", Instant.now().toString());
        try {
            return repo.save(new JournalEvent(type, a.getId(), a.getCurrentVersion(), json.writeValueAsString(data)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not write journal entry", e);
        }
    }
}
