# Supplier Shipment Notice Service (SSNS) — System Design
>> **Milestone 1 scope (due 21 Dec 2026):** design, schema and seed data, validated config and secrets handling, the upload endpoint, file, header, row and cross-row validation, reject handling, unit tests and the messy-file integration test.
> Items marked *(M2)* are designed here but built later.

---

## 1. Goals and Non-Goals

| In scope (M1) | Deferred (M2+) |
|---|---|
| Versioned CSV upload API (`/api/v1`) | S3 audit-copy upload (column already in schema) |
| File-level checks (size, type, columns, duplicate file) | SQS events, retry, back-off, DLQ, outbox |
| Header, row and cross-row validation with reason codes | Cron job for LATE shipments, retries and purge, with ShedLock |
| Persisting accepted shipments and rejected rows | Arrival API, search APIs, PO detail |
| Flyway schema and seed POs | OAuth2 / mTLS, per-supplier rate limiting |
| Per-supplier API keys (`X-API-Key`) and admin supplier onboarding API | |
| `@Validated` config and externalised secrets | |
| Unit tests and the Testcontainers messy-file IT | |

## 2. Tech Stack

| Concern | Choice | Reason |
|---|---|---|
| Runtime | Java 21, Spring Boot 3.4.x | LTS, records, virtual threads available |
| DB | PostgreSQL 16 | Required |
| Migrations | Flyway | Versioned, repeatable schema |
| CSV parsing | Apache Commons CSV | Streaming, handles quotes and BOM |
| API docs | springdoc-openapi (Swagger UI) | Live docs |
| Errors | RFC 7807 `ProblemDetail` | Consistent errors |
| Secrets | Env vars locally; AWS Secrets Manager via `spring-cloud-aws` (LocalStack locally) | No secrets in code |
| Tests | JUnit 5, AssertJ, Mockito, Testcontainers (Postgres) | Real DB in the IT |
| Monitoring | Spring Boot Actuator and Micrometer | Health and metrics |

## 3. Architecture

```mermaid
flowchart LR
    S[Supplier client] -->|POST CSV<br/>X-API-Key| API[ShipmentNoticeController<br/>/api/v1]
    API --> SR[SupplierResolver<br/>SHA-256 key lookup]
    SR --> DB
    ADM[Admin / onboarding client] -->|X-Admin-Key| AC[AdminSupplierController<br/>/api/v1/admin/suppliers]
    AC --> DB
    API --> FV[FileValidator<br/>size/type/encoding/columns]
    FV --> DUP[DuplicateFileCheck<br/>SHA-256]
    DUP --> P[CsvParser<br/>streaming]
    P --> VE[ValidationEngine<br/>row rules → header rules → cross-row rules]
    VE --> SVC[ShipmentIngestionService<br/>@Transactional]
    SVC --> DB[(PostgreSQL)]
    SVC -. M2 .-> S3[(S3 audit copy)]
    SVC -. M2 .-> OB[Outbox → SQS]
    CRON[Scheduler + ShedLock M2] -. LATE / retry / purge .-> DB
```

### Package layout
```
com.ssns
 ├─ api            (controllers incl. AdminSupplierController, DTOs incl. AdminDtos, ProblemDetail advice)
 ├─ config         (SsnsProperties @Validated, AdminProperties, AdminWebConfig, OpenAPI, Clock bean)
 ├─ onboarding     (AdminAuthenticator interceptor, SupplierOnboardingService)
 ├─ ingestion      (FileValidator, CsvParser, ShipmentIngestionService)
 ├─ validation     (RowRule, ValidationContext, rules/*, ReasonCode)
 ├─ domain         (JPA entities, enums)
 ├─ repository     (Spring Data JPA)
 └─ common         (hashing, time, exceptions)
```

## 4. Upload Flow (sequence)

```mermaid
sequenceDiagram
    participant C as Supplier
    participant API as Controller
    participant FV as FileValidator
    participant SVC as IngestionService
    participant DB as PostgreSQL
    C->>API: POST /api/v1/shipment-notices (multipart file, X-API-Key)
    API->>DB: SupplierResolver: find key by SHA-256 (JOIN FETCH supplier)
    DB-->>API: missing/unknown/revoked/expired → 401 API_KEY_INVALID; inactive supplier → 403
    API->>FV: check empty/size/ext/content-type/UTF-8/required columns/row limit
    FV-->>API: fail → 400/413/415 ProblemDetail (nothing persisted)
    API->>SVC: ingest(supplier, bytes)
    SVC->>DB: BEGIN; INSERT shipment_file (unique supplier+sha256)
    DB-->>SVC: unique violation → 409 DUPLICATE_FILE
    SVC->>DB: SELECT PO lines ... FOR UPDATE (ordered by id)
    SVC->>SVC: run rules row by row (in file order)
    SVC->>DB: INSERT shipment, shipment_line, shipment_reject; UPDATE po_line.shipped_qty
    SVC->>DB: UPDATE shipment_file counts; COMMIT
    SVC-->>API: summary
    API-->>C: 201 Created {fileId, totalRows, accepted, rejected, shipments[], rejectsUrl}
```

**Idempotency and crash safety**
- The whole file is processed in **one transaction**. A crash rolls everything back, so a retry is safe.
- The `UNIQUE (supplier_id, content_sha256)` constraint stops two concurrent identical uploads from both committing. The loser gets a 409.
- PO lines are locked with `FOR UPDATE`, always in ascending id order to avoid deadlocks. This stops two different files from shipping more than the open quantity on the same PO line.
- *(M2)* The S3 upload and SQS publish run **after commit**. They are driven by `storage_status` and an outbox table, and retried by cron.

