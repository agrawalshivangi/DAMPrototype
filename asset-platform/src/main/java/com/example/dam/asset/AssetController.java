package com.example.dam.asset;

import com.example.dam.ai.MetadataSuggester;
import com.example.dam.asset.Dtos.*;
import com.example.dam.search.NaturalLanguageSearch;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** The Asset API: one entry point for every app. */
@RestController
@RequestMapping("/api")
@Tag(name = "Asset API", description = "One entry point for every app: upload, versions, metadata, search")
public class AssetController {
    private final AssetService service;
    private final NaturalLanguageSearch search;

    public AssetController(AssetService service, NaturalLanguageSearch search) {
        this.service = service;
        this.search = search;
    }

    @Operation(summary = "Start an upload (step 1 of direct binary upload)",
            description = "Checks the business rules and returns a signed URL. The client uploads the file straight to storage with it. "
                    + "Same file name as an existing asset = next version of that asset (same asset ID), as in AEM.")
    @PostMapping("/assets/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadTicket initiateUpload(@Valid @RequestBody InitiateUploadRequest req) { return service.initiateUpload(req); }

    @Operation(summary = "Complete an upload (step 3)",
            description = "Confirms the file is in storage. The asset or new version becomes current and AssetCreated / AssetUpdated follows. "
                    + "If a check fails here, the file (and a new asset) is deleted.")
    @PostMapping("/assets/{id}/versions/{version}/complete")
    public AssetView complete(@PathVariable UUID id, @PathVariable int version) { return service.complete(id, version); }

    @Operation(summary = "List all assets", description = "Newest first.")
    @GetMapping("/assets")
    public List<AssetView> list() { return service.list(); }

    @Operation(summary = "Get one asset by ID", description = "Metadata, version history and a signed download URL. Apps keep only the ID, never a copy.")
    @GetMapping("/assets/{id}")
    public AssetView get(@PathVariable UUID id) { return service.get(id); }

    @Operation(summary = "AI metadata suggestion (simulated)",
            description = "Suggested title, description and tags with confidence. Nothing is saved until a person approves. In the target design: AEM Smart Tags.")
    @GetMapping("/assets/{id}/suggestions")
    public MetadataSuggester.Suggestion suggestions(@PathVariable UUID id) { return service.suggest(id); }

    @Operation(summary = "Save reviewed metadata", description = "A person approves or edits the AI suggestion. AssetUpdated follows.")
    @PutMapping("/assets/{id}/metadata")
    public AssetView approve(@PathVariable UUID id, @Valid @RequestBody ApproveMetadataRequest req) { return service.approveMetadata(id, req); }

    @Operation(summary = "Add tags", description = "AssetUpdated follows.")
    @PatchMapping("/assets/{id}")
    public AssetView patch(@PathVariable UUID id, @RequestBody PatchAssetRequest req) { return service.patch(id, req); }

    @Operation(summary = "Delete an asset with all versions", description = "AssetDeleted follows.")
    @DeleteMapping("/assets/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) { service.delete(id); }

    @Operation(summary = "Natural-language search (simulated)",
            description = "Body: {\"query\": \"latest running shoe images\"}. Returns how the question was understood, the equivalent AEM QueryBuilder query, and the hits.")
    @PostMapping("/search")
    public NaturalLanguageSearch.Result search(@RequestBody Map<String, String> body) { return search.search(body.getOrDefault("query", "")); }
}
