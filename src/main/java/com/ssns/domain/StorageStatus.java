package com.ssns.domain;

/**
 * Mirrors the {@code ck_file_storage} check constraint on {@code shipment_file}.
 * Drives the M2 S3-audit-copy outbox; unused by M1 ingestion logic itself.
 */
public enum StorageStatus {
    PENDING,
    UPLOADED,
    FAILED
}
