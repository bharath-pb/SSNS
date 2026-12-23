-- =====================================================================
-- SSNS - Supplier Shipment Notice Service
-- V1: Core schema (Milestone 1)
-- PostgreSQL 13+ (gen_random_uuid() is built in)
-- =====================================================================

-- ---------------------------------------------------------------------
-- Master data
-- ---------------------------------------------------------------------
CREATE TABLE supplier (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_code  VARCHAR(20)  NOT NULL,
    name           VARCHAR(200) NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_supplier_code UNIQUE (supplier_code)
);

CREATE TABLE item (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_code    VARCHAR(30)  NOT NULL,
    description  VARCHAR(200) NOT NULL,
    uom          VARCHAR(10)  NOT NULL DEFAULT 'EA',
    CONSTRAINT uq_item_code UNIQUE (item_code)
);

-- ---------------------------------------------------------------------
-- Purchase orders
-- ---------------------------------------------------------------------
CREATE TABLE purchase_order (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    po_number      VARCHAR(30) NOT NULL,
    supplier_id    BIGINT      NOT NULL REFERENCES supplier(id),
    status         VARCHAR(20) NOT NULL,
    order_date     DATE        NOT NULL,
    expected_date  DATE        NOT NULL,
    version        BIGINT      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_po_number UNIQUE (po_number),
    CONSTRAINT ck_po_status CHECK (status IN ('OPEN', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_po_dates  CHECK (expected_date >= order_date)
);
CREATE INDEX ix_po_supplier ON purchase_order (supplier_id);
CREATE INDEX ix_po_status   ON purchase_order (status);

CREATE TABLE purchase_order_line (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    purchase_order_id  BIGINT NOT NULL REFERENCES purchase_order(id),
    line_number        INT    NOT NULL,
    item_id            BIGINT NOT NULL REFERENCES item(id),
    ordered_qty        INT    NOT NULL,
    shipped_qty        INT    NOT NULL DEFAULT 0,
    received_qty       INT    NOT NULL DEFAULT 0,
    version            BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_po_line                UNIQUE (purchase_order_id, line_number),
    CONSTRAINT ck_pol_line_number        CHECK (line_number > 0),
    CONSTRAINT ck_pol_ordered_qty        CHECK (ordered_qty > 0),
    CONSTRAINT ck_pol_shipped_qty        CHECK (shipped_qty >= 0),
    CONSTRAINT ck_pol_received_qty       CHECK (received_qty >= 0),
    -- DB safety net for rule R14 (QTY_EXCEEDS_OPEN)
    CONSTRAINT ck_pol_shipped_le_ordered CHECK (shipped_qty <= ordered_qty)
);
CREATE INDEX ix_pol_item ON purchase_order_line (item_id);

-- ---------------------------------------------------------------------
-- Uploaded files (audit + idempotency)
-- ---------------------------------------------------------------------
CREATE TABLE shipment_file (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    public_id         UUID         NOT NULL DEFAULT gen_random_uuid(),
    supplier_id       BIGINT       NOT NULL REFERENCES supplier(id),
    original_name     VARCHAR(255) NOT NULL,
    content_type      VARCHAR(100),
    size_bytes        BIGINT       NOT NULL,
    content_sha256    VARCHAR(64)  NOT NULL,
    outcome           VARCHAR(20)  NOT NULL,
    total_rows        INT          NOT NULL DEFAULT 0,
    accepted_rows     INT          NOT NULL DEFAULT 0,
    rejected_rows     INT          NOT NULL DEFAULT 0,
    storage_status    VARCHAR(20)  NOT NULL DEFAULT 'PENDING',  -- M2: S3 audit copy
    storage_key       VARCHAR(500),                              -- M2
    storage_attempts  INT          NOT NULL DEFAULT 0,           -- M2
    uploaded_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_file_public_id UNIQUE (public_id),
    CONSTRAINT uq_file_hash      UNIQUE (supplier_id, content_sha256),
    CONSTRAINT ck_file_outcome   CHECK (outcome IN ('ACCEPTED', 'PARTIALLY_ACCEPTED', 'REJECTED')),
    CONSTRAINT ck_file_storage   CHECK (storage_status IN ('PENDING', 'UPLOADED', 'FAILED')),
    CONSTRAINT ck_file_counts    CHECK (total_rows = accepted_rows + rejected_rows
                                        AND accepted_rows >= 0 AND rejected_rows >= 0),
    CONSTRAINT ck_file_size      CHECK (size_bytes >= 0),
    CONSTRAINT ck_file_sha256    CHECK (content_sha256 ~ '^[0-9a-f]{64}$')
);
CREATE INDEX ix_file_uploaded_at    ON shipment_file (uploaded_at);
CREATE INDEX ix_file_storage_status ON shipment_file (storage_status) WHERE storage_status <> 'UPLOADED';

-- ---------------------------------------------------------------------
-- Shipments (one per ASN)
-- ---------------------------------------------------------------------
CREATE TABLE shipment (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shipment_file_id        BIGINT      REFERENCES shipment_file(id),  -- NULL for seeded history
    supplier_id             BIGINT      NOT NULL REFERENCES supplier(id),
    asn_number              VARCHAR(50) NOT NULL,
    ship_date               DATE        NOT NULL,
    expected_delivery_date  DATE        NOT NULL,
    carrier                 VARCHAR(50) NOT NULL,
    tracking_number         VARCHAR(100),
    status                  VARCHAR(20) NOT NULL,
    version                 BIGINT      NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_supplier_asn    UNIQUE (supplier_id, asn_number),
    CONSTRAINT ck_shipment_status CHECK (status IN ('IN_TRANSIT', 'LATE', 'PARTIALLY_RECEIVED', 'RECEIVED')),
    CONSTRAINT ck_shipment_dates  CHECK (expected_delivery_date >= ship_date)
);
CREATE INDEX ix_shipment_status_expected ON shipment (status, expected_delivery_date);  -- M2 LATE job
CREATE INDEX ix_shipment_file            ON shipment (shipment_file_id);

CREATE TABLE shipment_line (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shipment_id             BIGINT NOT NULL REFERENCES shipment(id),
    purchase_order_line_id  BIGINT NOT NULL REFERENCES purchase_order_line(id),
    source_line_number      INT,                                -- physical CSV line; NULL for seed
    quantity                INT    NOT NULL,
    received_qty            INT    NOT NULL DEFAULT 0,
    version                 BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_shipment_po_line UNIQUE (shipment_id, purchase_order_line_id),
    CONSTRAINT ck_sl_quantity      CHECK (quantity > 0),
    CONSTRAINT ck_sl_received      CHECK (received_qty >= 0)
);
CREATE INDEX ix_sl_po_line ON shipment_line (purchase_order_line_id);

-- ---------------------------------------------------------------------
-- Rejected rows
-- ---------------------------------------------------------------------
CREATE TABLE shipment_reject (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shipment_file_id    BIGINT       NOT NULL REFERENCES shipment_file(id),
    source_line_number  INT          NOT NULL,
    asn_number          VARCHAR(50),
    reason_code         VARCHAR(40)  NOT NULL,
    reason_message      VARCHAR(500) NOT NULL,
    field_name          VARCHAR(50),
    original_value      VARCHAR(500),
    raw_line            TEXT         NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_reject_reason CHECK (reason_code IN (
        'REQUIRED_FIELD_MISSING', 'INVALID_FORMAT', 'INVALID_QUANTITY', 'INVALID_DATE_RANGE',
        'SUPPLIER_MISMATCH', 'HEADER_INCONSISTENT', 'ASN_ALREADY_EXISTS',
        'PO_NOT_FOUND', 'PO_SUPPLIER_MISMATCH', 'PO_NOT_OPEN', 'PO_LINE_NOT_FOUND',
        'ITEM_NOT_ON_PO', 'DUPLICATE_LINE', 'QTY_EXCEEDS_OPEN'))
);
CREATE INDEX ix_reject_file   ON shipment_reject (shipment_file_id, source_line_number);
CREATE INDEX ix_reject_reason ON shipment_reject (reason_code);

-- ---------------------------------------------------------------------
-- Convenience view: PO line quantities (used by PO detail API in M2)
-- ---------------------------------------------------------------------
CREATE VIEW v_po_line_quantities AS
SELECT po.po_number,
       s.supplier_code,
       po.status                          AS po_status,
       pol.line_number,
       i.item_code,
       pol.ordered_qty,
       pol.shipped_qty,
       pol.received_qty,
       pol.ordered_qty - pol.shipped_qty  AS open_qty,
       pol.shipped_qty - pol.received_qty AS in_transit_qty
FROM purchase_order_line pol
JOIN purchase_order po ON po.id = pol.purchase_order_id
JOIN supplier s        ON s.id  = po.supplier_id
JOIN item i            ON i.id  = pol.item_id;
