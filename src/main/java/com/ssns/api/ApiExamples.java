package com.ssns.api;

/**
 * Swagger/OpenAPI example payloads. Values mirror real responses: messages come from the rule and
 * validator templates, and data comes from the mock files in SYSTEM_DESIGN.md section 9.
 */
final class ApiExamples {

    private ApiExamples() {
    }

    static final String FILE_ID = "8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f";

    static final String CSV_FORMAT = """
            UTF-8 CSV (BOM tolerated), max 5 MB and 10,000 data rows. Header names are case-insensitive \
            and column order does not matter. Required columns: supplier_code, asn_number, po_number, po_line, \
            item_code, quantity, ship_date, expected_delivery_date, carrier. Optional: tracking_number, uom.

            Example:
            ```
            supplier_code,asn_number,po_number,po_line,item_code,quantity,uom,ship_date,expected_delivery_date,carrier,tracking_number
            SUP-002,ASN-B-001,PO-2001,1,ITM-2001,60,EA,2026-12-12,2026-12-19,DHL,TRKB001
            SUP-002,ASN-B-001,PO-2001,2,ITM-3001,10,EA,2026-12-12,2026-12-19,DHL,TRKB001
            SUP-002,ASN-B-002,PO-2002,1,ITM-1002,200,EA,2026-12-13,2026-12-20,UPS,TRKB002
            ```""";

    // ---------------------------------------------------------------- 2xx

    static final String UPLOAD_ACCEPTED = """
            {
              "fileId": "8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f",
              "fileName": "clean_sup002.csv",
              "outcome": "ACCEPTED",
              "totalRows": 3,
              "acceptedRows": 3,
              "rejectedRows": 0,
              "shipments": [
                { "asnNumber": "ASN-B-001", "lines": 2 },
                { "asnNumber": "ASN-B-002", "lines": 1 }
              ],
              "rejectsUrl": "/api/v1/shipment-notices/8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f/rejects"
            }""";

    static final String UPLOAD_PARTIALLY_ACCEPTED = """
            {
              "fileId": "8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f",
              "fileName": "messy_sup001.csv",
              "outcome": "PARTIALLY_ACCEPTED",
              "totalRows": 23,
              "acceptedRows": 6,
              "rejectedRows": 17,
              "shipments": [
                { "asnNumber": "ASN-A-001", "lines": 2 },
                { "asnNumber": "ASN-A-002", "lines": 2 },
                { "asnNumber": "ASN-A-006", "lines": 2 }
              ],
              "rejectsUrl": "/api/v1/shipment-notices/8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f/rejects"
            }""";

    static final String UPLOAD_ALL_REJECTED = """
            {
              "fileId": "8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f",
              "fileName": "bad_rows.csv",
              "outcome": "REJECTED",
              "totalRows": 2,
              "acceptedRows": 0,
              "rejectedRows": 2,
              "shipments": [],
              "rejectsUrl": "/api/v1/shipment-notices/8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f/rejects"
            }""";

