package com.ssns.onboarding;

import com.ssns.common.ErrorCode;
import com.ssns.common.Hashing;
import com.ssns.common.SsnsException;
import com.ssns.domain.Supplier;
import com.ssns.domain.SupplierApiKey;
import com.ssns.repository.SupplierApiKeyRepository;
import com.ssns.repository.SupplierRepository;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

/** Supplier onboarding: register suppliers, (de)activate them, issue and revoke their API keys. */
@Service
public class SupplierOnboardingService {

    static final String KEY_PREFIX = "ssns_";
    private static final int KEY_BYTES = 32;
    private static final int DISPLAY_PREFIX_LENGTH = 12;
    private static final Logger log = LoggerFactory.getLogger(SupplierOnboardingService.class);

    private final SupplierRepository suppliers;
    private final SupplierApiKeyRepository apiKeys;
    private final EntityManager entityManager;
    private final SecureRandom random = new SecureRandom();

    public SupplierOnboardingService(SupplierRepository suppliers, SupplierApiKeyRepository apiKeys,
                                     EntityManager entityManager) {
        this.suppliers = suppliers;
        this.apiKeys = apiKeys;
        this.entityManager = entityManager;
    }

    /** A newly issued key. {@code plainKey} is returned to the caller once and never stored. */
    public record IssuedKey(SupplierApiKey key, String plainKey) {
    }

    @Transactional
    public Supplier register(String supplierCode, String name) {
        if (suppliers.findBySupplierCode(supplierCode).isPresent()) {
            throw alreadyExists(supplierCode);
        }
        try {
            Supplier supplier = suppliers.saveAndFlush(new Supplier(supplierCode, name.trim(), true));
            entityManager.refresh(supplier);
            log.info("Supplier onboarded: code={}", supplierCode);
            return supplier;
        } catch (DataIntegrityViolationException race) {
            throw alreadyExists(supplierCode);
        }
    }

    @Transactional(readOnly = true)
    public List<Supplier> list() {
        return suppliers.findAll(Sort.by("supplierCode"));
    }

    @Transactional(readOnly = true)
    public Supplier get(String supplierCode) {
        return find(supplierCode);
    }

    @Transactional
    public Supplier setActive(String supplierCode, boolean active) {
        Supplier supplier = find(supplierCode);
        supplier.setActive(active);
        log.info("Supplier {}: code={}", active ? "activated" : "deactivated", supplierCode);
        return supplier;
    }

    @Transactional
    public IssuedKey issueKey(String supplierCode, Instant expiresAt) {
        Supplier supplier = find(supplierCode);
        byte[] secret = new byte[KEY_BYTES];
        random.nextBytes(secret);
        String plainKey = KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        SupplierApiKey key = apiKeys.saveAndFlush(new SupplierApiKey(supplier,
                plainKey.substring(0, DISPLAY_PREFIX_LENGTH),
                Hashing.sha256Hex(plainKey.getBytes(StandardCharsets.UTF_8)), expiresAt));
        entityManager.refresh(key);
        log.info("API key issued: supplier={} keyId={} prefix={}", supplierCode, key.getId(), key.getKeyPrefix());
        return new IssuedKey(key, plainKey);
    }

    @Transactional(readOnly = true)
    public List<SupplierApiKey> listKeys(String supplierCode) {
        return apiKeys.findBySupplier_IdOrderByIdAsc(find(supplierCode).getId());
    }

    @Transactional
    public SupplierApiKey revokeKey(String supplierCode, long keyId) {
        Supplier supplier = find(supplierCode);
        SupplierApiKey key = apiKeys.findByIdAndSupplier_Id(keyId, supplier.getId())
                .orElseThrow(() -> new SsnsException(ErrorCode.API_KEY_NOT_FOUND,
                        "API key " + keyId + " not found for supplier " + supplierCode + "."));
        key.revoke(Instant.now());
        log.info("API key revoked: supplier={} keyId={}", supplierCode, keyId);
        return key;
    }

    private Supplier find(String supplierCode) {
        return suppliers.findBySupplierCode(supplierCode)
                .orElseThrow(() -> new SsnsException(ErrorCode.SUPPLIER_NOT_FOUND,
                        "Supplier " + supplierCode + " is not registered."));
    }

    private static SsnsException alreadyExists(String supplierCode) {
        return new SsnsException(ErrorCode.SUPPLIER_ALREADY_EXISTS,
                "Supplier " + supplierCode + " is already registered.");
    }
}
