package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class QuantityRuleTest {

    private final QuantityRule rule = new QuantityRule();
    private final ValidationContext ctx = new ValidationContext("SUP-001", Map.of(), Map.of(), Set.of());

    @Test
    void passesWhenPositive() {
        assertThat(rule.apply(TestFixtures.validRow().set("quantity", "1").build(), ctx)).isEmpty();
    }

    @Test
    void rejectsZero() {
        var reject = rule.apply(TestFixtures.validRow().set("quantity", "0").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.INVALID_QUANTITY);
    }

    @Test
    void rejectsNegative() {
        assertThat(rule.apply(TestFixtures.validRow().set("quantity", "-5").build(), ctx)).isPresent();
    }
}
