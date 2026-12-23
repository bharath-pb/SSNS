package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class HeaderConsistencyRuleTest {

    private final HeaderConsistencyRule rule = new HeaderConsistencyRule();
    private final ValidationContext ctx = new ValidationContext("SUP-001", Map.of(), Map.of(), Set.of());

    @Test
    void firstRowOfAnAsnEstablishesTheReferenceHeaderAndPasses() {
        assertThat(rule.apply(TestFixtures.validRow().build(), ctx)).isEmpty();
        assertThat(ctx.getReferenceHeader("ASN-1")).isPresent();
    }

    @Test
    void secondRowWithMatchingHeaderPasses() {
        rule.apply(TestFixtures.validRow().lineNumber(2).build(), ctx);

        assertThat(rule.apply(TestFixtures.validRow().lineNumber(3)
                .set("po_number", "PO-1002").set("po_line", "2").build(), ctx)).isEmpty();
    }

    @Test
    void secondRowWithDifferentCarrierIsRejected() {
        rule.apply(TestFixtures.validRow().lineNumber(2).build(), ctx);

        var reject = rule.apply(TestFixtures.validRow().lineNumber(3).set("carrier", "FedEx").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.HEADER_INCONSISTENT);
    }

    @Test
    void secondRowWithDifferentShipDateIsRejected() {
        rule.apply(TestFixtures.validRow().lineNumber(2).build(), ctx);

        assertThat(rule.apply(TestFixtures.validRow().lineNumber(3).set("ship_date", "2026-12-11").build(), ctx))
                .isPresent();
    }

    @Test
    void differentAsnsHaveIndependentHeaders() {
        rule.apply(TestFixtures.validRow().set("asn_number", "ASN-1").build(), ctx);

        assertThat(rule.apply(TestFixtures.validRow().set("asn_number", "ASN-2").set("carrier", "FedEx").build(), ctx))
                .isEmpty();
    }
}
