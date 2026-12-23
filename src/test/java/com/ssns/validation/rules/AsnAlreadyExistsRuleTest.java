package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.validation.TestFixtures;
import com.ssns.validation.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AsnAlreadyExistsRuleTest {

    private final AsnAlreadyExistsRule rule = new AsnAlreadyExistsRule();

    @Test
    void passesWhenAsnIsNew() {
        ValidationContext ctx = new ValidationContext("SUP-001", Map.of(), Map.of(), Set.of());

        assertThat(rule.apply(TestFixtures.validRow().build(), ctx)).isEmpty();
    }

    @Test
    void rejectsWhenAsnAlreadyInDatabase() {
        ValidationContext ctx = new ValidationContext("SUP-001", Map.of(), Map.of(), Set.of("ASN-1"));

        var reject = rule.apply(TestFixtures.validRow().set("asn_number", "ASN-1").build(), ctx);

        assertThat(reject).isPresent();
        assertThat(reject.get().reasonCode()).isEqualTo(ReasonCode.ASN_ALREADY_EXISTS);
    }
}