## 5. CSV Specification

- Encoding: UTF-8 (a BOM is tolerated and stripped). Delimiter: `,`. Quote character: `"`. Line 1 is the header row.
- Allowed files: extension `.csv`, with content type `text/csv`, `application/vnd.ms-excel` or `application/octet-stream`.
- Limits: max 5 MB and max 10,000 data rows (both configurable).
- Header names are matched case-insensitively and trimmed. Column order does not matter, and extra columns are ignored.
- All values are trimmed. **Fully blank lines are ignored and not counted.**
- Dates use ISO `yyyy-MM-dd`. Quantity is a positive integer.

| Column | Required | Level | Example |
|---|---|---|---|
| `supplier_code` | Y | header | `SUP-001` |
| `asn_number` | Y | header (groups rows into one shipment) | `ASN-A-001` |
| `ship_date` | Y | header | `2026-12-10` |
| `expected_delivery_date` | Y | header | `2026-12-15` |
| `carrier` | Y | header | `DHL` |
| `tracking_number` | N | header | `TRK1001` |
| `po_number` | Y | line | `PO-1001` |
| `po_line` | Y | line | `1` |
| `item_code` | Y | line | `ITM-1001` |
| `quantity` | Y | line | `40` |
| `uom` | N | line | `EA` |

**"Header" meaning:** one file can contain several ASNs (shipments). Each row repeats its ASN's header fields. The first row of an ASN that passes rules R1–R5 becomes that ASN's **reference header**. Later rows must match it.

## 6. Validation Model

### 6.1 Policy decisions (assumptions to confirm)
1. **File-level failure means the whole file is rejected.** An HTTP error is returned and nothing is persisted.
2. **Row level uses partial acceptance.** Valid rows are saved and invalid rows go to `shipment_reject`.
3. **One reason per row (fail fast).** Rules run in the fixed order below, and the first failure is recorded. This keeps counts deterministic.
4. **Open qty = `ordered_qty − shipped_qty`**, where `shipped_qty` already includes in-transit quantities.
5. **Cross-row quantity is cumulative in file order.** Only *accepted* rows consume open qty. The row that pushes the total over the open qty is rejected.
6. **Duplicate line** means the same `(asn_number, po_number, po_line)` as an earlier *accepted* row in the same file.
7. An ASN with no accepted rows creates **no shipment**.

### 6.2 File-level checks (HTTP errors)

| Code | HTTP | Condition |
|---|---|---|
| `API_KEY_INVALID` | 401 | `X-API-Key` missing, unknown, revoked or expired (one generic answer so keys cannot be probed) |
| `SUPPLIER_INACTIVE` | 403 | The key is valid but the supplier is inactive |
| `FILE_EMPTY` | 400 | 0 bytes, or no data rows |
| `FILE_TOO_LARGE` | 413 | Over `ssns.upload.max-file-size` |
| `FILE_TYPE_INVALID` | 415 | Wrong extension or content type |
| `ENCODING_INVALID` | 400 | Not valid UTF-8 |
| `MISSING_REQUIRED_COLUMNS` | 400 | Any required header is absent (the response lists them) |
| `TOO_MANY_ROWS` | 400 | Over `ssns.upload.max-rows` |
| `DUPLICATE_FILE` | 409 | Same SHA-256 already processed for this supplier (the response includes the original `fileId`) |

### 6.3 Row, header and cross-row rules (in evaluation order)

| # | Reason code | Type | Rule |
|---|---|---|---|
| R1 | `REQUIRED_FIELD_MISSING` | row | A required value is blank |
| R2 | `INVALID_FORMAT` | row | Quantity is not an integer, a date is not ISO, or `po_line` is not an integer |
| R3 | `INVALID_QUANTITY` | row | quantity ≤ 0 |
| R4 | `INVALID_DATE_RANGE` | row | `expected_delivery_date` < `ship_date` |
| R5 | `SUPPLIER_MISMATCH` | row | `supplier_code` ≠ uploading supplier |
| R6 | `HEADER_INCONSISTENT` | header | ASN header fields differ from the ASN reference header |
| R7 | `ASN_ALREADY_EXISTS` | header | ASN already exists in the DB for this supplier |
| R8 | `PO_NOT_FOUND` | reference | PO does not exist |
| R9 | `PO_SUPPLIER_MISMATCH` | reference | PO belongs to another supplier |
| R10 | `PO_NOT_OPEN` | reference | PO status is `CLOSED` or `CANCELLED` |
| R11 | `PO_LINE_NOT_FOUND` | reference | Line number not on the PO |
| R12 | `ITEM_NOT_ON_PO` | reference | `item_code` ≠ the PO line's item |
| R13 | `DUPLICATE_LINE` | cross-row | Same ASN, PO and line as an earlier accepted row |
| R14 | `QTY_EXCEEDS_OPEN` | cross-row | Cumulative accepted qty in the file plus this row > open qty |

Each rule implements `RowRule { Optional<Reject> apply(CsvRow row, ValidationContext ctx); }`. `ValidationContext` holds the preloaded POs and lines (one query), the ASN reference headers, the accepted keys and the running qty per PO line. Every rule can be unit-tested on its own.

## 7. Database Schema (Flyway `V1__schema.sql`)

