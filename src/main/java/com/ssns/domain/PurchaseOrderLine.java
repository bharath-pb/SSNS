package com.ssns.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * One line of a {@link PurchaseOrder}. {@code shippedQty} is the running
 * total consumed by accepted shipment lines (rule R14 / {@code QTY_EXCEEDS_OPEN}),
 * and is updated in the same transaction that inserts the shipment line.
 * Rows are locked {@code FOR UPDATE} (see repository) before that update to
 * keep concurrent uploads from double-spending open quantity.
 */
@Entity
@Table(name = "purchase_order_line")
public class PurchaseOrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false)
    private PurchaseOrder purchaseOrder;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private Item item;

    @Column(name = "ordered_qty", nullable = false)
    private int orderedQty;

    @Column(name = "shipped_qty", nullable = false)
    private int shippedQty;

    @Column(name = "received_qty", nullable = false)
    private int receivedQty;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected PurchaseOrderLine() {
        // JPA
    }

    public PurchaseOrderLine(PurchaseOrder purchaseOrder, int lineNumber, Item item, int orderedQty) {
        this.purchaseOrder = purchaseOrder;
        this.lineNumber = lineNumber;
        this.item = item;
        this.orderedQty = orderedQty;
    }

    public int openQty() {
        return orderedQty - shippedQty;
    }

    /** Consumes {@code qty} of open quantity; caller must hold the row lock first. */
    public void addShippedQty(int qty) {
        this.shippedQty += qty;
    }

    public Long getId() {
        return id;
    }

    public PurchaseOrder getPurchaseOrder() {
        return purchaseOrder;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public Item getItem() {
        return item;
    }

    public int getOrderedQty() {
        return orderedQty;
    }

    public int getShippedQty() {
        return shippedQty;
    }

    public int getReceivedQty() {
        return receivedQty;
    }

    public Long getVersion() {
        return version;
    }
}
