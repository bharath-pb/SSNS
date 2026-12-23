package com.ssns.api;

import com.ssns.domain.ReasonCode;
import com.ssns.domain.ShipmentReject;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.UUID;

/** GET /api/v1/shipment-notices/{fileId}/rejects response body. */
public record RejectPageResponse(
        UUID fileId,
        int page,
        int size,
        long totalElements,
        int totalPages,
        List<RejectItem> rejects) {

    public record RejectItem(int line, String asnNumber, ReasonCode reasonCode, String message,
                             String field, String originalValue) {

        static RejectItem from(ShipmentReject r) {
            return new RejectItem(r.getSourceLineNumber(), r.getAsnNumber(), r.getReasonCode(),
                    r.getReasonMessage(), r.getFieldName(), r.getOriginalValue());
        }
    }

    public static RejectPageResponse from(UUID fileId, Page<ShipmentReject> page) {
        return new RejectPageResponse(fileId, page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages(), page.map(RejectItem::from).getContent());
    }
}