> **Source of truth:** `src/main/resources/db/migration/V1__schema.sql`, `V3__supplier_api_key.sql`, and the seeds `src/main/resources/db/seed/V2__seed_mock_data.sql` and `V4__seed_api_keys.sql`. Helper scripts are in `sql/` (`verify_seed.sql`, `reset_data.sql`). The SQL files add a few things the snippets below don't show: named constraints, `shipment_reject.asn_number`, `shipment_line.version`, and the `v_po_line_quantities` view.

```mermaid
erDiagram
    SUPPLIER ||--o{ SUPPLIER_API_KEY : "authenticates with"
    SUPPLIER ||--o{ PURCHASE_ORDER : owns
    PURCHASE_ORDER ||--|{ PURCHASE_ORDER_LINE : has
    ITEM ||--o{ PURCHASE_ORDER_LINE : "ordered as"
    SUPPLIER ||--o{ SHIPMENT_FILE : uploads
    SHIPMENT_FILE ||--o{ SHIPMENT : creates
    SHIPMENT_FILE ||--o{ SHIPMENT_REJECT : records
    SHIPMENT ||--|{ SHIPMENT_LINE : contains
    PURCHASE_ORDER_LINE ||--o{ SHIPMENT_LINE : "shipped by"
```

```sql
CREATE TABLE supplier (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_code  VARCHAR(20)  NOT NULL UNIQUE,
    name           VARCHAR(200) NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE item (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_code    VARCHAR(30)  NOT NULL UNIQUE,
    description  VARCHAR(200) NOT NULL,
    uom          VARCHAR(10)  NOT NULL DEFAULT 'EA'
);

CREATE TABLE purchase_order (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    po_number      VARCHAR(30) NOT NULL UNIQUE,
    supplier_id    BIGINT      NOT NULL REFERENCES supplier(id),
    status         VARCHAR(20) NOT NULL CHECK (status IN ('OPEN','CLOSED','CANCELLED')),
    order_date     DATE        NOT NULL,
    expected_date  DATE        NOT NULL,
    version        BIGINT      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_po_supplier ON purchase_order(supplier_id);

CREATE TABLE purchase_order_line (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    purchase_order_id  BIGINT  NOT NULL REFERENCES purchase_order(id),
    line_number        INT     NOT NULL,
    item_id            BIGINT  NOT NULL REFERENCES item(id),
    ordered_qty        INT     NOT NULL CHECK (ordered_qty > 0),
    shipped_qty        INT     NOT NULL DEFAULT 0 CHECK (shipped_qty >= 0),
    received_qty       INT     NOT NULL DEFAULT 0 CHECK (received_qty >= 0),
    version            BIGINT  NOT NULL DEFAULT 0,
    CONSTRAINT uq_po_line UNIQUE (purchase_order_id, line_number),
    CONSTRAINT ck_shipped_le_ordered CHECK (shipped_qty <= ordered_qty)  -- DB safety net for R14
);

CREATE TABLE shipment_file (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    public_id        UUID         NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    supplier_id      BIGINT       NOT NULL REFERENCES supplier(id),
    original_name    VARCHAR(255) NOT NULL,
    content_type     VARCHAR(100),
    size_bytes       BIGINT       NOT NULL,
    content_sha256   CHAR(64)     NOT NULL,
    outcome          VARCHAR(20)  NOT NULL CHECK (outcome IN ('ACCEPTED','PARTIALLY_ACCEPTED','REJECTED')),
    total_rows       INT          NOT NULL,
    accepted_rows    INT          NOT NULL,
    rejected_rows    INT          NOT NULL,
    storage_status   VARCHAR(20)  NOT NULL DEFAULT 'PENDING' CHECK (storage_status IN ('PENDING','UPLOADED','FAILED')), -- M2
    storage_key      VARCHAR(500),                                                                                     -- M2
    storage_attempts INT          NOT NULL DEFAULT 0,                                                                  -- M2
    uploaded_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_file_hash UNIQUE (supplier_id, content_sha256),
    CONSTRAINT ck_counts CHECK (total_rows = accepted_rows + rejected_rows)
);

CREATE TABLE shipment (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shipment_file_id        BIGINT      REFERENCES shipment_file(id),   -- NULL for seeded history
    supplier_id             BIGINT      NOT NULL REFERENCES supplier(id),
    asn_number              VARCHAR(50) NOT NULL,
    ship_date               DATE        NOT NULL,
    expected_delivery_date  DATE        NOT NULL,
    carrier                 VARCHAR(50) NOT NULL,
    tracking_number         VARCHAR(100),
    status                  VARCHAR(20) NOT NULL CHECK (status IN ('IN_TRANSIT','LATE','PARTIALLY_RECEIVED','RECEIVED')),
    version                 BIGINT      NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_supplier_asn UNIQUE (supplier_id, asn_number)
);
CREATE INDEX ix_shipment_status_expected ON shipment(status, expected_delivery_date);  -- M2 LATE job

CREATE TABLE shipment_line (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shipment_id             BIGINT NOT NULL REFERENCES shipment(id),
    purchase_order_line_id  BIGINT NOT NULL REFERENCES purchase_order_line(id),
    source_line_number      INT,
    quantity                INT    NOT NULL CHECK (quantity > 0),
    received_qty            INT    NOT NULL DEFAULT 0 CHECK (received_qty >= 0),
    CONSTRAINT uq_shipment_po_line UNIQUE (shipment_id, purchase_order_line_id)
);

CREATE TABLE shipment_reject (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shipment_file_id    BIGINT       NOT NULL REFERENCES shipment_file(id),
    source_line_number  INT          NOT NULL,
    reason_code         VARCHAR(40)  NOT NULL,
    reason_message      VARCHAR(500) NOT NULL,
    field_name          VARCHAR(50),
    original_value      VARCHAR(500),
    raw_line            TEXT         NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_reject_file ON shipment_reject(shipment_file_id);

-- V3__supplier_api_key.sql: one supplier has many keys (rotation without downtime)
CREATE TABLE supplier_api_key (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_id   BIGINT       NOT NULL REFERENCES supplier(id),
    key_prefix    VARCHAR(16)  NOT NULL,                 -- first 12 chars, non-secret, for display
    key_sha256    VARCHAR(64)  NOT NULL,                 -- the plain key is never stored
    active        BOOLEAN      NOT NULL DEFAULT TRUE,     -- FALSE = revoked
    expires_at    TIMESTAMPTZ,                            -- NULL = never expires
    last_used_at  TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    revoked_at    TIMESTAMPTZ,
    CONSTRAINT uq_api_key_hash   UNIQUE (key_sha256),
    CONSTRAINT ck_api_key_sha256 CHECK (key_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_api_key_revoke CHECK (active OR revoked_at IS NOT NULL)
);
CREATE INDEX ix_api_key_supplier ON supplier_api_key (supplier_id);
```

