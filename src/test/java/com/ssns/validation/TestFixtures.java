package com.ssns.validation;

import com.ssns.domain.Item;
import com.ssns.domain.PoStatus;
import com.ssns.domain.PurchaseOrder;
import com.ssns.domain.PurchaseOrderLine;
import com.ssns.domain.Supplier;
import com.ssns.ingestion.CsvRow;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** Builds domain entities and CSV rows for validation-rule unit tests without a database. */
public final class TestFixtures {

    private TestFixtures() {
    }

    public static Supplier supplier(long id, String code) {
        Supplier supplier = new Supplier(code, code + " name", true);
        ReflectionTestUtils.setField(supplier, "id", id);
        return supplier;
    }

    public static PurchaseOrder purchaseOrder(long id, String poNumber, Supplier supplier, PoStatus status) {
        PurchaseOrder po = new PurchaseOrder(poNumber, supplier, status,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 31));
        ReflectionTestUtils.setField(po, "id", id);
        return po;
    }

    public static Item item(long id, String itemCode) {
        Item item = new Item(itemCode, itemCode + " description", "EA");
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }

    public static PurchaseOrderLine purchaseOrderLine(long id, PurchaseOrder po, int lineNumber, Item item, int orderedQty) {
        PurchaseOrderLine line = new PurchaseOrderLine(po, lineNumber, item, orderedQty);
        ReflectionTestUtils.setField(line, "id", id);
        return line;
    }

    public static PurchaseOrderLine purchaseOrderLineWithShipped(long id, PurchaseOrder po, int lineNumber,
                                                                  Item item, int orderedQty, int shippedQty) {
        PurchaseOrderLine line = purchaseOrderLine(id, po, lineNumber, item, orderedQty);
        ReflectionTestUtils.setField(line, "shippedQty", shippedQty);
        return line;
    }

    public static CsvRow row(int lineNumber, Map<String, String> values) {
        return new CsvRow(lineNumber, values, String.join(",", values.values()));
    }

    /** A row with every column SYSTEM_DESIGN.md section 5 defines, defaulting to valid values. */
    public static RowBuilder validRow() {
        return new RowBuilder();
    }

    public static final class RowBuilder {
        private final Map<String, String> values = new LinkedHashMap<>();
        private int lineNumber = 2;

        private RowBuilder() {
            values.put("supplier_code", "SUP-001");
            values.put("asn_number", "ASN-1");
            values.put("ship_date", "2026-12-10");
            values.put("expected_delivery_date", "2026-12-15");
            values.put("carrier", "DHL");
            values.put("tracking_number", "");
            values.put("po_number", "PO-1001");
            values.put("po_line", "1");
            values.put("item_code", "ITM-1001");
            values.put("quantity", "10");
            values.put("uom", "EA");
        }

        public RowBuilder set(String column, String value) {
            values.put(column, value);
            return this;
        }

        public RowBuilder lineNumber(int lineNumber) {
            this.lineNumber = lineNumber;
            return this;
        }

        public CsvRow build() {
            return row(lineNumber, values);
        }
    }
}
