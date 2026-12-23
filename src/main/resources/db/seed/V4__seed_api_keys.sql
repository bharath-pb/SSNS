-- =====================================================================
-- SSNS - V4: Mock API keys (local / test profiles ONLY - never in dev/prod)
-- Plain keys below are public test values; only their SHA-256 is stored.
--   SUP-001  ssns_sup001_local_test_key
--   SUP-002  ssns_sup002_local_test_key
--   SUP-003  ssns_sup003_local_test_key   (supplier inactive -> 403)
--   SUP-001  ssns_sup001_revoked_key      (revoked -> 401 API_KEY_INVALID)
-- =====================================================================

INSERT INTO supplier_api_key (supplier_id, key_prefix, key_sha256, active, revoked_at)
SELECT s.id, v.key_prefix, encode(sha256(convert_to(v.plain_key, 'UTF8')), 'hex'), v.active,
       CASE WHEN v.active THEN NULL ELSE now() END
FROM (VALUES
    ('SUP-001', 'ssns_sup001_', 'ssns_sup001_local_test_key', TRUE),
    ('SUP-002', 'ssns_sup002_', 'ssns_sup002_local_test_key', TRUE),
    ('SUP-003', 'ssns_sup003_', 'ssns_sup003_local_test_key', TRUE),
    ('SUP-001', 'ssns_sup001_', 'ssns_sup001_revoked_key',    FALSE)
) AS v(supplier_code, key_prefix, plain_key, active)
JOIN supplier s ON s.supplier_code = v.supplier_code
ON CONFLICT (key_sha256) DO NOTHING;