*(M2, `V5__ops.sql`)*: `shedlock(name PK, lock_until, locked_at, locked_by)`, `job_run_history(id, job_name, started_at, finished_at, status, processed_count, error_message, node)` and `outbox_event(id, aggregate_id, event_type, payload jsonb, status, attempts, next_attempt_at)`.

## 8. Seed Data (Flyway `V2__seed_mock_data.sql`, loaded only by the `local` and `test` profiles)

```sql
INSERT INTO supplier (supplier_code, name, active) VALUES
 ('SUP-001','Acme Industrial Ltd (mock)', TRUE),
 ('SUP-002','Globex Parts Co (mock)',     TRUE),
 ('SUP-003','Initech Supplies (mock)',    FALSE);

INSERT INTO item (item_code, description, uom) VALUES
 ('ITM-1001','Hex Bolt M8','EA'),
 ('ITM-1002','Hex Nut M8','EA'),
 ('ITM-1003','Flat Washer M8','EA'),
 ('ITM-2001','Ball Bearing 6204','EA'),
 ('ITM-2002','Spur Gear 40T','EA'),
 ('ITM-3001','V-Belt A42','EA');

INSERT INTO purchase_order (po_number, supplier_id, status, order_date, expected_date)
SELECT v.po, s.id, v.st, v.od::date, v.ed::date
FROM (VALUES
 ('PO-1001','SUP-001','OPEN',     '2026-11-20','2026-12-20'),
 ('PO-1002','SUP-001','OPEN',     '2026-11-15','2026-12-18'),
 ('PO-1003','SUP-001','CLOSED',   '2026-10-01','2026-10-15'),
 ('PO-1004','SUP-001','CANCELLED','2026-11-01','2026-11-30'),
 ('PO-2001','SUP-002','OPEN',     '2026-11-25','2026-12-22'),
 ('PO-2002','SUP-002','OPEN',     '2026-11-10','2026-12-15')
) v(po, sup, st, od, ed)
JOIN supplier s ON s.supplier_code = v.sup;

INSERT INTO purchase_order_line (purchase_order_id, line_number, item_id, ordered_qty, shipped_qty, received_qty)
SELECT po.id, v.ln, i.id, v.oq, v.sq, v.rq
FROM (VALUES
 ('PO-1001',1,'ITM-1001',100,  0,  0),
 ('PO-1001',2,'ITM-1002',200,  0,  0),
 ('PO-1001',3,'ITM-1003', 50,  0,  0),
 ('PO-1002',1,'ITM-2001', 40, 30,  0),   -- 30 in transit via ASN-OLD-001 → open 10
 ('PO-1002',2,'ITM-2002', 20,  0,  0),
 ('PO-1003',1,'ITM-1001', 10, 10, 10),   -- closed, fully received
 ('PO-1004',1,'ITM-3001',  5,  0,  0),   -- cancelled
 ('PO-2001',1,'ITM-2001', 60,  0,  0),
 ('PO-2001',2,'ITM-3001', 25,  0,  0),
 ('PO-2002',1,'ITM-1002',500,300,300)    -- partially received → open 200
) v(po, ln, item, oq, sq, rq)
JOIN purchase_order po ON po.po_number = v.po
JOIN item i ON i.item_code = v.item;

-- Historical in-transit shipment (already past expected date → LATE candidate for M2 cron)
INSERT INTO shipment (supplier_id, asn_number, ship_date, expected_delivery_date, carrier, tracking_number, status)
SELECT id, 'ASN-OLD-001', DATE '2026-12-01', DATE '2026-12-05', 'DHL', 'TRK0001', 'IN_TRANSIT'
FROM supplier WHERE supplier_code = 'SUP-001';

INSERT INTO shipment_line (shipment_id, purchase_order_line_id, source_line_number, quantity)
SELECT sh.id, pol.id, NULL, 30
FROM shipment sh, purchase_order po
JOIN purchase_order_line pol ON pol.purchase_order_id = po.id AND pol.line_number = 1
WHERE sh.asn_number = 'ASN-OLD-001' AND po.po_number = 'PO-1002';
```

