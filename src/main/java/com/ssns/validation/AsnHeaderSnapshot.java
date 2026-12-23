package com.ssns.validation;

import java.time.LocalDate;
import java.util.Objects;

/**
 * The header-level fields of an ASN (SYSTEM_DESIGN.md section 5): every row of the
 * same ASN must repeat the same values. The first row of an ASN to pass R1-R5
 * becomes the reference that later rows are compared against (rule R6).
 */
public record AsnHeaderSnapshot(
        String supplierCode,
        LocalDate shipDate,
        LocalDate expectedDeliveryDate,
        String carrier,
        String trackingNumber) {

    public AsnHeaderSnapshot {
        trackingNumber = normalizeBlank(trackingNumber);
    }

    private static String normalizeBlank(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    public boolean matches(AsnHeaderSnapshot other) {
        return Objects.equals(supplierCode, other.supplierCode)
                && Objects.equals(shipDate, other.shipDate)
                && Objects.equals(expectedDeliveryDate, other.expectedDeliveryDate)
                && Objects.equals(carrier, other.carrier)
                && Objects.equals(trackingNumber, other.trackingNumber);
    }
}
