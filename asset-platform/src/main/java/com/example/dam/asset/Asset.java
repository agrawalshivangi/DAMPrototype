package com.example.dam.asset;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** An asset stored once, referenced everywhere by its ID. Stand-in for an AEM asset node. */
@Entity
@Table(name = "asset")
public class Asset {
    public enum Status { UPLOADING, DRAFT, APPROVED, RELEASED }

    @Id private UUID id;
    private String fileName;
    private String folder;
    private String mimeType;
    private String title;
    @Column(length = 2000) private String description;
    private String product;
    private String confidentiality;
    @Column(length = 2000) private String tags = "";
    @Enumerated(EnumType.STRING) private Status status;
    private int currentVersion;
    private String ownerApp;
    private Instant createdAt;
    private Instant updatedAt;

    protected Asset() {}

    public Asset(String fileName, String folder, String mimeType, String ownerApp) {
        this.id = UUID.randomUUID();
        this.fileName = fileName;
        this.folder = folder;
        this.mimeType = mimeType;
        this.ownerApp = ownerApp;
        this.status = Status.UPLOADING;
        this.createdAt = this.updatedAt = Instant.now();
    }

    public String path() { return "/content/dam/" + folder + "/" + fileName; }
    public List<String> tagList() {
        return tags == null || tags.isBlank() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(tags.split("\\|")));
    }
    public void setTagList(List<String> list) { this.tags = String.join("|", list); }
    public void touch() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public String getFileName() { return fileName; }
    public String getFolder() { return folder; }
    public String getMimeType() { return mimeType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getProduct() { return product; }
    public void setProduct(String product) { this.product = product; }
    public String getConfidentiality() { return confidentiality; }
    public void setConfidentiality(String confidentiality) { this.confidentiality = confidentiality; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public int getCurrentVersion() { return currentVersion; }
    public void setCurrentVersion(int currentVersion) { this.currentVersion = currentVersion; }
    public String getOwnerApp() { return ownerApp; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
