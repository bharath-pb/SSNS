package com.ssns.validation.rules;

import com.ssns.domain.PoStatus;
import com.ssns.domain.PurchaseOrder;
import com.ssns.domain.ReasonCode;
import com.ssns.domain.Supplier;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PoSupplierMismatchRuleTest {

    private final PoSupplierMismatchRule rule = new PoSupplierMismatchRule();

    @Test
    void passesWhenPoBelongsToUploadingSupplier() {
        Supplier supplier = TestFixtures.supplier(1, "SUP-001");
        PurchaseOrder po = TestFixtures.purchaseOrder(1, "PO-1001", supplier, PoStatus.OPEN);
        ValidationContext ctx = new ValidationContext("SUP-001", Map.of("PO-1001", po), Map.of(), Set.of());

        assertThat(rule.apply(TestFixtures.validRow().build(), ctx)).isEmpty();
    }

    @Test
    void rejectsWhenPoBelongsToAnotherSupplier() {
        Supplier otherSupplier = TestFixtures.supplier(2, "SUP-002");
        PurchaseOrder po = TestFixtures.purchaseOrder(1, "PO-1001", otherSupplier, PoStatus.OPEN);
        ValidationContext ctx = new ValidationContext("SUP-001", Map.of("PO-1001", po), Map.of(), Set.of());

        var reject = rule.apply(TestFixtures.validRow().build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.PO_SUPPLIER_MISMATCH);
    }
}
