package com.ssns.ingestion;

import com.ssns.domain.PurchaseOrderLine;

/** One row that passed every rule, pending its {@link com.ssns.domain.ShipmentLine}. */
record AcceptedRow(String asnNumber, int sourceLineNumber, PurchaseOrderLine purchaseOrderLine, int quantity) {
}
