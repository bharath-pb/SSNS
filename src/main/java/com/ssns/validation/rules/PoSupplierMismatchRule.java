package com.ssns.validation.rules;

import com.ssns.domain.PurchaseOrder;
import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R9: the PO exists but belongs to a different supplier. Runs after R8, so the PO is guaranteed present. */
public class PoSupplierMismatchRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String poNumber = row.get("po_number");
        PurchaseOrder po = ctx.findPurchaseOrder(poNumber).orElseThrow();
        String poSupplierCode = po.getSupplier().getSupplierCode();
        if (!poSupplierCode.equals(ctx.supplierCode())) {
            return Optional.of(new RowReject(ReasonCode.PO_SUPPLIER_MISMATCH,
                    "Purchase order " + poNumber + " belongs to supplier " + poSupplierCode
                            + ", not " + ctx.supplierCode() + ".", "po_number", poNumber));
        }
        return Optional.empty();
    }
}
