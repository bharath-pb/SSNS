package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.FieldFormats;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R3: quantity &lt;= 0. Runs after R2, so the value is guaranteed to parse. */
public class QuantityRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        int quantity = FieldFormats.parseInt(row.get("quantity")).orElseThrow();
        if (quantity <= 0) {
            return Optional.of(new RowReject(ReasonCode.INVALID_QUANTITY,
                    "Quantity must be positive; got " + quantity + ".", "quantity", row.get("quantity")));
        }
        return Optional.empty();
    }
}
