package com.ssns.validation.rules;

import com.ssns.domain.PoStatus;
import com.ssns.domain.PurchaseOrder;
import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R10: the PO is CLOSED or CANCELLED. Runs after R8, so the PO is guaranteed present. */
public class PoNotOpenRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String poNumber = row.get("po_number");
        PurchaseOrder po = ctx.findPurchaseOrder(poNumber).orElseThrow();
        if (po.getStatus() != PoStatus.OPEN) {
            return Optional.of(new RowReject(ReasonCode.PO_NOT_OPEN,
                    "Purchase order " + poNumber + " is " + po.getStatus() + ", not OPEN.",
                    "po_number", poNumber));
        }
        return Optional.empty();
    }
}
