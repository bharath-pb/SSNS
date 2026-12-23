package com.ssns.api;

import com.ssns.domain.Supplier;
import com.ssns.domain.SupplierApiKey;
import com.ssns.onboarding.SupplierOnboardingService.IssuedKey;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Request/response bodies for the admin onboarding API. */
public final class AdminDtos {

    private AdminDtos() {
    }

    public record CreateSupplierRequest(
            @Schema(example = "SUP-010", description = "Upper-case letters, digits and '-', 2-20 chars")
            @NotBlank @Pattern(regexp = "^[A-Z0-9][A-Z0-9-]{1,19}$",
                    message = "must be 2-20 chars of A-Z, 0-9 or '-'") String supplierCode,
            @Schema(example = "Northwind Traders") @NotBlank @Size(max = 200) String name) {
    }

    public record UpdateSupplierRequest(
            @Schema(example = "false", description = "false = deactivate (uploads get 403), true = reactivate")
            @NotNull Boolean active) {
    }

    public record IssueApiKeyRequest(
            @Schema(example = "2027-12-31T23:59:59Z", description = "Optional expiry; omit for a non-expiring key")
            @Future Instant expiresAt) {
    }

    public record SupplierResponse(String supplierCode, String name, boolean active, Instant createdAt) {
        static SupplierResponse of(Supplier s) {
            return new SupplierResponse(s.getSupplierCode(), s.getName(), s.isActive(), s.getCreatedAt());
        }
    }

    public record ApiKeyResponse(long id, String keyPrefix, boolean active, Instant createdAt,
                                 Instant expiresAt, Instant lastUsedAt, Instant revokedAt) {
        static ApiKeyResponse of(SupplierApiKey k) {
            return new ApiKeyResponse(k.getId(), k.getKeyPrefix(), k.isActive(), k.getCreatedAt(),
                    k.getExpiresAt(), k.getLastUsedAt(), k.getRevokedAt());
        }
    }

    public record IssuedApiKeyResponse(
            @Schema(description = "The plain API key. Shown ONCE - store it securely; it cannot be retrieved again.")
            String apiKey,
            long id, String keyPrefix, String supplierCode, Instant createdAt, Instant expiresAt) {
        static IssuedApiKeyResponse of(String supplierCode, IssuedKey issued) {
            SupplierApiKey k = issued.key();
            return new IssuedApiKeyResponse(issued.plainKey(), k.getId(), k.getKeyPrefix(), supplierCode,
                    k.getCreatedAt(), k.getExpiresAt());
        }
    }
}
