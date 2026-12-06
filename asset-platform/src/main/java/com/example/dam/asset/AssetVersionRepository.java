package com.example.dam.asset;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetVersionRepository extends JpaRepository<AssetVersion, Long> {
    List<AssetVersion> findByAssetIdOrderByVersionNumberDesc(UUID assetId);
    Optional<AssetVersion> findByAssetIdAndVersionNumber(UUID assetId, int versionNumber);
    void deleteByAssetId(UUID assetId);
}
