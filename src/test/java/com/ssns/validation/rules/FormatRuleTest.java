package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FormatRuleTest {

    private final FormatRule rule = new FormatRule();
    private final ValidationContext ctx = new ValidationContext("SUP-001", Map.of(), Map.of(), Set.of());

    @Test
    void passesOnValidRow() {
        assertThat(rule.apply(TestFixtures.validRow().build(), ctx)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"10/12/2026", "2026-13-01", "not-a-date", "2026-02-30"})
    void rejectsNonIsoShipDate(String badDate) {
        var reject = rule.apply(TestFixtures.validRow().set("ship_date", badDate).build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.INVALID_FORMAT);
        assertThat(reject.get().fieldName()).isEqualTo("ship_date");
    }

    @Test
    void rejectsNonIsoExpectedDeliveryDate() {
        var reject = rule.apply(TestFixtures.validRow().set("expected_delivery_date", "bad").build(), ctx);

        assertThat(reject.get().fieldName()).isEqualTo("expected_delivery_date");
    }

    @Test
    void rejectsNonIntegerPoLine() {
        var reject = rule.apply(TestFixtures.validRow().set("po_line", "one").build(), ctx);

        assertThat(reject.get().fieldName()).isEqualTo("po_line");
    }

    @Test
    void rejectsNonIntegerQuantity() {
        var reject = rule.apply(TestFixtures.validRow().set("quantity", "ten").build(), ctx);

        assertThat(reject.get().fieldName()).isEqualTo("quantity");
    }

    @Test
    void firstFailingFieldWinsWhenMultipleAreBad() {
        var reject = rule.apply(TestFixtures.validRow().set("ship_date", "bad").set("quantity", "bad").build(), ctx);

        assertThat(reject.get().fieldName()).isEqualTo("ship_date");
    }
}
