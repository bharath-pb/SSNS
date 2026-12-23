package com.ssns.ingestion;

/** A file that passed every file-level check and is ready for row validation. */
public record ValidatedFile(
        String originalName,
        String contentType,
        long sizeBytes,
        String contentSha256,
        ParsedCsv csv) {
}
