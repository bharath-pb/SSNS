package com.ssns.domain;

/** Mirrors the {@code ck_file_outcome} check constraint on {@code shipment_file}. */
public enum FileOutcome {
    ACCEPTED,
    PARTIALLY_ACCEPTED,
    REJECTED
}
