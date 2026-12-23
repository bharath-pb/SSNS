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

@Entity
@Table(name = "shipment_line")
public class ShipmentLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_id", nullable = false)
    private Shipment shipment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_line_id", nullable = false)
    private PurchaseOrderLine purchaseOrderLine;

    /** Physical CSV line number this row came from; null for seeded history. */
    @Column(name = "source_line_number")
    private Integer sourceLineNumber;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "received_qty", nullable = false)
    private int receivedQty;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected ShipmentLine() {
        // JPA
    }

    public ShipmentLine(Shipment shipment, PurchaseOrderLine purchaseOrderLine,
                         Integer sourceLineNumber, int quantity) {
        this.shipment = shipment;
        this.purchaseOrderLine = purchaseOrderLine;
        this.sourceLineNumber = sourceLineNumber;
        this.quantity = quantity;
    }

    public Long getId() {
        return id;
    }

    public Shipment getShipment() {
        return shipment;
    }

    public PurchaseOrderLine getPurchaseOrderLine() {
        return purchaseOrderLine;
    }

    public Integer getSourceLineNumber() {
        return sourceLineNumber;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getReceivedQty() {
        return receivedQty;
    }

    public Long getVersion() {
        return version;
    }
}
