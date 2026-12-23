package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DuplicateLineRuleTest {

    private final DuplicateLineRule rule = new DuplicateLineRule();
    private final ValidationContext ctx = new ValidationContext("SUP-001", Map.of(), Map.of(), Set.of());

    @Test
    void passesWhenLineNotYetAccepted() {
        assertThat(rule.apply(TestFixtures.validRow().build(), ctx)).isEmpty();
    }

    @Test
    void rejectsWhenSameAsnPoLineAlreadyAccepted() {
        ctx.acceptRow("ASN-1", "PO-1001", 1, 1L, 10);

        var reject = rule.apply(TestFixtures.validRow().build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.DUPLICATE_LINE);
    }

    @Test
    void passesWhenSameLineNumberButDifferentPo() {
        ctx.acceptRow("ASN-1", "PO-9999", 1, 1L, 10);

        assertThat(rule.apply(TestFixtures.validRow().build(), ctx)).isEmpty();
    }
}
