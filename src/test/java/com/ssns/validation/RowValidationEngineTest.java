package com.ssns.validation;

import com.ssns.config.UploadProperties;
import com.ssns.domain.Item;
import com.ssns.domain.PoStatus;
import com.ssns.domain.PurchaseOrder;
import com.ssns.domain.PurchaseOrderLine;
import com.ssns.domain.ReasonCode;
import com.ssns.domain.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RowValidationEngineTest {

    private static final UploadProperties UPLOAD_PROPERTIES = new UploadProperties(
            DataSize.ofKilobytes(1),
            100,
            List.of("csv"),
            List.of("text/csv"),
            List.of("supplier_code", "asn_number", "po_number", "po_line", "item_code", "quantity",
                    "ship_date", "expected_delivery_date", "carrier"));

    private final RowValidationEngine engine = new RowValidationEngine(UPLOAD_PROPERTIES);

    private final Supplier supplier = TestFixtures.supplier(1, "SUP-001");
    private final PurchaseOrder po = TestFixtures.purchaseOrder(1, "PO-1001", supplier, PoStatus.OPEN);
    private final Item item = TestFixtures.item(1, "ITM-1001");
    private final PurchaseOrderLine line1 = TestFixtures.purchaseOrderLine(1, po, 1, item, 100);
    private final PurchaseOrderLine line2 = TestFixtures.purchaseOrderLine(2, po, 2, item, 30);

    private ValidationContext newContext() {
        return new ValidationContext("SUP-001", Map.of("PO-1001", po),
                Map.of(ValidationContext.poLineKey("PO-1001", 1), line1,
                        ValidationContext.poLineKey("PO-1001", 2), line2),
                Set.of());
    }

    @Test
    void acceptsAValidRowAndRecordsItInTheContext() {
        ValidationContext ctx = newContext();

        assertThat(engine.validate(TestFixtures.validRow().build(), ctx)).isEmpty();
        assertThat(ctx.isLineAlreadyAccepted(ValidationContext.lineKey("ASN-1", "PO-1001", 1))).isTrue();
        assertThat(ctx.reservedQty(line1.getId())).isEqualTo(10);
    }

    @Test
    void stopsAtTheFirstFailingRuleAndDoesNotRunLaterOnes() {
        ValidationContext ctx = newContext();

        // Fails R1 (required field) - quantity format/other rule failures must not be reported.
        var reject = engine.validate(TestFixtures.validRow().set("carrier", "").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.REQUIRED_FIELD_MISSING);
    }

    @Test
    void establishesHeaderOnFirstRowAndRejectsInconsistentLaterRowForSameAsn() {
        ValidationContext ctx = newContext();

        engine.validate(TestFixtures.validRow().lineNumber(2).build(), ctx);
        var reject = engine.validate(TestFixtures.validRow().lineNumber(3)
                .set("po_line", "2").set("carrier", "FedEx").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.HEADER_INCONSISTENT);
    }

    @Test
    void rejectsDuplicateLineAfterItHasBeenAccepted() {
        ValidationContext ctx = newContext();

        engine.validate(TestFixtures.validRow().lineNumber(2).build(), ctx);
        var reject = engine.validate(TestFixtures.validRow().lineNumber(3).build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.DUPLICATE_LINE);
    }

    @Test
    void cumulativeQuantityAcrossRowsInTheSameFileIsEnforcedAgainstOpenQty() {
        ValidationContext ctx = newContext();

        // line2 has ordered qty 30 (open qty 30); first row reserves 20, second row of 11 would exceed it.
        var first = engine.validate(TestFixtures.validRow().lineNumber(2)
                .set("po_line", "2").set("quantity", "20").build(), ctx);
        var second = engine.validate(TestFixtures.validRow().lineNumber(3)
                .set("asn_number", "ASN-2").set("po_line", "2").set("quantity", "11").build(), ctx);

        assertThat(first).isEmpty();
        assertThat(second).isPresent();
        assertThat(second.get().reasonCode()).isEqualTo(ReasonCode.QTY_EXCEEDS_OPEN);
    }
}
