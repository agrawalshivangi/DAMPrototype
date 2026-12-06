package com.example.dam.asset;

import com.example.dam.ai.MetadataSuggester;
import com.example.dam.asset.Dtos.*;
import com.example.dam.search.NaturalLanguageSearch;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** The Asset API: one entry point for every app. */
@RestController
@RequestMapping("/api")
public class AssetController {
    private final AssetService service;
    private final NaturalLanguageSearch search;

    public AssetController(AssetService service, NaturalLanguageSearch search) {
        this.service = service;
        this.search = search;
    }

    /** Step 1 of an upload: business rules, then a signed URL for direct upload to storage. */
    @PostMapping("/assets/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadTicket initiateUpload(@Valid @RequestBody InitiateUploadRequest req) { return service.initiateUpload(req); }

    @PostMapping("/assets/{id}/versions/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadTicket initiateVersion(@PathVariable UUID id, @Valid @RequestBody InitiateVersionRequest req) { return service.initiateVersion(id, req); }

    /** Step 3 of an upload: confirm the file is in storage; the asset or version becomes live and an event is journaled. */
    @PostMapping("/assets/{id}/versions/{version}/complete")
    public AssetView complete(@PathVariable UUID id, @PathVariable int version) { return service.complete(id, version); }

    @GetMapping("/assets")
    public List<AssetView> list() { return service.list(); }

    @GetMapping("/assets/{id}")
    public AssetView get(@PathVariable UUID id) { return service.get(id); }

    /** AI-suggested metadata. Never saved until a person approves it via PUT /metadata. */
    @GetMapping("/assets/{id}/suggestions")
    public MetadataSuggester.Suggestion suggestions(@PathVariable UUID id) { return service.suggest(id); }

    @PutMapping("/assets/{id}/metadata")
    public AssetView approve(@PathVariable UUID id, @Valid @RequestBody ApproveMetadataRequest req) { return service.approveMetadata(id, req); }

    @PatchMapping("/assets/{id}")
    public AssetView patch(@PathVariable UUID id, @RequestBody PatchAssetRequest req) { return service.patch(id, req); }

    @DeleteMapping("/assets/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @RequestParam String requestedBy) { service.delete(id, requestedBy); }

    @PostMapping("/search")
    public NaturalLanguageSearch.Result search(@RequestBody Map<String, String> body) { return search.search(body.getOrDefault("query", "")); }
}
