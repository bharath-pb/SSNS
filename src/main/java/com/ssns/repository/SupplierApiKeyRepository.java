package com.ssns.repository;

import com.ssns.domain.SupplierApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SupplierApiKeyRepository extends JpaRepository<SupplierApiKey, Long> {

    /** Supplier is fetched eagerly: callers use it after this transaction has ended. */
    @Query("SELECT k FROM SupplierApiKey k JOIN FETCH k.supplier WHERE k.keySha256 = :keySha256")
    Optional<SupplierApiKey> findWithSupplierByKeySha256(@Param("keySha256") String keySha256);

    List<SupplierApiKey> findBySupplier_IdOrderByIdAsc(Long supplierId);

    Optional<SupplierApiKey> findByIdAndSupplier_Id(Long id, Long supplierId);
}
