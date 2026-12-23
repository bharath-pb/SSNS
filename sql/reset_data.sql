-- =====================================================================
-- SSNS - Reset LOCAL database to a clean seed state (NEVER run in prod)
-- Step 1: run this file.  Step 2: re-run db/seed/V2__seed_mock_data.sql
-- =====================================================================
TRUNCATE shipment_reject, shipment_line, shipment, shipment_file,
         purchase_order_line, purchase_order, item, supplier
RESTART IDENTITY CASCADE;

-- psql:  \i src/main/resources/db/seed/V2__seed_mock_data.sql
