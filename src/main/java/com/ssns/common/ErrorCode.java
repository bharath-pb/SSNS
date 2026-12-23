package com.ssns.common;

import org.springframework.http.HttpStatus;

import java.util.Locale;

/**
 * File-level error codes (SYSTEM_DESIGN.md section 6.2). These reject the whole request.
 * The auth and onboarding codes (API_KEY_INVALID, ADMIN_UNAUTHORIZED, SUPPLIER_*) come from review comments.
 */
public enum ErrorCode {
    API_KEY_INVALID(HttpStatus.UNAUTHORIZED, "API key invalid"),
    SUPPLIER_INACTIVE(HttpStatus.FORBIDDEN, "Supplier inactive"),
    ADMIN_UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Admin key invalid"),
    SUPPLIER_NOT_FOUND(HttpStatus.NOT_FOUND, "Supplier not found"),
    SUPPLIER_ALREADY_EXISTS(HttpStatus.CONFLICT, "Supplier already exists"),
    API_KEY_NOT_FOUND(HttpStatus.NOT_FOUND, "API key not found"),
    REQUEST_INVALID(HttpStatus.BAD_REQUEST, "Request invalid"),
    FILE_EMPTY(HttpStatus.BAD_REQUEST, "File empty"),
    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "File too large"),
    FILE_TYPE_INVALID(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "File type invalid"),
    ENCODING_INVALID(HttpStatus.BAD_REQUEST, "Encoding invalid"),
    CSV_MALFORMED(HttpStatus.BAD_REQUEST, "CSV malformed"),
    MISSING_REQUIRED_COLUMNS(HttpStatus.BAD_REQUEST, "Missing required columns"),
    TOO_MANY_ROWS(HttpStatus.BAD_REQUEST, "Too many rows"),
    DUPLICATE_FILE(HttpStatus.CONFLICT, "Duplicate file"),
    FILE_NOT_FOUND(HttpStatus.NOT_FOUND, "File not found");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    /** e.g. {@code DUPLICATE_FILE} becomes {@code duplicate-file}. */
    public String slug() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
