package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.FieldFormats;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R11: po_line is not a line number that exists on the PO. Runs after R2 and R8. */
public class PoLineNotFoundRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String poNumber = row.get("po_number");
        int lineNumber = FieldFormats.parseInt(row.get("po_line")).orElseThrow();
        if (ctx.findPurchaseOrderLine(poNumber, lineNumber).isEmpty()) {
            return Optional.of(new RowReject(ReasonCode.PO_LINE_NOT_FOUND,
                    "Line " + lineNumber + " was not found on purchase order " + poNumber + ".",
                    "po_line", row.get("po_line")));
        }
        return Optional.empty();
    }
}