    /** One entry per row-level reason code R1-R14, from messy_sup001.csv uploaded as SUP-001. */
    static final String REJECTS_PAGE = """
            {
              "fileId": "8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f",
              "page": 0,
              "size": 50,
              "totalElements": 17,
              "totalPages": 1,
              "rejects": [
                { "line": 4,  "asnNumber": "ASN-A-001", "reasonCode": "DUPLICATE_LINE",
                  "message": "ASN ASN-A-001 already has an accepted row for PO-1001 line 1 in this file.",
                  "field": "po_line", "originalValue": "1" },
                { "line": 5,  "asnNumber": "ASN-A-001", "reasonCode": "QTY_EXCEEDS_OPEN",
                  "message": "Quantity 60 exceeds open qty 50 for PO-1001 line 3.",
                  "field": "quantity", "originalValue": "60" },
                { "line": 6,  "asnNumber": "ASN-A-001", "reasonCode": "PO_NOT_FOUND",
                  "message": "Purchase order PO-9999 was not found.",
                  "field": "po_number", "originalValue": "PO-9999" },
                { "line": 7,  "asnNumber": "ASN-A-001", "reasonCode": "PO_NOT_OPEN",
                  "message": "Purchase order PO-1003 is CLOSED, not OPEN.",
                  "field": "po_number", "originalValue": "PO-1003" },
                { "line": 8,  "asnNumber": "ASN-A-001", "reasonCode": "PO_NOT_OPEN",
                  "message": "Purchase order PO-1004 is CANCELLED, not OPEN.",
                  "field": "po_number", "originalValue": "PO-1004" },
                { "line": 9,  "asnNumber": "ASN-A-001", "reasonCode": "PO_LINE_NOT_FOUND",
                  "message": "Line 4 was not found on purchase order PO-1001.",
                  "field": "po_line", "originalValue": "4" },
                { "line": 10, "asnNumber": "ASN-A-001", "reasonCode": "ITEM_NOT_ON_PO",
                  "message": "Item ITM-2002 is not on PO-1001 line 3 (expected ITM-1003).",
                  "field": "item_code", "originalValue": "ITM-2002" },
                { "line": 11, "asnNumber": "ASN-A-001", "reasonCode": "PO_SUPPLIER_MISMATCH",
                  "message": "Purchase order PO-2001 belongs to supplier SUP-002, not SUP-001.",
                  "field": "po_number", "originalValue": "PO-2001" },
                { "line": 12, "asnNumber": "ASN-A-001", "reasonCode": "REQUIRED_FIELD_MISSING",
                  "message": "Required field 'quantity' is missing.",
                  "field": "quantity", "originalValue": "" },
                { "line": 13, "asnNumber": "ASN-A-001", "reasonCode": "INVALID_FORMAT",
                  "message": "Field 'quantity' has an invalid format: 'abc'.",
                  "field": "quantity", "originalValue": "abc" },
                { "line": 14, "asnNumber": "ASN-A-001", "reasonCode": "INVALID_QUANTITY",
                  "message": "Quantity must be positive; got 0.",
                  "field": "quantity", "originalValue": "0" },
                { "line": 17, "asnNumber": "ASN-A-003", "reasonCode": "QTY_EXCEEDS_OPEN",
                  "message": "Quantity 5 exceeds open qty 2 for PO-1002 line 1.",
                  "field": "quantity", "originalValue": "5" },
                { "line": 18, "asnNumber": "ASN-A-002", "reasonCode": "HEADER_INCONSISTENT",
                  "message": "ASN ASN-A-002 header fields do not match its earlier rows in this file.",
                  "field": "asn_number", "originalValue": "ASN-A-002" },
                { "line": 19, "asnNumber": "ASN-A-004", "reasonCode": "SUPPLIER_MISMATCH",
                  "message": "Row supplier_code 'SUP-002' does not match uploading supplier 'SUP-001'.",
                  "field": "supplier_code", "originalValue": "SUP-002" },
                { "line": 20, "asnNumber": "ASN-A-005", "reasonCode": "INVALID_DATE_RANGE",
                  "message": "expected_delivery_date (2026-12-09) is before ship_date (2026-12-12).",
                  "field": "expected_delivery_date", "originalValue": "2026-12-09" },
                { "line": 21, "asnNumber": "ASN-OLD-001", "reasonCode": "ASN_ALREADY_EXISTS",
                  "message": "ASN ASN-OLD-001 already exists for this supplier.",
                  "field": "asn_number", "originalValue": "ASN-OLD-001" },
                { "line": 23, "asnNumber": "ASN-A-006", "reasonCode": "QTY_EXCEEDS_OPEN",
                  "message": "Quantity 61 exceeds open qty 60 for PO-1001 line 1.",
                  "field": "quantity", "originalValue": "61" }
              ]
            }""";

    static final String REJECTS_EMPTY_PAGE = """
            {
              "fileId": "8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f",
              "page": 0,
              "size": 50,
              "totalElements": 0,
              "totalPages": 0,
              "rejects": []
            }""";

    // ---------------------------------------------------------------- 400

