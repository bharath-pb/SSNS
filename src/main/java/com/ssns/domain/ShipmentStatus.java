package com.ssns.domain;

/** Mirrors the {@code ck_shipment_status} check constraint on {@code shipment}. */
public enum ShipmentStatus {
    IN_TRANSIT,
    LATE,
    PARTIALLY_RECEIVED,
    RECEIVED
}
