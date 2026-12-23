package com.ssns.validation;

import com.ssns.ingestion.CsvRow;

import java.util.Optional;

/**
 * One validation rule (R1-R14 in SYSTEM_DESIGN.md section 6.3). Each rule is a
 * small, independently unit-testable check that either passes (empty result)
 * or rejects the row with exactly one reason.
 */
public interface RowRule {

    Optional<RowReject> apply(CsvRow row, ValidationContext ctx);
}
