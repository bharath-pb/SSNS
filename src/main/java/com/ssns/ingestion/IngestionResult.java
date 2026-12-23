package com.ssns.ingestion;

import com.ssns.domain.ShipmentFile;

import java.util.List;

/** The outcome of {@link ShipmentIngestionService#ingest}, ready to render as the upload response. */
public record IngestionResult(ShipmentFile shipmentFile, List<ShipmentSummary> shipments) {

    public IngestionResult {
        shipments = List.copyOf(shipments);
    }
}
