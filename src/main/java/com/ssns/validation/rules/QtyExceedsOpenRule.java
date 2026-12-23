package com.ssns.validation.rules;

import com.ssns.domain.PurchaseOrderLine;
import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.FieldFormats;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/**
 * R14: cumulative accepted qty for this PO line in this file, plus this row's
 * qty, exceeds the line's open qty. Runs last, after R11 (line found) and R3
 * (qty positive), so both are guaranteed valid.
 */
public class QtyExceedsOpenRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String poNumber = row.get("po_number");
        int lineNumber = FieldFormats.parseInt(row.get("po_line")).orElseThrow();
        int quantity = FieldFormats.parseInt(row.get("quantity")).orElseThrow();
        PurchaseOrderLine line = ctx.findPurchaseOrderLine(poNumber, lineNumber).orElseThrow();

        int remaining = ctx.openQtyRemaining(line);
        if (quantity > remaining) {
            return Optional.of(new RowReject(ReasonCode.QTY_EXCEEDS_OPEN,
                    "Quantity " + quantity + " exceeds open qty " + remaining + " for " + poNumber
                            + " line " + lineNumber + ".", "quantity", row.get("quantity")));
        }
        return Optional.empty();
    }
}