    static final String FILE_EMPTY_ZERO_BYTES = """
            {
              "type": "https://ssns.example/errors/file-empty",
              "title": "File empty",
              "status": 400,
              "detail": "The uploaded file is empty.",
              "instance": "/api/v1/shipment-notices",
              "code": "FILE_EMPTY",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String FILE_EMPTY_HEADER_ONLY = """
            {
              "type": "https://ssns.example/errors/file-empty",
              "title": "File empty",
              "status": 400,
              "detail": "The file has a header but no data rows.",
              "instance": "/api/v1/shipment-notices",
              "code": "FILE_EMPTY",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String FILE_EMPTY_NO_PART = """
            {
              "type": "https://ssns.example/errors/file-empty",
              "title": "File empty",
              "status": 400,
              "detail": "The multipart field 'file' is required.",
              "instance": "/api/v1/shipment-notices",
              "code": "FILE_EMPTY",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String ENCODING_INVALID = """
            {
              "type": "https://ssns.example/errors/encoding-invalid",
              "title": "Encoding invalid",
              "status": 400,
              "detail": "The file is not valid UTF-8.",
              "instance": "/api/v1/shipment-notices",
              "code": "ENCODING_INVALID",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String CSV_MALFORMED = """
            {
              "type": "https://ssns.example/errors/csv-malformed",
              "title": "CSV malformed",
              "status": 400,
              "detail": "The file is not well-formed CSV.",
              "instance": "/api/v1/shipment-notices",
              "code": "CSV_MALFORMED",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String MISSING_REQUIRED_COLUMNS = """
            {
              "type": "https://ssns.example/errors/missing-required-columns",
              "title": "Missing required columns",
              "status": 400,
              "detail": "Missing required columns: po_line, quantity.",
              "instance": "/api/v1/shipment-notices",
              "code": "MISSING_REQUIRED_COLUMNS",
              "traceId": "4bf92f3577b34da6",
              "missingColumns": ["po_line", "quantity"]
            }""";

    static final String TOO_MANY_ROWS = """
            {
              "type": "https://ssns.example/errors/too-many-rows",
              "title": "Too many rows",
              "status": 400,
              "detail": "File has 10001 data rows; the limit is 10000.",
              "instance": "/api/v1/shipment-notices",
              "code": "TOO_MANY_ROWS",
              "traceId": "4bf92f3577b34da6",
              "maxRows": 10000
            }""";

    /** Raised by Spring itself, so it uses the default problem type and has no code/traceId. */
    static final String INVALID_FILE_ID = """
            {
              "type": "about:blank",
              "title": "Bad Request",
              "status": 400,
              "detail": "Failed to convert 'fileId' with value: 'not-a-uuid'",
              "instance": "/api/v1/shipment-notices/not-a-uuid"
            }""";

    static final String INVALID_PAGE_PARAM = """
            {
              "type": "about:blank",
              "title": "Bad Request",
              "status": 400,
              "detail": "Failed to convert 'page' with value: 'abc'",
              "instance": "/api/v1/shipment-notices/8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f/rejects"
            }""";

    // ---------------------------------------------------------------- 401 / 403

    /** Same body for a missing, unknown, revoked or expired key, so keys cannot be probed. */
    static final String API_KEY_INVALID = """
            {
              "type": "https://ssns.example/errors/api-key-invalid",
              "title": "API key invalid",
              "status": 401,
              "detail": "A valid X-API-Key header is required.",
              "instance": "/api/v1/shipment-notices",
              "code": "API_KEY_INVALID",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String SUPPLIER_INACTIVE = """
            {
              "type": "https://ssns.example/errors/supplier-inactive",
              "title": "Supplier inactive",
              "status": 403,
              "detail": "Supplier SUP-003 is inactive.",
              "instance": "/api/v1/shipment-notices",
              "code": "SUPPLIER_INACTIVE",
              "traceId": "4bf92f3577b34da6"
            }""";

    // ---------------------------------------------------------------- 404 / 409 / 413 / 415

    static final String FILE_NOT_FOUND = """
            {
              "type": "https://ssns.example/errors/file-not-found",
              "title": "File not found",
              "status": 404,
              "detail": "No processed file 8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f for supplier SUP-001.",
              "instance": "/api/v1/shipment-notices/8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f",
              "code": "FILE_NOT_FOUND",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String DUPLICATE_FILE = """
            {
              "type": "https://ssns.example/errors/duplicate-file",
              "title": "Duplicate file",
              "status": 409,
              "detail": "This file was already processed for supplier SUP-001.",
              "instance": "/api/v1/shipment-notices",
              "code": "DUPLICATE_FILE",
              "traceId": "4bf92f3577b34da6",
              "existingFileId": "8f1c2c3e-4b5a-4d6e-9f70-1a2b3c4d5e6f"
            }""";

    static final String FILE_TOO_LARGE = """
            {
              "type": "https://ssns.example/errors/file-too-large",
              "title": "File too large",
              "status": 413,
              "detail": "File is 5767168 bytes; the limit is 5242880 bytes.",
              "instance": "/api/v1/shipment-notices",
              "code": "FILE_TOO_LARGE",
              "traceId": "4bf92f3577b34da6",
              "maxBytes": 5242880
            }""";

    static final String REQUEST_TOO_LARGE = """
            {
              "type": "https://ssns.example/errors/file-too-large",
              "title": "File too large",
              "status": 413,
              "detail": "The upload exceeds the maximum request size.",
              "instance": "/api/v1/shipment-notices",
              "code": "FILE_TOO_LARGE",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String FILE_TYPE_INVALID = """
            {
              "type": "https://ssns.example/errors/file-type-invalid",
              "title": "File type invalid",
              "status": 415,
              "detail": "Expected a .csv file with content type text/csv, application/vnd.ms-excel, application/octet-stream; got 'notice.txt' (text/plain).",
              "instance": "/api/v1/shipment-notices",
              "code": "FILE_TYPE_INVALID",
              "traceId": "4bf92f3577b34da6"
            }""";

    // ---------------------------------------------------------------- admin / onboarding

    static final String ADMIN_SUPPLIER_CREATED = """
            {
              "supplierCode": "SUP-010",
              "name": "Northwind Traders",
              "active": true,
              "createdAt": "2026-12-01T09:15:02.418Z"
            }""";

    static final String ADMIN_SUPPLIER_LIST = """
            [
              {"supplierCode": "SUP-001", "name": "Acme Components Ltd", "active": true, "createdAt": "2026-11-20T08:00:00Z"},
              {"supplierCode": "SUP-003", "name": "Dormant Supplies Co", "active": false, "createdAt": "2026-11-20T08:00:00Z"},
              {"supplierCode": "SUP-010", "name": "Northwind Traders", "active": true, "createdAt": "2026-12-01T09:15:02.418Z"}
            ]""";

    static final String ADMIN_SUPPLIER_DEACTIVATED = """
            {
              "supplierCode": "SUP-010",
              "name": "Northwind Traders",
              "active": false,
              "createdAt": "2026-12-01T09:15:02.418Z"
            }""";

    static final String ADMIN_API_KEY_ISSUED = """
            {
              "apiKey": "ssns_Q2hhbmdlTWVQbGVhc2VUaGlzSXNBbkV4YW1wbGVLZXk",
              "id": 7,
              "keyPrefix": "ssns_Q2hhbmd",
              "supplierCode": "SUP-010",
              "createdAt": "2026-12-01T09:16:40.102Z",
              "expiresAt": "2027-12-31T23:59:59Z"
            }""";

    static final String ADMIN_API_KEY_LIST = """
            [
              {"id": 7, "keyPrefix": "ssns_Q2hhbmd", "active": true, "createdAt": "2026-12-01T09:16:40.102Z",
               "expiresAt": "2027-12-31T23:59:59Z", "lastUsedAt": "2026-12-02T10:00:12.551Z", "revokedAt": null}
            ]""";

    static final String ADMIN_API_KEY_REVOKED = """
            {
              "id": 7,
              "keyPrefix": "ssns_Q2hhbmd",
              "active": false,
              "createdAt": "2026-12-01T09:16:40.102Z",
              "expiresAt": "2027-12-31T23:59:59Z",
              "lastUsedAt": "2026-12-02T10:00:12.551Z",
              "revokedAt": "2026-12-05T14:30:00.000Z"
            }""";

    static final String ADMIN_UNAUTHORIZED = """
            {
              "type": "https://ssns.example/errors/admin-unauthorized",
              "title": "Admin key invalid",
              "status": 401,
              "detail": "A valid X-Admin-Key header is required.",
              "instance": "/api/v1/admin/suppliers",
              "code": "ADMIN_UNAUTHORIZED",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String REQUEST_INVALID = """
            {
              "type": "https://ssns.example/errors/request-invalid",
              "title": "Request invalid",
              "status": 400,
              "detail": "The request body is invalid.",
              "instance": "/api/v1/admin/suppliers",
              "code": "REQUEST_INVALID",
              "traceId": "4bf92f3577b34da6",
              "errors": [
                {"field": "supplierCode", "message": "must be 2-20 chars of A-Z, 0-9 or '-'"}
              ]
            }""";

    static final String SUPPLIER_ALREADY_EXISTS = """
            {
              "type": "https://ssns.example/errors/supplier-already-exists",
              "title": "Supplier already exists",
              "status": 409,
              "detail": "Supplier SUP-001 is already registered.",
              "instance": "/api/v1/admin/suppliers",
              "code": "SUPPLIER_ALREADY_EXISTS",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String SUPPLIER_NOT_FOUND = """
            {
              "type": "https://ssns.example/errors/supplier-not-found",
              "title": "Supplier not found",
              "status": 404,
              "detail": "Supplier SUP-404 is not registered.",
              "instance": "/api/v1/admin/suppliers/SUP-404",
              "code": "SUPPLIER_NOT_FOUND",
              "traceId": "4bf92f3577b34da6"
            }""";

    static final String API_KEY_NOT_FOUND = """
            {
              "type": "https://ssns.example/errors/api-key-not-found",
              "title": "API key not found",
              "status": 404,
              "detail": "API key 99 not found for supplier SUP-010.",
              "instance": "/api/v1/admin/suppliers/SUP-010/api-keys/99",
              "code": "API_KEY_NOT_FOUND",
              "traceId": "4bf92f3577b34da6"
            }""";
}