### Seed summary (open qty = ordered − shipped)

| PO | Supplier | Status | Line → Item | Ordered | Shipped | Received | **Open** |
|---|---|---|---|---|---|---|---|
| PO-1001 | SUP-001 | OPEN | 1 → ITM-1001 | 100 | 0 | 0 | **100** |
| | | | 2 → ITM-1002 | 200 | 0 | 0 | **200** |
| | | | 3 → ITM-1003 | 50 | 0 | 0 | **50** |
| PO-1002 | SUP-001 | OPEN | 1 → ITM-2001 | 40 | 30 | 0 | **10** |
| | | | 2 → ITM-2002 | 20 | 0 | 0 | **20** |
| PO-1003 | SUP-001 | CLOSED | 1 → ITM-1001 | 10 | 10 | 10 | 0 |
| PO-1004 | SUP-001 | CANCELLED | 1 → ITM-3001 | 5 | 0 | 0 | — |
| PO-2001 | SUP-002 | OPEN | 1 → ITM-2001 | 60 | 0 | 0 | **60** |
| | | | 2 → ITM-3001 | 25 | 0 | 0 | **25** |
| PO-2002 | SUP-002 | OPEN | 1 → ITM-1002 | 500 | 300 | 300 | **200** |

### Test API keys (`V4__seed_api_keys.sql`, `local` and `test` profiles only)

Only the SHA-256 of each key is stored. These plain values are public test keys and never exist in dev/prod.

| Supplier | `X-API-Key` | Result |
|---|---|---|
| SUP-001 | `ssns_sup001_local_test_key` | Authenticated |
| SUP-002 | `ssns_sup002_local_test_key` | Authenticated |
| SUP-003 | `ssns_sup003_local_test_key` | 403 `SUPPLIER_INACTIVE` (supplier inactive) |
| SUP-001 | `ssns_sup001_revoked_key` | 401 `API_KEY_INVALID` (revoked) |

The local/test admin key is `ssns_admin_local_key` (its hash is set in `application-local.yml` / `application-test.yml`).

## 9. Mock Files and Expected Results

Store these under `src/test/resources/files/`.

### 9.1 `clean_sup002.csv` (uploaded as SUP-002). Expected: **3 accepted / 0 rejected**, 2 shipments
```csv
supplier_code,asn_number,po_number,po_line,item_code,quantity,uom,ship_date,expected_delivery_date,carrier,tracking_number
SUP-002,ASN-B-001,PO-2001,1,ITM-2001,60,EA,2026-12-12,2026-12-19,DHL,TRKB001
SUP-002,ASN-B-001,PO-2001,2,ITM-3001,10,EA,2026-12-12,2026-12-19,DHL,TRKB001
SUP-002,ASN-B-002,PO-2002,1,ITM-1002,200,EA,2026-12-13,2026-12-20,UPS,TRKB002
```

### 9.2 `messy_sup001.csv` (uploaded as SUP-001)
```csv
supplier_code,asn_number,po_number,po_line,item_code,quantity,uom,ship_date,expected_delivery_date,carrier,tracking_number
SUP-001,ASN-A-001,PO-1001,1,ITM-1001,40,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1001,2,ITM-1002,200,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1001,1,ITM-1001,10,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1001,3,ITM-1003,60,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-9999,1,ITM-1001,5,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1003,1,ITM-1001,5,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1004,1,ITM-3001,5,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1001,4,ITM-1001,5,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1001,3,ITM-2002,5,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-2001,1,ITM-2001,5,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1001,3,ITM-1003,,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1001,3,ITM-1003,abc,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-001,PO-1001,3,ITM-1003,0,EA,2026-12-10,2026-12-15,DHL,TRK1001
SUP-001,ASN-A-002,PO-1002,1,ITM-2001,8,EA,2026-12-11,2026-12-18,FEDEX,TRK2002
SUP-001,ASN-A-002,PO-1002,2,ITM-2002,20,EA,2026-12-11,2026-12-18,FEDEX,TRK2002
SUP-001,ASN-A-003,PO-1002,1,ITM-2001,5,EA,2026-12-11,2026-12-20,UPS,TRK3003
SUP-001,ASN-A-002,PO-1001,3,ITM-1003,10,EA,2026-12-11,2026-12-25,FEDEX,TRK2002
SUP-002,ASN-A-004,PO-2001,1,ITM-2001,5,EA,2026-12-11,2026-12-18,DHL,TRK4004
SUP-001,ASN-A-005,PO-1001,3,ITM-1003,10,EA,2026-12-12,2026-12-09,DHL,TRK5005
SUP-001,ASN-OLD-001,PO-1001,3,ITM-1003,10,EA,2026-12-12,2026-12-16,DHL,TRK0009
SUP-001,ASN-A-006,PO-1001,3,ITM-1003,50,EA,2026-12-12,2026-12-17,UPS,TRK6006
SUP-001,ASN-A-006,PO-1001,1,ITM-1001,61,EA,2026-12-12,2026-12-17,UPS,TRK6006

SUP-001,ASN-A-006,PO-1001,1,ITM-1001,60,EA,2026-12-12,2026-12-17,UPS,TRK6006
```

### 9.3 Expected outcome per line (line numbers are physical file lines; line 1 is the header)

