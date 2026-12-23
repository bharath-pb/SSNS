package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R5: the row's supplier_code does not match the uploading supplier (resolved from X-API-Key). */
public class SupplierMismatchRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        String rowSupplierCode = row.get("supplier_code").trim();
        if (!rowSupplierCode.equals(ctx.supplierCode())) {
            return Optional.of(new RowReject(ReasonCode.SUPPLIER_MISMATCH,
                    "Row supplier_code '" + rowSupplierCode + "' does not match uploading supplier '"
                            + ctx.supplierCode() + "'.", "supplier_code", row.get("supplier_code")));
        }
        return Optional.empty();
    }
}
