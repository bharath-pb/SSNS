package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.FieldFormats;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.Optional;

/** R2: quantity/po_line are not integers, or a date is not ISO yyyy-MM-dd. Checked only after R1 passed. */
public class FormatRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        if (FieldFormats.parseIsoDate(row.get("ship_date")).isEmpty()) {
            return invalid("ship_date", row.get("ship_date"));
        }
        if (FieldFormats.parseIsoDate(row.get("expected_delivery_date")).isEmpty()) {
            return invalid("expected_delivery_date", row.get("expected_delivery_date"));
        }
        if (FieldFormats.parseInt(row.get("po_line")).isEmpty()) {
            return invalid("po_line", row.get("po_line"));
        }
        if (FieldFormats.parseInt(row.get("quantity")).isEmpty()) {
            return invalid("quantity", row.get("quantity"));
        }
        return Optional.empty();
    }

    private static Optional<RowReject> invalid(String field, String value) {
        return Optional.of(new RowReject(ReasonCode.INVALID_FORMAT,
                "Field '" + field + "' has an invalid format: '" + value + "'.", field, value));
    }
}
