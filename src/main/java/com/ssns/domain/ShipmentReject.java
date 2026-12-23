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

import java.time.Instant;

@Entity
@Table(name = "shipment_reject")
public class ShipmentReject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_file_id", nullable = false)
    private ShipmentFile shipmentFile;

    @Column(name = "source_line_number", nullable = false)
    private int sourceLineNumber;

    @Column(name = "asn_number", length = 50)
    private String asnNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", nullable = false, length = 40)
    private ReasonCode reasonCode;

    @Column(name = "reason_message", nullable = false, length = 500)
    private String reasonMessage;

    @Column(name = "field_name", length = 50)
    private String fieldName;

    @Column(name = "original_value", length = 500)
    private String originalValue;

    @Column(name = "raw_line", nullable = false)
    private String rawLine;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected ShipmentReject() {
        // JPA
    }

    public ShipmentReject(ShipmentFile shipmentFile, int sourceLineNumber, String asnNumber,
                           ReasonCode reasonCode, String reasonMessage, String fieldName,
                           String originalValue, String rawLine) {
        this.shipmentFile = shipmentFile;
        this.sourceLineNumber = sourceLineNumber;
        this.asnNumber = asnNumber;
        this.reasonCode = reasonCode;
        this.reasonMessage = reasonMessage;
        this.fieldName = fieldName;
        this.originalValue = originalValue;
        this.rawLine = rawLine;
    }

    public Long getId() {
        return id;
    }

    public ShipmentFile getShipmentFile() {
        return shipmentFile;
    }

    public int getSourceLineNumber() {
        return sourceLineNumber;
    }

    public String getAsnNumber() {
        return asnNumber;
    }

    public ReasonCode getReasonCode() {
        return reasonCode;
    }

    public String getReasonMessage() {
        return reasonMessage;
    }

    public String getFieldName() {
        return fieldName;
    }

    public String getOriginalValue() {
        return originalValue;
    }

    public String getRawLine() {
        return rawLine;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
