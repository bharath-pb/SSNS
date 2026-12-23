package com.ssns.repository;

import com.ssns.domain.PurchaseOrderLine;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface PurchaseOrderLineRepository extends JpaRepository<PurchaseOrderLine, Long> {

    /**
     * Locks every line of the given purchase orders {@code FOR UPDATE}, always in
     * ascending id order, so two concurrent uploads touching overlapping POs cannot
     * deadlock and cannot both ship more than a line's open quantity (SYSTEM_DESIGN.md
     * section 4, "Idempotency and crash safety").
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pol FROM PurchaseOrderLine pol "
            + "WHERE pol.purchaseOrder.id IN :purchaseOrderIds ORDER BY pol.id")
    List<PurchaseOrderLine> lockByPurchaseOrderIdInOrderById(
            @Param("purchaseOrderIds") Collection<Long> purchaseOrderIds);
}
