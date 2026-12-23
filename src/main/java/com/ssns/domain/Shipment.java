package com.ssns.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "shipment")
public class Shipment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Null for seeded history rows that predate any uploaded file. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shipment_file_id")
    private ShipmentFile shipmentFile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "asn_number", nullable = false, length = 50)
    private String asnNumber;

    @Column(name = "ship_date", nullable = false)
    private LocalDate shipDate;

    @Column(name = "expected_delivery_date", nullable = false)
    private LocalDate expectedDeliveryDate;

    @Column(name = "carrier", nullable = false, length = 50)
    private String carrier;

    @Column(name = "tracking_number", length = 100)
    private String trackingNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ShipmentStatus status;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected Shipment() {
        // JPA
    }

    public Shipment(ShipmentFile shipmentFile, Supplier supplier, String asnNumber, LocalDate shipDate,
                     LocalDate expectedDeliveryDate, String carrier, String trackingNumber,
                     ShipmentStatus status) {
        this.shipmentFile = shipmentFile;
        this.supplier = supplier;
        this.asnNumber = asnNumber;
        this.shipDate = shipDate;
        this.expectedDeliveryDate = expectedDeliveryDate;
        this.carrier = carrier;
        this.trackingNumber = trackingNumber;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public ShipmentFile getShipmentFile() {
        return shipmentFile;
    }

    public Supplier getSupplier() {
        return supplier;
    }

    public String getAsnNumber() {
        return asnNumber;
    }

    public LocalDate getShipDate() {
        return shipDate;
    }

    public LocalDate getExpectedDeliveryDate() {
        return expectedDeliveryDate;
    }

    public String getCarrier() {
        return carrier;
    }

    public String getTrackingNumber() {
        return trackingNumber;
    }

    public ShipmentStatus getStatus() {
        return status;
    }

    public void setStatus(ShipmentStatus status) {
        this.status = status;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