| Line | ASN | PO / line | Qty | Result | Reason code | Why |
|---|---|---|---|---|---|---|
| 2 | A-001 | PO-1001/1 | 40 | ✅ | — | open 100, cum 40 |
| 3 | A-001 | PO-1001/2 | 200 | ✅ | — | exactly the open 200 (boundary) |
| 4 | A-001 | PO-1001/1 | 10 | ❌ | `DUPLICATE_LINE` | same key as line 2 |
| 5 | A-001 | PO-1001/3 | 60 | ❌ | `QTY_EXCEEDS_OPEN` | 60 > 50 |
| 6 | A-001 | PO-9999/1 | 5 | ❌ | `PO_NOT_FOUND` | |
| 7 | A-001 | PO-1003/1 | 5 | ❌ | `PO_NOT_OPEN` | CLOSED |
| 8 | A-001 | PO-1004/1 | 5 | ❌ | `PO_NOT_OPEN` | CANCELLED |
| 9 | A-001 | PO-1001/4 | 5 | ❌ | `PO_LINE_NOT_FOUND` | |
| 10 | A-001 | PO-1001/3 | 5 | ❌ | `ITEM_NOT_ON_PO` | line 3 is ITM-1003 |
| 11 | A-001 | PO-2001/1 | 5 | ❌ | `PO_SUPPLIER_MISMATCH` | PO owned by SUP-002 |
| 12 | A-001 | PO-1001/3 | (blank) | ❌ | `REQUIRED_FIELD_MISSING` | quantity |
| 13 | A-001 | PO-1001/3 | abc | ❌ | `INVALID_FORMAT` | quantity |
| 14 | A-001 | PO-1001/3 | 0 | ❌ | `INVALID_QUANTITY` | |
| 15 | A-002 | PO-1002/1 | 8 | ✅ | — | open 10 |
| 16 | A-002 | PO-1002/2 | 20 | ✅ | — | open 20 (boundary) |
| 17 | A-003 | PO-1002/1 | 5 | ❌ | `QTY_EXCEEDS_OPEN` | cross-row: 8 + 5 = 13 > 10 |
| 18 | A-002 | PO-1001/3 | 10 | ❌ | `HEADER_INCONSISTENT` | expected date 12-25 ≠ 12-18 |
| 19 | A-004 | PO-2001/1 | 5 | ❌ | `SUPPLIER_MISMATCH` | SUP-002 in a SUP-001 upload |
| 20 | A-005 | PO-1001/3 | 10 | ❌ | `INVALID_DATE_RANGE` | expected < ship |
| 21 | OLD-001 | PO-1001/3 | 10 | ❌ | `ASN_ALREADY_EXISTS` | seeded ASN |
| 22 | A-006 | PO-1001/3 | 50 | ✅ | — | rejected rows did not consume qty |
| 23 | A-006 | PO-1001/1 | 61 | ❌ | `QTY_EXCEEDS_OPEN` | 40 + 61 = 101 > 100 |
| 24 | — | — | — | skipped | — | blank line, not counted |
| 25 | A-006 | PO-1001/1 | 60 | ✅ | — | 40 + 60 = 100; not a duplicate because line 23 was rejected |

### 9.4 Assertions for `MessyFileIT`
- HTTP **201**, `outcome = PARTIALLY_ACCEPTED`.
- **totalRows = 23, accepted = 6, rejected = 17.**
- **Shipments created: 3**: `ASN-A-001` (2 lines), `ASN-A-002` (2 lines) and `ASN-A-006` (2 lines). No shipment is created for A-003, A-004 or A-005.
- Reject breakdown: `QTY_EXCEEDS_OPEN`=3, `PO_NOT_OPEN`=2, and 1 each for `DUPLICATE_LINE`, `PO_NOT_FOUND`, `PO_LINE_NOT_FOUND`, `ITEM_NOT_ON_PO`, `PO_SUPPLIER_MISMATCH`, `REQUIRED_FIELD_MISSING`, `INVALID_FORMAT`, `INVALID_QUANTITY`, `HEADER_INCONSISTENT`, `SUPPLIER_MISMATCH`, `INVALID_DATE_RANGE`, `ASN_ALREADY_EXISTS` (17 total).
- Each reject stores `source_line_number`, `field_name`, `original_value` and `raw_line`.
- PO state afterwards:

| PO line | shipped before | shipped after | open after |
|---|---|---|---|
| PO-1001/1 | 0 | 100 | 0 |
| PO-1001/2 | 0 | 200 | 0 |
| PO-1001/3 | 0 | 50 | 0 |
| PO-1002/1 | 30 | 38 | 2 |
| PO-1002/2 | 0 | 20 | 0 |

- **Re-upload of the same file** returns **409 `DUPLICATE_FILE`**, and the DB row counts stay unchanged (idempotency).

### 9.5 File-level mock files

| File | Expected |
|---|---|
| `empty.csv` (0 bytes) | 400 `FILE_EMPTY` |
| `header_only.csv` | 400 `FILE_EMPTY` |
| `missing_columns.csv` (no `quantity`, `po_line`) | 400 `MISSING_REQUIRED_COLUMNS` listing both |
| `notice.txt` | 415 `FILE_TYPE_INVALID` |
| generated 6 MB file | 413 `FILE_TOO_LARGE` |
| generated 10,001 rows | 400 `TOO_MANY_ROWS` |
| `latin1.csv` (invalid UTF-8 bytes) | 400 `ENCODING_INVALID` |
| `bom_clean.csv` (UTF-8 BOM + clean rows) | 201, all accepted |
| any file with `X-API-Key: ssns_sup003_local_test_key` | 403 `SUPPLIER_INACTIVE` |
| any file with no `X-API-Key`, an unknown key, or `ssns_sup001_revoked_key` | 401 `API_KEY_INVALID` |

