package com.ssns.api;

import com.ssns.domain.FileOutcome;
import com.ssns.domain.ShipmentFile;
import com.ssns.ingestion.IngestionResult;
import com.ssns.ingestion.ShipmentSummary;

import java.util.List;
import java.util.UUID;

/** POST /api/v1/shipment-notices response body (SYSTEM_DESIGN.md section 10). */
public record ShipmentNoticeResponse(
        UUID fileId,
        String fileName,
        FileOutcome outcome,
        int totalRows,
        int acceptedRows,
        int rejectedRows,
        List<ShipmentSummary> shipments,
        String rejectsUrl) {

    public static ShipmentNoticeResponse from(IngestionResult result) {
        ShipmentFile file = result.shipmentFile();
        String rejectsUrl = "/api/v1/shipment-notices/" + file.getPublicId() + "/rejects";
        return new ShipmentNoticeResponse(file.getPublicId(), file.getOriginalName(), file.getOutcome(),
                file.getTotalRows(), file.getAcceptedRows(), file.getRejectedRows(), result.shipments(), rejectsUrl);
    }
}
