package com.ssns.domain;

/**
 * Mirrors the {@code ck_reject_reason} check constraint on {@code shipment_reject}.
 * Order matches rules R1-R14 in SYSTEM_DESIGN.md section 6.3.
 */
public enum ReasonCode {
    REQUIRED_FIELD_MISSING,
    INVALID_FORMAT,
    INVALID_QUANTITY,
    INVALID_DATE_RANGE,
    SUPPLIER_MISMATCH,
    HEADER_INCONSISTENT,
    ASN_ALREADY_EXISTS,
    PO_NOT_FOUND,
    PO_SUPPLIER_MISMATCH,
    PO_NOT_OPEN,
    PO_LINE_NOT_FOUND,
    ITEM_NOT_ON_PO,
    DUPLICATE_LINE,
    QTY_EXCEEDS_OPEN
}
