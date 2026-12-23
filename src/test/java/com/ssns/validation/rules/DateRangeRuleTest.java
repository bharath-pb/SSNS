package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DateRangeRuleTest {

    private final DateRangeRule rule = new DateRangeRule();
    private final ValidationContext ctx = new ValidationContext("SUP-001", Map.of(), Map.of(), Set.of());

    @Test
    void passesWhenExpectedOnOrAfterShip() {
        assertThat(rule.apply(TestFixtures.validRow()
                .set("ship_date", "2026-12-10").set("expected_delivery_date", "2026-12-10").build(), ctx)).isEmpty();
    }

    @Test
    void rejectsWhenExpectedBeforeShip() {
        var reject = rule.apply(TestFixtures.validRow()
                .set("ship_date", "2026-12-10").set("expected_delivery_date", "2026-12-09").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.INVALID_DATE_RANGE);
    }
}
