package com.example.dam.asset;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Request and response bodies of the Asset API. */
public final class Dtos {
    private Dtos() {}

    public record InitiateUploadRequest(@NotBlank String fileName, @Positive long fileSize, String mimeType,
                                        @NotBlank String folder, @NotBlank String ownerApp, Map<String, String> metadata) {}

    public record InitiateVersionRequest(@Positive long fileSize, String mimeType, String comment, @NotBlank String requestedBy) {}

    public record UploadTicket(UUID assetId, int version, String uploadUrl, String method, Map<String, String> headers,
                               String completeUrl, String note) {}

    public record ApproveMetadataRequest(@NotBlank String title, String description, List<String> tags,
                                         @NotBlank String approvedBy, boolean editedByUser) {}

    public record PatchAssetRequest(String status, List<String> addTags) {}

    public record VersionView(int version, long sizeBytes, String comment, String createdBy, Instant createdAt) {}

    public record AssetView(UUID id, String path, String fileName, String mimeType, String title, String description,
                            String product, String confidentiality, List<String> tags, String status, int currentVersion,
                            String ownerApp, Instant updatedAt, List<VersionView> versions, String downloadUrl) {}
}
