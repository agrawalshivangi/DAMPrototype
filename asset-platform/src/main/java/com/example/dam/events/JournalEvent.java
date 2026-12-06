package com.example.dam.events;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * An ordered journal of every change, written in the same transaction as the change itself (outbox pattern).
 * The ID is the journal position. Stand-in for the Adobe I/O Events journal in the target solution.
 */
@Entity
@Table(name = "journal_event")
public class JournalEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private String type;
    private UUID assetId;
    private int version;
    @Column(length = 4000) private String payload;
    private Instant createdAt;

    protected JournalEvent() {}

    public JournalEvent(String type, UUID assetId, int version, String payload) {
        this.type = type;
        this.assetId = assetId;
        this.version = version;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getType() { return type; }
    public UUID getAssetId() { return assetId; }
    public int getVersion() { return version; }
    public String getPayload() { return payload; }
    public Instant getCreatedAt() { return createdAt; }
}
