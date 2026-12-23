package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.FieldFormats;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.time.LocalDate;
import java.util.Optional;

/** R4: expected_delivery_date &lt; ship_date. Runs after R2, so both dates are guaranteed to parse. */
public class DateRangeRule implements RowRule {

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        LocalDate shipDate = FieldFormats.parseIsoDate(row.get("ship_date")).orElseThrow();
        LocalDate expectedDeliveryDate = FieldFormats.parseIsoDate(row.get("expected_delivery_date")).orElseThrow();
        if (expectedDeliveryDate.isBefore(shipDate)) {
            return Optional.of(new RowReject(ReasonCode.INVALID_DATE_RANGE,
                    "expected_delivery_date (" + expectedDeliveryDate + ") is before ship_date (" + shipDate + ").",
                    "expected_delivery_date", row.get("expected_delivery_date")));
        }
        return Optional.empty();
    }
}
