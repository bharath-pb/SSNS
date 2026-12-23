package com.ssns.validation.rules;

import com.ssns.validation.RowReject;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

import com.ssns.domain.ReasonCode;

class RequiredFieldRuleTest {

    private final RequiredFieldRule rule = new RequiredFieldRule(
            List.of("supplier_code", "asn_number", "po_number", "po_line", "item_code",
                    "quantity", "ship_date", "expected_delivery_date", "carrier"));
    private final ValidationContext ctx = new ValidationContext("SUP-001", Map.of(), Map.of(), Set.of());

    @Test
    void passesWhenEveryRequiredFieldIsPresent() {
        assertThat(rule.apply(TestFixtures.validRow().build(), ctx)).isEmpty();
    }

    @Test
    void rejectsBlankRequiredField() {
        var reject = rule.apply(TestFixtures.validRow().set("carrier", "  ").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.REQUIRED_FIELD_MISSING);
        assertThat(reject.get().fieldName()).isEqualTo("carrier");
    }

    @Test
    void ignoresOptionalFieldsLikeTrackingNumber() {
        assertThat(rule.apply(TestFixtures.validRow().set("tracking_number", "").build(), ctx)).isEmpty();
    }
}
