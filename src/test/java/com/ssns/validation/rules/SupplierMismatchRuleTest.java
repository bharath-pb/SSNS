package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SupplierMismatchRuleTest {

    private final SupplierMismatchRule rule = new SupplierMismatchRule();
    private final ValidationContext ctx = new ValidationContext("SUP-001", Map.of(), Map.of(), Set.of());

    @Test
    void passesWhenRowSupplierMatchesUploader() {
        assertThat(rule.apply(TestFixtures.validRow().set("supplier_code", "SUP-001").build(), ctx)).isEmpty();
    }

    @Test
    void rejectsWhenRowSupplierDiffersFromUploader() {
        var reject = rule.apply(TestFixtures.validRow().set("supplier_code", "SUP-002").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.SUPPLIER_MISMATCH);
    }
}
