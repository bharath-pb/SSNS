package com.ssns.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/** A supplier credential. Only the SHA-256 of the key is stored; the plain key is shown once. */
@Entity
@Table(name = "supplier_api_key")
public class SupplierApiKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "key_prefix", nullable = false, length = 16)
    private String keyPrefix;

    @Column(name = "key_sha256", nullable = false, length = 64)
    private String keySha256;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected SupplierApiKey() {
        // JPA
    }

    public SupplierApiKey(Supplier supplier, String keyPrefix, String keySha256, Instant expiresAt) {
        this.supplier = supplier;
        this.keyPrefix = keyPrefix;
        this.keySha256 = keySha256;
        this.expiresAt = expiresAt;
    }

    public boolean isUsableAt(Instant now) {
        return active && (expiresAt == null || expiresAt.isAfter(now));
    }

    public void revoke(Instant now) {
        if (active) {
            active = false;
            revokedAt = now;
        }
    }

    public void markUsed(Instant now) {
        this.lastUsedAt = now;
    }

    public Long getId() {
        return id;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public String getKeySha256() {
        return keySha256;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
