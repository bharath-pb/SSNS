package com.ssns.repository;

import com.ssns.domain.ShipmentReject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRejectRepository extends JpaRepository<ShipmentReject, Long> {

    /** Backs GET /api/v1/shipment-notices/{fileId}/rejects. */
    Page<ShipmentReject> findByShipmentFile_IdOrderBySourceLineNumber(Long shipmentFileId, Pageable pageable);
}
