package com.ssns.validation;

import com.ssns.domain.ReasonCode;

/**
 * The outcome of a failed {@link RowRule}. One of these is produced per
 * rejected row (SYSTEM_DESIGN.md section 6.1, policy 3: one reason per row).
 */
public record RowReject(ReasonCode reasonCode, String message, String fieldName, String originalValue) {
}
