package com.ssns.validation.rules;

import com.ssns.domain.Item;
import com.ssns.domain.PoStatus;
import com.ssns.domain.PurchaseOrder;
import com.ssns.domain.PurchaseOrderLine;
import com.ssns.domain.ReasonCode;
import com.ssns.domain.Supplier;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class QtyExceedsOpenRuleTest {

    private final QtyExceedsOpenRule rule = new QtyExceedsOpenRule();
    private final Supplier supplier = TestFixtures.supplier(1, "SUP-001");
    private final PurchaseOrder po = TestFixtures.purchaseOrder(1, "PO-1001", supplier, PoStatus.OPEN);
    private final Item item = TestFixtures.item(1, "ITM-1001");
    // ordered 100, shipped 80 -> open qty 20
    private final PurchaseOrderLine line = TestFixtures.purchaseOrderLineWithShipped(1, po, 1, item, 100, 80);
    private final ValidationContext ctx = new ValidationContext("SUP-001", Map.of("PO-1001", po),
            Map.of(ValidationContext.poLineKey("PO-1001", 1), line), Set.of());

    @Test
    void passesWhenQuantityEqualsOpenQty() {
        assertThat(rule.apply(TestFixtures.validRow().set("quantity", "20").build(), ctx)).isEmpty();
    }

    @Test
    void rejectsWhenQuantityExceedsOpenQtyByOne() {
        var reject = rule.apply(TestFixtures.validRow().set("quantity", "21").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.QTY_EXCEEDS_OPEN);
    }

    @Test
    void earlierReservationsInTheSameFileReduceRemainingOpenQty() {
        ctx.acceptRow("ASN-1", "PO-1001", 1, line.getId(), 15);

        assertThat(rule.apply(TestFixtures.validRow().set("quantity", "5").build(), ctx)).isEmpty();
        assertThat(rule.apply(TestFixtures.validRow().set("quantity", "6").build(), ctx)).isPresent();
    }
}
