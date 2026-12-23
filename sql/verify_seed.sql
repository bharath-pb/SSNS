-- =====================================================================
-- SSNS - Queries to verify seed data (run manually in psql / DBeaver / IntelliJ)
-- =====================================================================

-- 1. Row counts per table  (expected after seed: 3 / 6 / 6 / 10 / 1 / 1 / 0 / 0)
SELECT 'supplier' AS tbl, count(*) FROM supplier
UNION ALL SELECT 'item',                count(*) FROM item
UNION ALL SELECT 'purchase_order',      count(*) FROM purchase_order
UNION ALL SELECT 'purchase_order_line', count(*) FROM purchase_order_line
UNION ALL SELECT 'shipment',            count(*) FROM shipment
UNION ALL SELECT 'shipment_line',       count(*) FROM shipment_line
UNION ALL SELECT 'shipment_file',       count(*) FROM shipment_file
UNION ALL SELECT 'shipment_reject',     count(*) FROM shipment_reject;

-- 2. PO line quantities with open qty (matches the seed summary table in SYSTEM_DESIGN.md)
SELECT po_number, supplier_code, po_status, line_number, item_code,
       ordered_qty, shipped_qty, received_qty, open_qty, in_transit_qty
FROM v_po_line_quantities
ORDER BY po_number, line_number;

-- 3. Open PO lines available to ship, per supplier
SELECT supplier_code, po_number, line_number, item_code, open_qty
FROM v_po_line_quantities
WHERE po_status = 'OPEN' AND open_qty > 0
ORDER BY supplier_code, po_number, line_number;

-- 4. Consistency: PO line shipped_qty vs sum of shipment lines
--    (PO-1003 and PO-2002 are seeded history without shipment rows - gap is expected)
SELECT po.po_number, pol.line_number, pol.shipped_qty,
       COALESCE(SUM(sl.quantity), 0) AS shipment_line_total
FROM purchase_order_line pol
JOIN purchase_order po     ON po.id = pol.purchase_order_id
LEFT JOIN shipment_line sl ON sl.purchase_order_line_id = pol.id
GROUP BY po.po_number, pol.line_number, pol.shipped_qty
HAVING pol.shipped_qty <> COALESCE(SUM(sl.quantity), 0)
ORDER BY po.po_number, pol.line_number;

-- 5. Shipments that missed their expected date (LATE candidates for the cron job)
SELECT s.supplier_code, sh.asn_number, sh.expected_delivery_date, sh.status,
       CURRENT_DATE - sh.expected_delivery_date AS days_late
FROM shipment sh
JOIN supplier s ON s.id = sh.supplier_id
WHERE sh.status = 'IN_TRANSIT' AND sh.expected_delivery_date < CURRENT_DATE;

-- 6. After uploading a file: summary, reject breakdown, reject detail
SELECT public_id, original_name, outcome, total_rows, accepted_rows, rejected_rows, uploaded_at
FROM shipment_file
ORDER BY uploaded_at DESC;

SELECT f.original_name, r.reason_code, count(*) AS cnt
FROM shipment_reject r
JOIN shipment_file f ON f.id = r.shipment_file_id
GROUP BY f.original_name, r.reason_code
ORDER BY f.original_name, cnt DESC, r.reason_code;

SELECT source_line_number, asn_number, reason_code, field_name, original_value, reason_message
FROM shipment_reject
WHERE shipment_file_id = (SELECT id FROM shipment_file ORDER BY uploaded_at DESC LIMIT 1)
ORDER BY source_line_number;
