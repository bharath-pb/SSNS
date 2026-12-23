package com.ssns.config;

import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Admin (onboarding) API credentials, bound from {@code ssns.admin.*}.
 * Only the SHA-256 (lowercase hex) of the admin key is configured, never the key itself.
 * Blank means the admin API is disabled: every admin call returns 401 (fail closed).
 */
@Validated
@ConfigurationProperties("ssns.admin")
public record AdminProperties(
        @Pattern(regexp = "^([0-9a-f]{64})?$", message = "must be a lowercase hex SHA-256 or blank")
        String apiKeySha256) {

    public boolean enabled() {
        return apiKeySha256 != null && !apiKeySha256.isBlank();
    }
}
