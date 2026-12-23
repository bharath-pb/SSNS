package com.ssns.repository;

import com.ssns.domain.Shipment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    /** Backs rule R7 (ASN_ALREADY_EXISTS): which of this file's ASNs already exist for the supplier. */
    List<Shipment> findBySupplier_IdAndAsnNumberIn(Long supplierId, Collection<String> asnNumbers);

    /** Shipments created by one uploaded file, with their line counts, in creation order. */
    @Query("SELECT s.asnNumber AS asnNumber, COUNT(l) AS lines FROM ShipmentLine l JOIN l.shipment s "
            + "WHERE s.shipmentFile.id = :fileId GROUP BY s.id, s.asnNumber ORDER BY s.id")
    List<AsnLineCount> countLinesByShipmentFileId(@Param("fileId") Long shipmentFileId);

    interface AsnLineCount {
        String getAsnNumber();

        long getLines();
    }
}
