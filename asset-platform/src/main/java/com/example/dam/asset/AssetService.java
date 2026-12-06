package com.example.dam.asset;

import com.example.dam.activity.ActivityLog;
import com.example.dam.ai.MetadataSuggester;
import com.example.dam.asset.Dtos.*;
import com.example.dam.events.Journal;
import com.example.dam.storage.BlobStorage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Asset API's core: business rules, direct upload through signed URLs, versions, reviewed metadata.
 * Every change writes a journal entry in the same transaction, so no change can be missed by the event pipeline.
 */
@Service
public class AssetService {
    private final AssetRepository assets;
    private final AssetVersionRepository versions;
    private final BusinessRules rules;
    private final BlobStorage storage;
    private final Journal journal;
    private final MetadataSuggester suggester;
    private final ActivityLog activity;

    public AssetService(AssetRepository assets, AssetVersionRepository versions, BusinessRules rules, BlobStorage storage,
                        Journal journal, MetadataSuggester suggester, ActivityLog activity) {
        this.assets = assets;
        this.versions = versions;
        this.rules = rules;
        this.storage = storage;
        this.journal = journal;
        this.suggester = suggester;
        this.activity = activity;
    }

    @Transactional
    public UploadTicket initiateUpload(InitiateUploadRequest req) {
        List<String> errors = rules.check(req.fileName(), req.fileSize(), req.metadata(), true);
        if (assets.findByFolderAndFileName(req.folder(), req.fileName()).isPresent()) {
            errors.add("An asset with this name already exists in " + req.folder() + ": upload a new version instead");
        }
        if (!errors.isEmpty()) {
            activity.error("Asset API", "Rejected " + req.fileName() + ": " + String.join("; ", errors));
            throw new ValidationFailedException(errors);
        }
        Asset a = new Asset(req.fileName(), req.folder(), mime(req.mimeType()), req.ownerApp());
        Map<String, String> m = req.metadata();
        a.setTitle(m.get("title"));
        a.setProduct(m.get("product"));
        a.setConfidentiality(m.get("confidentiality"));
        a.setDescription(m.getOrDefault("description", ""));
        assets.save(a);
        activity.ok("Asset API", "Business rules passed for " + req.fileName() + " (" + mb(req.fileSize()) + ")");
        return ticket(a, 1, req.fileSize(), "Initial upload", req.ownerApp());
    }

    @Transactional
    public UploadTicket initiateVersion(UUID assetId, InitiateVersionRequest req) {
        Asset a = find(assetId);
        if (!a.getOwnerApp().equals(req.requestedBy())) {
            throw new ValidationFailedException(List.of("Only the owning app (" + a.getOwnerApp() + ") can add versions"));
        }
        List<String> errors = rules.check(a.getFileName(), req.fileSize(), Map.of(), false);
        if (!errors.isEmpty()) {
            activity.error("Asset API", "Rejected new version of " + a.getFileName() + ": " + String.join("; ", errors));
            throw new ValidationFailedException(errors);
        }
        activity.ok("Asset API", "Business rules passed for new version of " + a.getFileName());
        return ticket(a, a.getCurrentVersion() + 1, req.fileSize(), req.comment() == null ? "New version" : req.comment(), req.requestedBy());
    }

    private UploadTicket ticket(Asset a, int version, long size, String comment, String by) {
        String key = a.getId() + "/v" + version + "/" + a.getFileName();
        versions.save(new AssetVersion(a.getId(), version, key, size, comment, by));
        String url = storage.uploadUrl(key, a.getMimeType());
        activity.ok("Asset API", "Signed upload URL issued for " + a.getFileName() + " v" + version + " (client uploads directly to storage)");
        return new UploadTicket(a.getId(), version, url, "PUT", Map.of("Content-Type", a.getMimeType()),
                "/api/assets/" + a.getId() + "/versions/" + version + "/complete",
                "Upload the file straight to storage with this URL, then call completeUrl. The file never passes through the Asset API.");
    }

    @Transactional
    public AssetView complete(UUID assetId, int version) {
        Asset a = find(assetId);
        AssetVersion v = versions.findByAssetIdAndVersionNumber(assetId, version)
                .orElseThrow(() -> new NotFoundException("No upload for version " + version));
        if (v.getState() == AssetVersion.State.STORED) return view(a);
        long size = storage.size(v.getStorageKey())
                .orElseThrow(() -> new ValidationFailedException(List.of("File not found in storage: upload it before completing")));
        v.setSizeBytes(size);
        v.setState(AssetVersion.State.STORED);
        boolean isNew = a.getStatus() == Asset.Status.UPLOADING;
        a.setCurrentVersion(version);
        if (isNew) a.setStatus(Asset.Status.DRAFT);
        a.touch();
        activity.ok("Blob storage", "Found " + a.getFileName() + " v" + version + " (" + mb(size) + "), uploaded directly by the client");
        activity.ok("Asset API", isNew ? "Asset created: " + a.getId() + " v1, status Draft" : "New version stored: v" + version + ", history kept");
        journal.record(isNew ? "asset.created" : "asset.updated", a);
        journal.record("asset.processing_completed", a); // renditions/tags done: technical event, filtered later
        return view(a);
    }

