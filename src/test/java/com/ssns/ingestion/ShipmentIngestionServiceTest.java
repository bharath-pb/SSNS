package com.ssns.ingestion;

import com.ssns.common.ErrorCode;
import com.ssns.common.SsnsException;
import com.ssns.config.UploadProperties;
import com.ssns.domain.FileOutcome;
import com.ssns.domain.Item;
import com.ssns.domain.PoStatus;
import com.ssns.domain.PurchaseOrder;
import com.ssns.domain.PurchaseOrderLine;
import com.ssns.domain.ReasonCode;
import com.ssns.domain.Shipment;
import com.ssns.domain.ShipmentFile;
import com.ssns.domain.ShipmentLine;
import com.ssns.domain.ShipmentReject;
import com.ssns.domain.Supplier;
import com.ssns.repository.PurchaseOrderLineRepository;
import com.ssns.repository.PurchaseOrderRepository;
import com.ssns.repository.ShipmentFileRepository;
import com.ssns.repository.ShipmentLineRepository;
import com.ssns.repository.ShipmentRejectRepository;
import com.ssns.repository.ShipmentRepository;
import com.ssns.validation.RowValidationEngine;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.unit.DataSize;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ShipmentIngestionServiceTest {

    private static final UploadProperties UPLOAD_PROPERTIES = new UploadProperties(
            DataSize.ofKilobytes(1),
            100,
            List.of("csv"),
            List.of("text/csv"),
            List.of("supplier_code", "asn_number", "po_number", "po_line", "item_code", "quantity",
                    "ship_date", "expected_delivery_date", "carrier"));

    private static final String HEADER =
            "supplier_code,asn_number,po_number,po_line,item_code,quantity,ship_date,expected_delivery_date,carrier\n";

    private final ShipmentFileRepository shipmentFileRepository = mock(ShipmentFileRepository.class);
    private final ShipmentRepository shipmentRepository = mock(ShipmentRepository.class);
    private final ShipmentLineRepository shipmentLineRepository = mock(ShipmentLineRepository.class);
    private final ShipmentRejectRepository shipmentRejectRepository = mock(ShipmentRejectRepository.class);
    private final PurchaseOrderRepository purchaseOrderRepository = mock(PurchaseOrderRepository.class);
    private final PurchaseOrderLineRepository purchaseOrderLineRepository = mock(PurchaseOrderLineRepository.class);

    private final ShipmentIngestionService service = new ShipmentIngestionService(
            shipmentFileRepository, shipmentRepository, shipmentLineRepository, shipmentRejectRepository,
            purchaseOrderRepository, purchaseOrderLineRepository, new RowValidationEngine(UPLOAD_PROPERTIES),
            new SimpleMeterRegistry());

    private final Supplier supplier = TestSupport.supplier(1, "SUP-001");
    private final PurchaseOrder po = TestSupport.purchaseOrder(1, "PO-1001", supplier, PoStatus.OPEN);
    private final Item item = TestSupport.item(1, "ITM-1001");
    private final PurchaseOrderLine line1 = TestSupport.purchaseOrderLine(1, po, 1, item, 100);

    @BeforeEach
    void setUp() {
        given(shipmentFileRepository.findBySupplier_IdAndContentSha256(anyLong(), anyString())).willReturn(Optional.empty());
        given(purchaseOrderRepository.findByPoNumberIn(any())).willReturn(List.of(po));
        given(purchaseOrderLineRepository.lockByPurchaseOrderIdInOrderById(any())).willReturn(List.of(line1));
        given(shipmentRepository.findBySupplier_IdAndAsnNumberIn(anyLong(), any())).willReturn(List.of());
        given(shipmentFileRepository.save(any())).willAnswer(inv -> {
            ShipmentFile sf = inv.getArgument(0);
            ReflectionTestUtils.setField(sf, "id", 100L);
            return sf;
        });
        given(shipmentRepository.save(any())).willAnswer(inv -> {
            Shipment s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "id", 200L);
            return s;
        });
        given(shipmentLineRepository.save(any())).willAnswer(inv -> inv.getArgument(0));
        given(shipmentRejectRepository.save(any())).willAnswer(inv -> inv.getArgument(0));
    }

    private ValidatedFile fileOf(String csv) {
        CsvParser parser = new CsvParser();
        ParsedCsv parsed = parser.parse(csv);
        return new ValidatedFile("a.csv", "text/csv", csv.length(), "sha-" + csv.hashCode(), parsed);
    }

    @Test
    void duplicateFileIsRejectedBeforeAnyPersistence() {
        ShipmentFile existing = new ShipmentFile(supplier, "old.csv", "text/csv", 5, "dup-sha",
                FileOutcome.ACCEPTED, 1, 1, 0);
        ReflectionTestUtils.setField(existing, "publicId", java.util.UUID.randomUUID());
        given(shipmentFileRepository.findBySupplier_IdAndContentSha256(1L, "dup-sha"))
                .willReturn(Optional.of(existing));
        ValidatedFile file = new ValidatedFile("a.csv", "text/csv", 10, "dup-sha",
                new CsvParser().parse(HEADER + "SUP-001,ASN-1,PO-1001,1,ITM-1001,10,2026-12-10,2026-12-15,DHL\n"));

        assertThatThrownBy(() -> service.ingest(supplier, file))
                .isInstanceOf(SsnsException.class)
                .satisfies(e -> assertThat(((SsnsException) e).getCode()).isEqualTo(ErrorCode.DUPLICATE_FILE));

        verify(purchaseOrderRepository, never()).findByPoNumberIn(any());
    }

    @Test
    void acceptsAValidRowAndPersistsShipmentAndLineAndUpdatesOpenQty() {
        ValidatedFile file = fileOf(HEADER + "SUP-001,ASN-1,PO-1001,1,ITM-1001,10,2026-12-10,2026-12-15,DHL\n");

        IngestionResult result = service.ingest(supplier, file);

        assertThat(result.shipmentFile().getOutcome()).isEqualTo(FileOutcome.ACCEPTED);
        assertThat(result.shipmentFile().getAcceptedRows()).isEqualTo(1);
        assertThat(result.shipmentFile().getRejectedRows()).isEqualTo(0);
        assertThat(result.shipments()).containsExactly(new ShipmentSummary("ASN-1", 1));
        assertThat(line1.getShippedQty()).isEqualTo(10);
        verify(shipmentRejectRepository, never()).save(any());
    }

    @Test
    void rejectsAnInvalidRowAndRecordsTheReason() {
        ValidatedFile file = fileOf(HEADER + "SUP-001,ASN-1,PO-9999,1,ITM-1001,10,2026-12-10,2026-12-15,DHL\n");

        IngestionResult result = service.ingest(supplier, file);

        assertThat(result.shipmentFile().getOutcome()).isEqualTo(FileOutcome.REJECTED);
        assertThat(result.shipmentFile().getRejectedRows()).isEqualTo(1);
        assertThat(result.shipments()).isEmpty();

        var captor = org.mockito.ArgumentCaptor.forClass(ShipmentReject.class);
        verify(shipmentRejectRepository).save(captor.capture());
        assertThat(captor.getValue().getReasonCode()).isEqualTo(ReasonCode.PO_NOT_FOUND);
        assertThat(captor.getValue().getSourceLineNumber()).isEqualTo(2);
        assertThat(captor.getValue().getAsnNumber()).isEqualTo("ASN-1");
    }

    @Test
    void partiallyAcceptedWhenSomeRowsPassAndSomeFail() {
        ValidatedFile file = fileOf(HEADER
                + "SUP-001,ASN-1,PO-1001,1,ITM-1001,10,2026-12-10,2026-12-15,DHL\n"
                + "SUP-001,ASN-1,PO-9999,1,ITM-1001,5,2026-12-10,2026-12-15,DHL\n");

        IngestionResult result = service.ingest(supplier, file);

        assertThat(result.shipmentFile().getOutcome()).isEqualTo(FileOutcome.PARTIALLY_ACCEPTED);
        assertThat(result.shipmentFile().getTotalRows()).isEqualTo(2);
        assertThat(result.shipmentFile().getAcceptedRows()).isEqualTo(1);
        assertThat(result.shipmentFile().getRejectedRows()).isEqualTo(1);
    }

    /** Builds domain entities with reflectively-set ids, same approach as validation.TestFixtures. */
    private static final class TestSupport {
        static Supplier supplier(long id, String code) {
            Supplier s = new Supplier(code, code + " name", true);
            ReflectionTestUtils.setField(s, "id", id);
            return s;
        }

        static PurchaseOrder purchaseOrder(long id, String poNumber, Supplier supplier, PoStatus status) {
            PurchaseOrder po = new PurchaseOrder(poNumber, supplier, status,
                    java.time.LocalDate.of(2026, 11, 1), java.time.LocalDate.of(2026, 12, 31));
            ReflectionTestUtils.setField(po, "id", id);
            return po;
        }

        static Item item(long id, String itemCode) {
            Item item = new Item(itemCode, itemCode + " description", "EA");
            ReflectionTestUtils.setField(item, "id", id);
            return item;
        }

        static PurchaseOrderLine purchaseOrderLine(long id, PurchaseOrder po, int lineNumber, Item item, int orderedQty) {
            PurchaseOrderLine line = new PurchaseOrderLine(po, lineNumber, item, orderedQty);
            ReflectionTestUtils.setField(line, "id", id);
            return line;
        }
    }
}
