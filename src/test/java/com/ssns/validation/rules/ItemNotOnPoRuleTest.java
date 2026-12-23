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

class ItemNotOnPoRuleTest {

    private final ItemNotOnPoRule rule = new ItemNotOnPoRule();
    private final Supplier supplier = TestFixtures.supplier(1, "SUP-001");
    private final PurchaseOrder po = TestFixtures.purchaseOrder(1, "PO-1001", supplier, PoStatus.OPEN);
    private final Item expectedItem = TestFixtures.item(1, "ITM-1001");
    private final PurchaseOrderLine line1 = TestFixtures.purchaseOrderLine(1, po, 1, expectedItem, 100);
    private final ValidationContext ctx = new ValidationContext("SUP-001", Map.of("PO-1001", po),
            Map.of(ValidationContext.poLineKey("PO-1001", 1), line1), Set.of());

    @Test
    void passesWhenItemMatchesTheLine() {
        assertThat(rule.apply(TestFixtures.validRow().set("item_code", "ITM-1001").build(), ctx)).isEmpty();
    }

    @Test
    void rejectsWhenItemDiffersFromTheLine() {
        var reject = rule.apply(TestFixtures.validRow().set("item_code", "ITM-9999").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.ITEM_NOT_ON_PO);
    }
}