    @Transactional(readOnly = true)
    public MetadataSuggester.Suggestion suggest(UUID assetId) {
        Asset a = find(assetId);
        var s = suggester.suggest(a);
        activity.ok("AI suggester", s.tags().size() + " tags suggested for " + a.getFileName() + "; waiting for human review");
        return s;
    }

    @Transactional
    public AssetView approveMetadata(UUID assetId, ApproveMetadataRequest req) {
        Asset a = find(assetId);
        if (req.tags() == null || req.tags().isEmpty()) throw new ValidationFailedException(List.of("At least one tag is required"));
        a.setTitle(req.title());
        a.setDescription(req.description());
        a.setTagList(req.tags().stream().map(t -> t.trim().toLowerCase(Locale.ROOT)).filter(t -> !t.isEmpty()).distinct().toList());
        a.setStatus(Asset.Status.APPROVED);
        a.touch();
        activity.ok("Asset API", "Metadata approved by " + req.approvedBy() + (req.editedByUser() ? " (AI suggestion edited)" : " (AI suggestion accepted)"));
        journal.record("asset.metadata_updated", a);
        return view(a);
    }

    @Transactional
    public AssetView patch(UUID assetId, PatchAssetRequest req) {
        Asset a = find(assetId);
        if (req.status() != null) a.setStatus(Asset.Status.valueOf(req.status().toUpperCase(Locale.ROOT)));
        if (req.addTags() != null && !req.addTags().isEmpty()) {
            List<String> tags = new ArrayList<>(a.tagList());
            req.addTags().forEach(t -> { if (!tags.contains(t)) tags.add(t); });
            a.setTagList(tags);
        }
        a.touch();
        activity.ok("Asset API", "Asset " + a.getFileName() + " updated (status " + a.getStatus() + ")");
        journal.record("asset.metadata_updated", a);
        return view(a);
    }

    @Transactional
    public void delete(UUID assetId, String requestedBy) {
        Asset a = find(assetId);
        if (!a.getOwnerApp().equals(requestedBy)) {
            throw new ValidationFailedException(List.of("Only the owning app (" + a.getOwnerApp() + ") can delete this asset"));
        }
        journal.record("asset.deleted", a);
        for (AssetVersion v : versions.findByAssetIdOrderByVersionNumberDesc(assetId)) storage.delete(v.getStorageKey());
        versions.deleteByAssetId(assetId);
        assets.delete(a);
        activity.ok("Asset API", "Asset " + a.getFileName() + " deleted with all versions");
    }

    @Transactional(readOnly = true)
    public AssetView get(UUID id) { return view(find(id)); }

    @Transactional(readOnly = true)
    public List<AssetView> list() {
        return assets.findAll().stream().filter(a -> a.getStatus() != Asset.Status.UPLOADING)
                .sorted((x, y) -> y.getUpdatedAt().compareTo(x.getUpdatedAt())).map(this::view).toList();
    }

    Asset find(UUID id) {
        return assets.findById(id).orElseThrow(() -> new NotFoundException("Asset " + id + " not found"));
    }

    public AssetView view(Asset a) {
        List<AssetVersion> vs = versions.findByAssetIdOrderByVersionNumberDesc(a.getId()).stream()
                .filter(v -> v.getState() == AssetVersion.State.STORED).toList();
        String download = vs.isEmpty() ? null : storage.downloadUrl(vs.get(0).getStorageKey());
        return new AssetView(a.getId(), a.path(), a.getFileName(), a.getMimeType(), a.getTitle(), a.getDescription(),
                a.getProduct(), a.getConfidentiality(), a.tagList(), a.getStatus().name(), a.getCurrentVersion(), a.getOwnerApp(),
                a.getUpdatedAt(), vs.stream().map(v -> new VersionView(v.getVersionNumber(), v.getSizeBytes(), v.getComment(),
                v.getCreatedBy(), v.getCreatedAt())).toList(), download);
    }

    private static String mime(String m) { return m == null || m.isBlank() ? "application/octet-stream" : m; }
    private static String mb(long bytes) { return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0); }
}
