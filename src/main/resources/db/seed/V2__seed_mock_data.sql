-- =====================================================================
-- SSNS - V2: Mock seed data (local / test profiles ONLY)
-- Enabled via: spring.flyway.locations=classpath:db/migration,classpath:db/seed
-- All data is fictional. Safe to re-run manually (ON CONFLICT DO NOTHING).
-- =====================================================================

-- ---------------------------------------------------------------------
-- Suppliers (SUP-003 is inactive -> 403 SUPPLIER_INACTIVE)
-- ---------------------------------------------------------------------
INSERT INTO supplier (supplier_code, name, active) VALUES
    ('SUP-001', 'Acme Industrial Ltd (mock)', TRUE),
    ('SUP-002', 'Globex Parts Co (mock)',     TRUE),
    ('SUP-003', 'Initech Supplies (mock)',    FALSE)
ON CONFLICT (supplier_code) DO NOTHING;

-- ---------------------------------------------------------------------
-- Items
-- ---------------------------------------------------------------------
INSERT INTO item (item_code, description, uom) VALUES
    ('ITM-1001', 'Hex Bolt M8',       'EA'),
    ('ITM-1002', 'Hex Nut M8',        'EA'),
    ('ITM-1003', 'Flat Washer M8',    'EA'),
    ('ITM-2001', 'Ball Bearing 6204', 'EA'),
    ('ITM-2002', 'Spur Gear 40T',     'EA'),
    ('ITM-3001', 'V-Belt A42',        'EA')
ON CONFLICT (item_code) DO NOTHING;

-- ---------------------------------------------------------------------
-- Purchase orders
-- ---------------------------------------------------------------------
INSERT INTO purchase_order (po_number, supplier_id, status, order_date, expected_date)
SELECT v.po_number, s.id, v.status, v.order_date::date, v.expected_date::date
FROM (VALUES
    ('PO-1001', 'SUP-001', 'OPEN',      '2026-11-20', '2026-12-20'),
    ('PO-1002', 'SUP-001', 'OPEN',      '2026-11-15', '2026-12-18'),
    ('PO-1003', 'SUP-001', 'CLOSED',    '2026-10-01', '2026-10-15'),
    ('PO-1004', 'SUP-001', 'CANCELLED', '2026-11-01', '2026-11-30'),
    ('PO-2001', 'SUP-002', 'OPEN',      '2026-11-25', '2026-12-22'),
    ('PO-2002', 'SUP-002', 'OPEN',      '2026-11-10', '2026-12-15')
) AS v(po_number, supplier_code, status, order_date, expected_date)
JOIN supplier s ON s.supplier_code = v.supplier_code
ON CONFLICT (po_number) DO NOTHING;

-- ---------------------------------------------------------------------
-- Purchase order lines   (open_qty = ordered_qty - shipped_qty)
-- ---------------------------------------------------------------------
INSERT INTO purchase_order_line (purchase_order_id, line_number, item_id, ordered_qty, shipped_qty, received_qty)
SELECT po.id, v.line_number, i.id, v.ordered_qty, v.shipped_qty, v.received_qty
FROM (VALUES
    ('PO-1001', 1, 'ITM-1001', 100,   0,   0),   -- open 100
    ('PO-1001', 2, 'ITM-1002', 200,   0,   0),   -- open 200
    ('PO-1001', 3, 'ITM-1003',  50,   0,   0),   -- open 50
    ('PO-1002', 1, 'ITM-2001',  40,  30,   0),   -- open 10 (30 in transit via ASN-OLD-001)
    ('PO-1002', 2, 'ITM-2002',  20,   0,   0),   -- open 20
    ('PO-1003', 1, 'ITM-1001',  10,  10,  10),   -- CLOSED, fully received
    ('PO-1004', 1, 'ITM-3001',   5,   0,   0),   -- CANCELLED
    ('PO-2001', 1, 'ITM-2001',  60,   0,   0),   -- open 60
    ('PO-2001', 2, 'ITM-3001',  25,   0,   0),   -- open 25
    ('PO-2002', 1, 'ITM-1002', 500, 300, 300)    -- open 200 (partially received)
) AS v(po_number, line_number, item_code, ordered_qty, shipped_qty, received_qty)
JOIN purchase_order po ON po.po_number = v.po_number
JOIN item i            ON i.item_code  = v.item_code
ON CONFLICT (purchase_order_id, line_number) DO NOTHING;

-- ---------------------------------------------------------------------
-- Historical shipment: IN_TRANSIT and already past its expected date
--   -> triggers ASN_ALREADY_EXISTS in the messy file
--   -> LATE candidate for the M2 cron job
-- ---------------------------------------------------------------------
INSERT INTO shipment (supplier_id, asn_number, ship_date, expected_delivery_date, carrier, tracking_number, status)
SELECT s.id, 'ASN-OLD-001', DATE '2026-12-01', DATE '2026-12-05', 'DHL', 'TRK0001', 'IN_TRANSIT'
FROM supplier s
WHERE s.supplier_code = 'SUP-001'
ON CONFLICT (supplier_id, asn_number) DO NOTHING;

INSERT INTO shipment_line (shipment_id, purchase_order_line_id, source_line_number, quantity)
SELECT sh.id, pol.id, NULL::int, 30
FROM shipment sh
JOIN supplier s              ON s.id = sh.supplier_id AND s.supplier_code = 'SUP-001'
JOIN purchase_order po       ON po.po_number = 'PO-1002'
JOIN purchase_order_line pol ON pol.purchase_order_id = po.id AND pol.line_number = 1
WHERE sh.asn_number = 'ASN-OLD-001'
ON CONFLICT (shipment_id, purchase_order_line_id) DO NOTHING;
