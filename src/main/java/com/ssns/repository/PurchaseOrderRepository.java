package com.ssns.repository;

import com.ssns.domain.PurchaseOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    Optional<PurchaseOrder> findByPoNumber(String poNumber);

    /** Used by the ingestion flow to resolve every PO referenced in an uploaded file in one query. */
    List<PurchaseOrder> findByPoNumberIn(Collection<String> poNumbers);
}
