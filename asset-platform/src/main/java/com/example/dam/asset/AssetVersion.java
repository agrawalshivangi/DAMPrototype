package com.example.dam.asset;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** One version of an asset's binary. Every new upload of the same asset adds a version; history is kept. */
@Entity
@Table(name = "asset_version")
public class AssetVersion {
    public enum State { PENDING, STORED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private UUID assetId;
    private int versionNumber;
    private String storageKey;
    private long sizeBytes;
    private String comment;
    private String createdBy;
    @Enumerated(EnumType.STRING) private State state;
    private Instant createdAt;

    protected AssetVersion() {}

    public AssetVersion(UUID assetId, int versionNumber, String storageKey, long sizeBytes, String comment, String createdBy) {
        this.assetId = assetId;
        this.versionNumber = versionNumber;
        this.storageKey = storageKey;
        this.sizeBytes = sizeBytes;
        this.comment = comment;
        this.createdBy = createdBy;
        this.state = State.PENDING;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public UUID getAssetId() { return assetId; }
    public int getVersionNumber() { return versionNumber; }
    public String getStorageKey() { return storageKey; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public String getComment() { return comment; }
    public String getCreatedBy() { return createdBy; }
    public State getState() { return state; }
    public void setState(State state) { this.state = state; }
    public Instant getCreatedAt() { return createdAt; }
}
