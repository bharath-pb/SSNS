package com.ssns.ingestion;

import com.ssns.common.ErrorCode;
import com.ssns.common.Hashing;
import com.ssns.common.SsnsException;
import com.ssns.domain.Supplier;
import com.ssns.domain.SupplierApiKey;
import com.ssns.repository.SupplierApiKeyRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

/**
 * Authenticates a supplier from the {@code X-API-Key} header. The key is hashed with SHA-256 and
 * looked up by hash, so the plain key is never stored or compared. Every failure (missing, unknown,
 * revoked, expired) returns the same generic 401 so callers cannot probe which keys exist.
 */
@Component
public class SupplierResolver {

    public static final String API_KEY_HEADER = "X-API-Key";
    private static final String INVALID_KEY_DETAIL = "A valid X-API-Key header is required.";
    /** Avoids a DB write on every request; last_used_at is accurate to within this window. */
    private static final Duration LAST_USED_RESOLUTION = Duration.ofMinutes(1);

    private final SupplierApiKeyRepository apiKeys;

    public SupplierResolver(SupplierApiKeyRepository apiKeys) {
        this.apiKeys = apiKeys;
    }

    @Transactional
    public Supplier resolveActive(String apiKey) {
        if (!StringUtils.hasText(apiKey)) {
            throw new SsnsException(ErrorCode.API_KEY_INVALID, INVALID_KEY_DETAIL);
        }
        String hash = Hashing.sha256Hex(apiKey.trim().getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        SupplierApiKey key = apiKeys.findWithSupplierByKeySha256(hash)
                .filter(k -> k.isUsableAt(now))
                .orElseThrow(() -> new SsnsException(ErrorCode.API_KEY_INVALID, INVALID_KEY_DETAIL));

        Supplier supplier = key.getSupplier();
        if (!supplier.isActive()) {
            throw new SsnsException(ErrorCode.SUPPLIER_INACTIVE,
                    "Supplier " + supplier.getSupplierCode() + " is inactive.");
        }
        if (key.getLastUsedAt() == null || key.getLastUsedAt().isBefore(now.minus(LAST_USED_RESOLUTION))) {
            key.markUsed(now);
        }
        return supplier;
    }
}
