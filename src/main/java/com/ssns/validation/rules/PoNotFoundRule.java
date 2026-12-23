package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R8: the referenced PO does not exist at all. */
public class PoNotFoundRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String poNumber = row.get("po_number");
        if (ctx.findPurchaseOrder(poNumber).isEmpty()) {
            return Optional.of(new RowReject(ReasonCode.PO_NOT_FOUND,
                    "Purchase order " + poNumber + " was not found.", "po_number", poNumber));
        }
        return Optional.empty();
    }
}
