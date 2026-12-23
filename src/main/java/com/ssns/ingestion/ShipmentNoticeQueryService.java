package com.ssns.ingestion;

import com.ssns.common.ErrorCode;
import com.ssns.common.SsnsException;
import com.ssns.domain.ShipmentFile;
import com.ssns.domain.ShipmentReject;
import com.ssns.domain.Supplier;
import com.ssns.repository.ShipmentFileRepository;
import com.ssns.repository.ShipmentRejectRepository;
import com.ssns.repository.ShipmentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Read side for processed files: summaries and paged rejects (SYSTEM_DESIGN.md section 10). */
@Service
@Transactional(readOnly = true)
public class ShipmentNoticeQueryService {

    private final ShipmentFileRepository shipmentFileRepository;
    private final ShipmentRepository shipmentRepository;
    private final ShipmentRejectRepository shipmentRejectRepository;

    public ShipmentNoticeQueryService(ShipmentFileRepository shipmentFileRepository,
                                      ShipmentRepository shipmentRepository,
                                      ShipmentRejectRepository shipmentRejectRepository) {
        this.shipmentFileRepository = shipmentFileRepository;
        this.shipmentRepository = shipmentRepository;
        this.shipmentRejectRepository = shipmentRejectRepository;
    }

    public IngestionResult getSummary(Supplier supplier, UUID fileId) {
        ShipmentFile file = findOwnedFile(supplier, fileId);
        List<ShipmentSummary> shipments = shipmentRepository.countLinesByShipmentFileId(file.getId()).stream()
                .map(c -> new ShipmentSummary(c.getAsnNumber(), Math.toIntExact(c.getLines())))
                .toList();
        return new IngestionResult(file, shipments);
    }

    public Page<ShipmentReject> getRejects(Supplier supplier, UUID fileId, int page, int size) {
        ShipmentFile file = findOwnedFile(supplier, fileId);
        return shipmentRejectRepository.findByShipmentFile_IdOrderBySourceLineNumber(
                file.getId(), PageRequest.of(page, size));
    }

    public Optional<ShipmentFile> findBySupplierAndHash(Supplier supplier, String contentSha256) {
        return shipmentFileRepository.findBySupplier_IdAndContentSha256(supplier.getId(), contentSha256);
    }

    /** Another supplier's file is reported as not found, so file ids cannot be probed across suppliers. */
    private ShipmentFile findOwnedFile(Supplier supplier, UUID fileId) {
        return shipmentFileRepository.findByPublicId(fileId)
                .filter(f -> Objects.equals(f.getSupplier().getId(), supplier.getId()))
                .orElseThrow(() -> new SsnsException(ErrorCode.FILE_NOT_FOUND,
                        "No processed file " + fileId + " for supplier " + supplier.getSupplierCode() + "."));
    }
}
