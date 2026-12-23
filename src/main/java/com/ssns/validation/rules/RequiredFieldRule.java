package com.ssns.validation.rules;

import com.ssns.domain.ReasonCode;
import com.ssns.ingestion.CsvRow;
import com.ssns.validation.RowReject;
import com.ssns.validation.RowRule;
import com.ssns.validation.ValidationContext;

import java.util.List;
import java.util.Optional;

/** R1: a required column's value is blank. */
public class RequiredFieldRule implements RowRule {

    private final List<String> requiredColumns;

    public RequiredFieldRule(List<String> requiredColumns) {
        this.requiredColumns = List.copyOf(requiredColumns);
    }

    @Override
    public Optional<RowReject> apply(CsvRow row, ValidationContext ctx) {
        for (String column : requiredColumns) {
            if (row.get(column).isBlank()) {
                return Optional.of(new RowReject(ReasonCode.REQUIRED_FIELD_MISSING,
                        "Required field '" + column + "' is missing.", column, row.get(column)));
            }
        }
        return Optional.empty();
    }
}