## 10. API Contract

`POST /api/v1/shipment-notices` (multipart field `file`, header `X-API-Key`; the supplier is the owner of the key)

```json
201 Created
{
  "fileId": "8f1c2c3e-...",
  "fileName": "messy_sup001.csv",
  "outcome": "PARTIALLY_ACCEPTED",
  "totalRows": 23, "acceptedRows": 6, "rejectedRows": 17,
  "shipments": [ { "asnNumber": "ASN-A-001", "lines": 2 }, { "asnNumber": "ASN-A-002", "lines": 2 }, { "asnNumber": "ASN-A-006", "lines": 2 } ],
  "rejectsUrl": "/api/v1/shipment-notices/8f1c2c3e-.../rejects"
}
```

- `GET /api/v1/shipment-notices/{fileId}` returns the summary.
- `GET /api/v1/shipment-notices/{fileId}/rejects?page=0&size=50` returns paged rejects (line, reason code, message, field, original value).
- Both GET endpoints also require `X-API-Key`; another supplier's file returns 404.
- Admin onboarding endpoints (`/api/v1/admin/suppliers/**`, header `X-Admin-Key`) are described in Section 10.1.

Error example (`application/problem+json`):
```json
{
  "type": "https://ssns.example/errors/duplicate-file",
  "title": "Duplicate file",
  "status": 409,
  "detail": "This file was already processed for supplier SUP-001.",
  "code": "DUPLICATE_FILE",
  "existingFileId": "8f1c2c3e-...",
  "traceId": "4bf92f3577b34da6"
}
```

### 10.1 Authentication & supplier onboarding

| Caller | Header | Checked by | Failure |
|---|---|---|---|
| Supplier system | `X-API-Key` (per-supplier key) | `SupplierResolver` | 401 `API_KEY_INVALID` (missing / unknown / revoked / expired), 403 `SUPPLIER_INACTIVE` |
| Admin / onboarding | `X-Admin-Key` | `AdminAuthenticator` (`HandlerInterceptor` on `/api/v1/admin/**`, runs **before** body validation) | 401 `ADMIN_UNAUTHORIZED` |

**Supplier authentication**
- Key format: `ssns_` + base64url(32 `SecureRandom` bytes) = 48 chars. It is returned **once** when issued and never stored.
- Only `key_sha256` (lowercase hex) is stored, plus a non-secret `key_prefix` (first 12 chars) for display.
- `SupplierResolver` hashes the header, looks up the key by hash (`JOIN FETCH supplier`), then checks active / expiry / supplier active. Every key failure returns the same generic 401 so keys cannot be probed.
- `last_used_at` is updated at most once per minute per key.

**Admin authentication**
- Config `ssns.admin.api-key-sha256` holds the SHA-256 of the admin key (never the key). The interceptor compares hashes in constant time.
- Blank config = admin API disabled (fail closed, always 401).

**Admin endpoints** (`AdminSupplierController`)

| Method and path | Body | Responses |
|---|---|---|
| `POST /api/v1/admin/suppliers` | `{supplierCode, name}` (`^[A-Z0-9][A-Z0-9-]{1,19}$`) | 201, 400 `REQUEST_INVALID`, 401 `ADMIN_UNAUTHORIZED`, 409 `SUPPLIER_ALREADY_EXISTS` |
| `GET /api/v1/admin/suppliers` | | 200 list |
| `GET /api/v1/admin/suppliers/{supplierCode}` | | 200, 404 `SUPPLIER_NOT_FOUND` |
| `PATCH /api/v1/admin/suppliers/{supplierCode}` | `{active: true\|false}` | 200 (deactivated suppliers get 403 on upload) |
| `POST /api/v1/admin/suppliers/{supplierCode}/api-keys` | optional `{expiresAt}` (must be in the future) | 201 with the plain `apiKey` (shown once) |
| `GET /api/v1/admin/suppliers/{supplierCode}/api-keys` | | 200 metadata only: `id, keyPrefix, active, createdAt, expiresAt, lastUsedAt, revokedAt` |
| `DELETE /api/v1/admin/suppliers/{supplierCode}/api-keys/{keyId}` | | 200 revoked (idempotent), 404 `API_KEY_NOT_FOUND` |

`REQUEST_INVALID` responses include `errors: [{field, message}]`.

**Onboarding flow:** create supplier → issue API key → hand the key to the supplier over a secure channel → supplier uploads with `X-API-Key`.

**Rotation:** a supplier may hold several active keys. Issue a new key, switch the client, then revoke the old key. No downtime.

**Swagger:** the OpenAPI spec defines the security schemes `supplierApiKey` (`X-API-Key`) and `adminApiKey` (`X-Admin-Key`). Use the **Authorize** button; the headers are not shown as operation parameters.

## 11. Configuration and Secrets

