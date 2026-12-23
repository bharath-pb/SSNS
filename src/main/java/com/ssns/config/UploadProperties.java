package com.ssns.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Externalised upload limits for the shipment-notice CSV ingestion flow.
 * Bound from the {@code ssns.upload.*} properties. Validation runs at
 * startup, so an invalid value (e.g. {@code max-rows=0}) fails fast instead
 * of surfacing later as a runtime bug.
 */
@Validated
@ConfigurationProperties("ssns.upload")
public record UploadProperties(
        @NotNull DataSize maxFileSize,
        @Min(1) @Max(100_000) int maxRows,
        @NotEmpty List<String> allowedExtensions,
        @NotEmpty List<String> allowedContentTypes,
        @NotEmpty List<String> requiredColumns) {
}
