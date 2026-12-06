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
 * The Asset API's core: business rules, direct upload through signed URLs, versions (same name = new version), reviewed metadata.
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

    /**
     * Same folder and file name as an existing asset: the upload becomes the next version of that asset,
     * with the same asset ID (AEM behaviour). Otherwise a new asset is created.
     */
    @Transactional
    public UploadTicket initiateUpload(InitiateUploadRequest req) {
        Asset existing = assets.findByFolderAndFileName(req.folder(), req.fileName()).orElse(null);
        if (existing != null && !existing.isStored()) { // an earlier first upload never completed: start again
            discard(existing);
            existing = null;
        }
        boolean newVersion = existing != null;
        List<String> errors = rules.check(req.fileName(), req.fileSize(), req.metadata(), !newVersion);
        if (newVersion && !existing.getOwnerApp().equals(req.ownerApp())) {
            errors.add("Only the owning app (" + existing.getOwnerApp() + ") can add versions to " + existing.path());
        }
        if (!errors.isEmpty()) {
            activity.error("Asset API", "Rejected " + req.fileName() + ": " + String.join("; ", errors));
            throw new ValidationFailedException(errors);
        }
        if (newVersion) {
            int next = versions.findByAssetIdOrderByVersionNumberDesc(existing.getId()).stream()
                    .mapToInt(AssetVersion::getVersionNumber).max().orElse(0) + 1;
            activity.ok("Asset API", "Business rules passed. " + req.fileName() + " already exists: this upload becomes v" + next
                    + " of asset " + existing.getId().toString().substring(0, 8));
            return ticket(existing, next, true, req.fileSize(), "New version", req.ownerApp());
        }
        Asset a = new Asset(req.fileName(), req.folder(), mime(req.mimeType()), req.ownerApp());
        Map<String, String> m = req.metadata();
        a.setTitle(m.get("title"));
        a.setProduct(m.get("product"));
        a.setConfidentiality(m.get("confidentiality"));
        a.setDescription(m.getOrDefault("description", ""));
        assets.save(a);
        activity.ok("Asset API", "Business rules passed for " + req.fileName() + " (" + mb(req.fileSize()) + ")");
        return ticket(a, 1, false, req.fileSize(), "Initial upload", req.ownerApp());
    }

    private UploadTicket ticket(Asset a, int version, boolean newVersion, long size, String comment, String by) {
        String key = a.getId() + "/v" + version + "/" + a.getFileName();
        versions.save(new AssetVersion(a.getId(), version, key, size, comment, by));
        String url = storage.uploadUrl(key, a.getMimeType());
        activity.ok("Asset API", "Signed upload URL issued for " + a.getFileName() + " v" + version + " (client uploads directly to storage)");
        return new UploadTicket(a.getId(), version, newVersion, url, "PUT", Map.of("Content-Type", a.getMimeType()),
                "/api/assets/" + a.getId() + "/versions/" + version + "/complete",
                "Upload the file straight to storage with this URL, then call completeUrl. The file never passes through the Asset API.");
    }

    /**
     * Confirms the file is in storage. If a check fails now that the file is there (size differs from what was
     * declared, or is over the limit), the file is deleted and, for a first upload, the asset too: it never existed.
     */
    @Transactional(noRollbackFor = ValidationFailedException.class)
    public AssetView complete(UUID assetId, int version) {
        Asset a = find(assetId);
        AssetVersion v = versions.findByAssetIdAndVersionNumber(assetId, version)
                .orElseThrow(() -> new NotFoundException("No upload for version " + version));
        if (v.getState() == AssetVersion.State.STORED) return view(a);
        long size = storage.size(v.getStorageKey())
                .orElseThrow(() -> new ValidationFailedException(List.of("File not found in storage: upload it before completing")));
        List<String> errors = rules.check(a.getFileName(), size, Map.of(), false);
        if (size != v.getSizeBytes()) errors.add("Uploaded file is " + size + " bytes but " + v.getSizeBytes() + " were declared");
        boolean isNew = !a.isStored();
        if (!errors.isEmpty()) {
            storage.delete(v.getStorageKey());
            if (isNew) {
                discard(a);
                activity.error("Asset API", "Check failed after upload, file and asset deleted (no event): " + String.join("; ", errors));
            } else {
                versions.delete(v);
                activity.error("Asset API", "Check failed after upload, v" + version + " deleted, v" + a.getCurrentVersion()
                        + " stays current (no event): " + String.join("; ", errors));
            }
            throw new ValidationFailedException(errors);
        }
        v.setState(AssetVersion.State.STORED);
        a.setCurrentVersion(version);
        a.touch();
        activity.ok("Blob storage", "Found " + a.getFileName() + " v" + version + " (" + mb(size) + "), uploaded directly by the client");
        activity.ok("Asset API", isNew ? "Asset created: " + a.getId() + " v1"
                : "New version v" + version + " is now current for asset " + a.getId().toString().substring(0, 8) + " (same ID, history kept)");
        journal.record(isNew ? "asset.created" : "asset.updated", a);
        journal.record("asset.processing_completed", a); // renditions/tags done: technical event, filtered later
        return view(a);
    }

    private void discard(Asset a) {
        for (AssetVersion v : versions.findByAssetIdOrderByVersionNumberDesc(a.getId())) storage.delete(v.getStorageKey());
        versions.deleteByAssetId(a.getId());
        assets.delete(a);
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
        a.touch();
        activity.ok("Asset API", "Metadata saved, approved by " + req.approvedBy() + (req.editedByUser() ? " (AI suggestion edited)" : " (AI suggestion accepted)"));
        journal.record("asset.metadata_updated", a);
        return view(a);
    }

    @Transactional
    public AssetView patch(UUID assetId, PatchAssetRequest req) {
        Asset a = find(assetId);
        if (req.addTags() == null || req.addTags().isEmpty()) throw new ValidationFailedException(List.of("Give at least one tag to add"));
        if (req.addTags() != null && !req.addTags().isEmpty()) {
            List<String> tags = new ArrayList<>(a.tagList());
            req.addTags().forEach(t -> { if (!tags.contains(t)) tags.add(t); });
            a.setTagList(tags);
        }
        a.touch();
        activity.ok("Asset API", "Tags added to " + a.getFileName() + ": " + String.join(", ", req.addTags() == null ? List.of() : req.addTags()));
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
        return assets.findAll().stream().filter(Asset::isStored)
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
                a.getProduct(), a.getConfidentiality(), a.tagList(), a.getCurrentVersion(), a.getOwnerApp(),
                a.getUpdatedAt(), vs.stream().map(v -> new VersionView(v.getVersionNumber(), v.getSizeBytes(), v.getComment(),
                v.getCreatedBy(), v.getCreatedAt())).toList(), download);
    }

    private static String mime(String m) { return m == null || m.isBlank() ? "application/octet-stream" : m; }
    private static String mb(long bytes) { return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0); }
}
