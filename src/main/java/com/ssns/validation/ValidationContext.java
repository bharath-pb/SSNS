package com.ssns.validation;

import com.ssns.domain.PurchaseOrder;
import com.ssns.domain.PurchaseOrderLine;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Per-file validation state (SYSTEM_DESIGN.md section 6.3): the preloaded POs and
 * lines (one query each, done once per file by the ingestion service), the ASN
 * reference headers, the accepted keys and the running qty reserved per PO line.
 * Rows are validated strictly in file order, so this context is single-threaded
 * and mutated in place as rows are accepted.
 */
public class ValidationContext {

    private final String supplierCode;
    private final Map<String, PurchaseOrder> purchaseOrdersByNumber;
    private final Map<String, PurchaseOrderLine> purchaseOrderLinesByKey;
    private final Set<String> existingAsnNumbers;

    private final Map<String, AsnHeaderSnapshot> referenceHeaders = new HashMap<>();
    private final Set<String> acceptedLineKeys = new HashSet<>();
    private final Map<Long, Integer> reservedQtyByPoLineId = new HashMap<>();

    public ValidationContext(String supplierCode,
                              Map<String, PurchaseOrder> purchaseOrdersByNumber,
                              Map<String, PurchaseOrderLine> purchaseOrderLinesByKey,
                              Set<String> existingAsnNumbers) {
        this.supplierCode = supplierCode;
        this.purchaseOrdersByNumber = Map.copyOf(purchaseOrdersByNumber);
        this.purchaseOrderLinesByKey = Map.copyOf(purchaseOrderLinesByKey);
        this.existingAsnNumbers = new HashSet<>(existingAsnNumbers);
    }

    /** Key for {@link #purchaseOrderLinesByKey}: a PO line is only unique within its PO. */
    public static String poLineKey(String poNumber, int lineNumber) {
        return poNumber + "#" + lineNumber;
    }

    /** Key for {@link #acceptedLineKeys}: rule R13, same ASN + PO + line as an earlier accepted row. */
    public static String lineKey(String asnNumber, String poNumber, int lineNumber) {
        return asnNumber + "|" + poNumber + "|" + lineNumber;
    }

    public String supplierCode() {
        return supplierCode;
    }

    public Optional<PurchaseOrder> findPurchaseOrder(String poNumber) {
        return Optional.ofNullable(purchaseOrdersByNumber.get(poNumber));
    }

    public Optional<PurchaseOrderLine> findPurchaseOrderLine(String poNumber, int lineNumber) {
        return Optional.ofNullable(purchaseOrderLinesByKey.get(poLineKey(poNumber, lineNumber)));
    }

    public boolean asnExistsInDatabase(String asnNumber) {
        return existingAsnNumbers.contains(asnNumber);
    }

    public Optional<AsnHeaderSnapshot> getReferenceHeader(String asnNumber) {
        return Optional.ofNullable(referenceHeaders.get(asnNumber));
    }

    /** Called by R6 the first time a (passing) row of this ASN is seen. */
    public void setReferenceHeaderIfAbsent(String asnNumber, AsnHeaderSnapshot header) {
        referenceHeaders.putIfAbsent(asnNumber, header);
    }

    public boolean isLineAlreadyAccepted(String lineKey) {
        return acceptedLineKeys.contains(lineKey);
    }

    /** Qty already reserved against this PO line by earlier accepted rows in this file. */
    public int reservedQty(Long purchaseOrderLineId) {
        return reservedQtyByPoLineId.getOrDefault(purchaseOrderLineId, 0);
    }

    /** Open qty (ordered - already shipped per the DB) minus what this file has reserved so far. */
    public int openQtyRemaining(PurchaseOrderLine line) {
        return line.openQty() - reservedQty(line.getId());
    }

    /** Marks a row as accepted: records its key and reserves its qty against the PO line. */
    public void acceptRow(String asnNumber, String poNumber, int lineNumber, Long purchaseOrderLineId, int qty) {
        acceptedLineKeys.add(lineKey(asnNumber, poNumber, lineNumber));
        reservedQtyByPoLineId.merge(purchaseOrderLineId, qty, Integer::sum);
    }
}
