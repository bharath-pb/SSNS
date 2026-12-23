package com.ssns.validation.rules;

import com.ssns.domain.PurchaseOrderLine;
import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.FieldFormats;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R12: item_code does not match the PO line's item. Runs after R11, so the line is guaranteed present. */
public class ItemNotOnPoRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String poNumber = row.get("po_number");
        int lineNumber = FieldFormats.parseInt(row.get("po_line")).orElseThrow();
        PurchaseOrderLine line = ctx.findPurchaseOrderLine(poNumber, lineNumber).orElseThrow();
        String rowItemCode = row.get("item_code").trim();
        String lineItemCode = line.getItem().getItemCode();
        if (!lineItemCode.equals(rowItemCode)) {
            return Optional.of(new RowReject(ReasonCode.ITEM_NOT_ON_PO,
                    "Item " + rowItemCode + " is not on " + poNumber + " line " + lineNumber
                            + " (expected " + lineItemCode + ").", "item_code", row.get("item_code")));
        }
        return Optional.empty();
    }
}
