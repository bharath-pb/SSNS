package com.ssns.repository;

import com.ssns.domain.ShipmentFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ShipmentFileRepository extends JpaRepository<ShipmentFile, Long> {

    Optional<ShipmentFile> findByPublicId(UUID publicId);

    /** Backs the DUPLICATE_FILE (409) check: same supplier + SHA-256 already processed. */
    Optional<ShipmentFile> findBySupplier_IdAndContentSha256(Long supplierId, String contentSha256);
}
