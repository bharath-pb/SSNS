package com.ssns.ingestion;

import com.ssns.common.ErrorCode;
import com.ssns.common.SsnsException;
import com.ssns.domain.FileOutcome;
import com.ssns.domain.PurchaseOrder;
import com.ssns.domain.PurchaseOrderLine;
import com.ssns.domain.Shipment;
import com.ssns.domain.ShipmentFile;
import com.ssns.domain.ShipmentLine;
import com.ssns.domain.ShipmentReject;
import com.ssns.domain.ShipmentStatus;
import com.ssns.domain.Supplier;
import com.ssns.repository.PurchaseOrderLineRepository;
import com.ssns.repository.PurchaseOrderRepository;
import com.ssns.repository.ShipmentFileRepository;
import com.ssns.repository.ShipmentLineRepository;
import com.ssns.repository.ShipmentRejectRepository;
import com.ssns.repository.ShipmentRepository;
import com.ssns.validation.AsnHeaderSnapshot;
import com.ssns.validation.FieldFormats;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowValidationEngine;
import com.ssns.validation.ValidationContext;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Persists one uploaded, already file-validated CSV (SYSTEM_DESIGN.md section 4): duplicate-file
 * check, row-by-row validation against preloaded (and row-locked) reference data, then the
 * accepted shipments/lines and rejected rows, all in a single transaction.
 */
@Service
public class ShipmentIngestionService {

    private final ShipmentFileRepository shipmentFileRepository;
    private final ShipmentRepository shipmentRepository;
    private final ShipmentLineRepository shipmentLineRepository;
    private final ShipmentRejectRepository shipmentRejectRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderLineRepository purchaseOrderLineRepository;
    private final RowValidationEngine validationEngine;
    private final MeterRegistry meterRegistry;

    public ShipmentIngestionService(ShipmentFileRepository shipmentFileRepository,
                                     ShipmentRepository shipmentRepository,
                                     ShipmentLineRepository shipmentLineRepository,
                                     ShipmentRejectRepository shipmentRejectRepository,
                                     PurchaseOrderRepository purchaseOrderRepository,
                                     PurchaseOrderLineRepository purchaseOrderLineRepository,
                                     RowValidationEngine validationEngine,
                                     MeterRegistry meterRegistry) {
        this.shipmentFileRepository = shipmentFileRepository;
        this.shipmentRepository = shipmentRepository;
        this.shipmentLineRepository = shipmentLineRepository;
        this.shipmentRejectRepository = shipmentRejectRepository;
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.purchaseOrderLineRepository = purchaseOrderLineRepository;
        this.validationEngine = validationEngine;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public IngestionResult ingest(Supplier supplier, ValidatedFile file) {
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            IngestionResult result = doIngest(supplier, file);
            sample.stop(meterRegistry.timer("ssns.upload.duration"));
            return result;
        } catch (RuntimeException e) {
            sample.stop(meterRegistry.timer("ssns.upload.duration", "outcome", "error"));
            throw e;
        }
    }

    private IngestionResult doIngest(Supplier supplier, ValidatedFile file) {
        rejectIfDuplicate(supplier, file);

        List<CsvRow> rows = file.csv().rows();
        ValidationContext ctx = buildContext(supplier, rows);

        List<AcceptedRow> accepted = new ArrayList<>();
        List<PendingReject> pendingRejects = new ArrayList<>();
        for (CsvRow row : rows) {
            Optional<RowReject> reject = validationEngine.validate(row, ctx);
            if (reject.isPresent()) {
                pendingRejects.add(new PendingReject(row, reject.get()));
            } else {
                accepted.add(toAcceptedRow(row, ctx));
            }
        }
        // Only after validation: R14 already accounts for in-file reservations against the original open qty.
        accepted.forEach(a -> a.purchaseOrderLine().addShippedQty(a.quantity()));

        FileOutcome outcome = outcomeFor(accepted.size(), pendingRejects.size());
        ShipmentFile shipmentFile = shipmentFileRepository.save(new ShipmentFile(
                supplier, file.originalName(), file.contentType(), file.sizeBytes(), file.contentSha256(),
                outcome, rows.size(), accepted.size(), pendingRejects.size()));

        List<ShipmentSummary> shipments = saveAcceptedShipments(shipmentFile, supplier, accepted, ctx);
        saveRejects(shipmentFile, pendingRejects);

        recordMetrics(outcome, accepted.size(), pendingRejects.size());

        return new IngestionResult(shipmentFile, shipments);
    }

    /** SYSTEM_DESIGN.md section 12: per-outcome file counts, accepted/rejected rows, and reject reasons. */
    private void recordMetrics(FileOutcome outcome, int acceptedCount, int rejectedCount) {
        meterRegistry.counter("ssns.upload.files", "outcome", outcome.name()).increment();
        meterRegistry.counter("ssns.upload.rows", "result", "accepted").increment(acceptedCount);
        meterRegistry.counter("ssns.upload.rows", "result", "rejected").increment(rejectedCount);
    }