```yaml
# application.yml
spring:
  datasource:
    url: ${SSNS_DB_URL}
    username: ${SSNS_DB_USERNAME}
    password: ${SSNS_DB_PASSWORD}
  config:
    import: optional:aws-secretsmanager:ssns/${SSNS_ENV:local}/db;ssns/${SSNS_ENV:local}/admin   # dev/prod only
  flyway:
    locations: classpath:db/migration
  servlet:
    multipart: { max-file-size: 6MB, max-request-size: 6MB }   # hard cap above the app limit
ssns:
  upload:
    max-file-size: 5MB
    max-rows: 10000
    allowed-extensions: [csv]
    allowed-content-types: [text/csv, application/vnd.ms-excel, application/octet-stream]
    required-columns: [supplier_code, asn_number, po_number, po_line, item_code, quantity, ship_date, expected_delivery_date, carrier]
  admin:
    api-key-sha256: ${SSNS_ADMIN_API_KEY_SHA256:}   # hash only; blank = admin API disabled
management:
  endpoints.web.exposure.include: health,info,metrics,prometheus
---
# application-local.yml / application-test.yml
spring.flyway.locations: classpath:db/migration,classpath:db/seed
ssns.admin.api-key-sha256: <sha256 of the public test key ssns_admin_local_key>
```

```java
@Validated
@ConfigurationProperties("ssns.upload")
public record UploadProperties(
    @NotNull DataSize maxFileSize,
    @Min(1) @Max(100_000) int maxRows,
    @NotEmpty List<String> allowedExtensions,
    @NotEmpty List<String> allowedContentTypes,
    @NotEmpty List<String> requiredColumns) {}
```
If any property is invalid, **the app fails at startup**. A `ConfigValidationTest` proves this.

**Secrets rules**
- Nothing is hard-coded in `application*.yml`. Only `${ENV}` placeholders are used.
- **Local:** `docker-compose.yml` plus a git-ignored `.env`. A committed `.env.example` has dummy values.
- **Dev/Prod:** AWS Secrets Manager secret `ssns/<env>/db` (JSON keys `spring.datasource.username` and `spring.datasource.password`), read with the IAM role, and `ssns/<env>/admin` (JSON key `ssns.admin.api-key-sha256`, the hash of the admin key). You can test this with **LocalStack**.
- **API keys:** supplier keys and the admin key are stored only as SHA-256 hashes. Plain supplier keys are shown once at issue time.
- **Tests:** Testcontainers creates throwaway credentials at runtime.
- Secrets are never logged. Actuator `env` and `configprops` endpoints are not exposed.

## 12. Observability

- Micrometer metrics: `ssns.upload.files{outcome}`, `ssns.upload.rows{result=accepted|rejected}`, `ssns.reject.reasons{code}`, and the `ssns.upload.duration` timer.
- Structured logs include `fileId`, `supplierCode` and `traceId`. Raw row content is never logged at INFO level.

## 13. Test Plan

| Level | What | Tool |
|---|---|---|
| Unit | Each rule R1–R14: pass, fail and boundary cases (qty = open, open + 1) | JUnit, AssertJ |
| Unit | `FileValidator`: each file-level code | JUnit |
| Unit | `CsvParser`: BOM, quotes, blank lines, column order, extra columns | JUnit |
| Unit | `UploadProperties` invalid → context fails | `ApplicationContextRunner` |
| Integration | `MessyFileIT`: exact counts, reasons and PO state (Section 9.4) | Testcontainers Postgres, MockMvc |
| Integration | `CleanFileIT`, `DuplicateFileIT` (409, no change), file-level ITs | Testcontainers |
| Integration | `SupplierOnboardingIT`: admin auth, create / deactivate supplier, issue / list / revoke keys, rotation, 401 / 403 / 404 / 409 | Testcontainers, MockMvc |
| Integration | Concurrency: two different files against the same PO line in parallel → never over-ships | Testcontainers, `ExecutorService` |

## 14. Shipment State Machine *(M2)*

```mermaid
stateDiagram-v2
    [*] --> IN_TRANSIT : accepted on upload
    IN_TRANSIT --> LATE : cron, today > expected_delivery_date
    IN_TRANSIT --> PARTIALLY_RECEIVED : arrival (short)
    LATE --> PARTIALLY_RECEIVED : arrival (short)
    IN_TRANSIT --> RECEIVED : arrival (full/over)
    LATE --> RECEIVED : arrival (full/over)
    PARTIALLY_RECEIVED --> RECEIVED : remaining arrival
```

## 15. Risks and Open Questions

| # | Item | Current assumption |
|---|---|---|
| 1 | Partial vs all-or-nothing acceptance | Partial at row level |
| 2 | One vs many reasons per row | One (first failing rule) |
| 3 | Open qty definition | ordered − shipped |
| 4 | Supplier auth | Per-supplier API key in `X-API-Key` (SHA-256 stored, rotatable); admin onboarding API behind `X-Admin-Key`. OAuth2 / mTLS later |
| 5 | Persist file-level rejected files? | No (logged only); S3 audit copy only for processed files (M2) |
| 6 | Time zone for dates | `Asia/Kolkata`, injected `Clock` |
| 7 | Sync vs async upload | Synchronous (fine for 10k rows) |

## 16. Milestone 1 Delivery Checklist (21 Dec 2026)

- [ ] Design note (this document) reviewed
- [x] Flyway V1 schema and V2 seed, verified against local Postgres
- [ ] `@Validated` config, `.env.example`, Secrets Manager import (LocalStack demo) — config and `.env.example` done; LocalStack demo pending
- [x] Upload endpoint with all file-level checks
- [x] Rules R1–R14 with reject persistence
- [x] Unit tests green
- [x] `MessyFileIT`: 23 / 6 / 17 confirmed
- [x] Swagger UI and ProblemDetail errors
- [x] Progress report: done, in progress, risks, next steps (`PROGRESS_REPORT.md`)
