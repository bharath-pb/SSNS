package com.ssns.ingestion;

/** One shipment (ASN) created by an ingestion, for the upload response (SYSTEM_DESIGN.md section 10). */
public record ShipmentSummary(String asnNumber, int lines) {
}