    private void rejectIfDuplicate(Supplier supplier, ValidatedFile file) {
        shipmentFileRepository.findBySupplier_IdAndContentSha256(supplier.getId(), file.contentSha256())
                .ifPresent(existing -> {
                    throw new SsnsException(ErrorCode.DUPLICATE_FILE,
                            "This file was already processed for supplier " + supplier.getSupplierCode() + ".",
                            Map.of("existingFileId", existing.getPublicId()));
                });
    }

    /** One query for the referenced POs, one locking query for their lines, one query for existing ASNs. */
    private ValidationContext buildContext(Supplier supplier, List<CsvRow> rows) {
        Set<String> poNumbers = distinctValues(rows, "po_number");
        Map<String, PurchaseOrder> posByNumber = purchaseOrderRepository.findByPoNumberIn(poNumbers).stream()
                .collect(Collectors.toMap(PurchaseOrder::getPoNumber, Function.identity()));

        List<Long> poIds = posByNumber.values().stream().map(PurchaseOrder::getId).toList();
        Map<String, PurchaseOrderLine> linesByKey = poIds.isEmpty() ? Map.of()
                : purchaseOrderLineRepository.lockByPurchaseOrderIdInOrderById(poIds).stream()
                        .collect(Collectors.toMap(
                                line -> ValidationContext.poLineKey(line.getPurchaseOrder().getPoNumber(), line.getLineNumber()),
                                Function.identity()));

        Set<String> asnNumbers = distinctValues(rows, "asn_number");
        Set<String> existingAsnNumbers = shipmentRepository
                .findBySupplier_IdAndAsnNumberIn(supplier.getId(), asnNumbers).stream()
                .map(Shipment::getAsnNumber)
                .collect(Collectors.toSet());

        return new ValidationContext(supplier.getSupplierCode(), posByNumber, linesByKey, existingAsnNumbers);
    }

    private static Set<String> distinctValues(List<CsvRow> rows, String column) {
        return rows.stream().map(r -> r.get(column))
                .filter(StringUtils::hasText)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static AcceptedRow toAcceptedRow(CsvRow row, ValidationContext ctx) {
        String poNumber = row.get("po_number");
        int lineNumber = FieldFormats.parseInt(row.get("po_line")).orElseThrow();
        int quantity = FieldFormats.parseInt(row.get("quantity")).orElseThrow();
        PurchaseOrderLine line = ctx.findPurchaseOrderLine(poNumber, lineNumber).orElseThrow();
        return new AcceptedRow(row.get("asn_number"), row.lineNumber(), line, quantity);
    }

    private static FileOutcome outcomeFor(int acceptedCount, int rejectedCount) {
        if (acceptedCount == 0) {
            return FileOutcome.REJECTED;
        }
        return rejectedCount == 0 ? FileOutcome.ACCEPTED : FileOutcome.PARTIALLY_ACCEPTED;
    }

    /** One shipment per ASN with at least one accepted row (policy 7: no shipment for zero accepted rows). */
    private List<ShipmentSummary> saveAcceptedShipments(ShipmentFile shipmentFile, Supplier supplier,
                                                         List<AcceptedRow> accepted, ValidationContext ctx) {
        Map<String, List<AcceptedRow>> byAsn = accepted.stream()
                .collect(Collectors.groupingBy(AcceptedRow::asnNumber, LinkedHashMap::new, Collectors.toList()));

        List<ShipmentSummary> summaries = new ArrayList<>();
        for (Map.Entry<String, List<AcceptedRow>> entry : byAsn.entrySet()) {
            String asnNumber = entry.getKey();
            AsnHeaderSnapshot header = ctx.getReferenceHeader(asnNumber).orElseThrow();
            Shipment shipment = shipmentRepository.save(new Shipment(shipmentFile, supplier, asnNumber,
                    header.shipDate(), header.expectedDeliveryDate(), header.carrier(), header.trackingNumber(),
                    ShipmentStatus.IN_TRANSIT));

            for (AcceptedRow row : entry.getValue()) {
                shipmentLineRepository.save(new ShipmentLine(
                        shipment, row.purchaseOrderLine(), row.sourceLineNumber(), row.quantity()));
            }
            summaries.add(new ShipmentSummary(asnNumber, entry.getValue().size()));
        }
        return summaries;
    }

    private void saveRejects(ShipmentFile shipmentFile, List<PendingReject> pendingRejects) {
        for (PendingReject pending : pendingRejects) {
            CsvRow row = pending.row();
            RowReject reject = pending.reject();
            shipmentRejectRepository.save(new ShipmentReject(
                    shipmentFile, row.lineNumber(), blankToNull(row.get("asn_number")),
                    reject.reasonCode(), reject.message(), reject.fieldName(), reject.originalValue(), row.rawLine()));
            meterRegistry.counter("ssns.reject.reasons", "code", reject.reasonCode().name()).increment();
        }
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    private record PendingReject(CsvRow row, RowReject reject) {
    }
}
