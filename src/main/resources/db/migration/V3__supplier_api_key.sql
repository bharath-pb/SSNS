-- =====================================================================
-- SSNS - V3: Supplier API keys (authentication + supplier onboarding)
-- The plain key is shown once at issue time and never stored; only its
-- SHA-256 hash is kept. A supplier may hold several active keys so keys
-- can be rotated without downtime.
-- =====================================================================

CREATE TABLE supplier_api_key (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_id   BIGINT       NOT NULL REFERENCES supplier(id),
    key_prefix    VARCHAR(16)  NOT NULL,                 -- non-secret, for identifying a key in lists
    key_sha256    VARCHAR(64)  NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,     -- FALSE = revoked
    expires_at    TIMESTAMPTZ,                            -- NULL = never expires
    last_used_at  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    revoked_at    TIMESTAMPTZ,
    CONSTRAINT uq_api_key_hash   UNIQUE (key_sha256),
    CONSTRAINT ck_api_key_sha256 CHECK (key_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_api_key_revoke CHECK (active OR revoked_at IS NOT NULL)
);
CREATE INDEX ix_api_key_supplier ON supplier_api_key (supplier_id);
