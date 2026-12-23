package com.ssns.api;

import com.ssns.common.ErrorCode;
import com.ssns.common.SsnsException;
import com.ssns.config.OpenApiConfig;
import com.ssns.domain.Supplier;
import com.ssns.ingestion.FileValidator;
import com.ssns.ingestion.IngestionResult;
import com.ssns.ingestion.ShipmentIngestionService;
import com.ssns.ingestion.ShipmentNoticeQueryService;
import com.ssns.ingestion.SupplierResolver;
import com.ssns.ingestion.ValidatedFile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ProblemDetail;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shipment-notices")
@Tag(name = "Shipment notices", description = "Upload supplier ASN CSV files and inspect the results")
@SecurityRequirement(name = OpenApiConfig.SUPPLIER_API_KEY_SCHEME)
public class ShipmentNoticeController {

    private static final Logger log = LoggerFactory.getLogger(ShipmentNoticeController.class);
    static final int MAX_PAGE_SIZE = 500;

    private final SupplierResolver supplierResolver;
    private final FileValidator fileValidator;
    private final ShipmentIngestionService ingestionService;
    private final ShipmentNoticeQueryService queryService;

    public ShipmentNoticeController(SupplierResolver supplierResolver, FileValidator fileValidator,
                                     ShipmentIngestionService ingestionService,
                                     ShipmentNoticeQueryService queryService) {
        this.supplierResolver = supplierResolver;
        this.fileValidator = fileValidator;
        this.ingestionService = ingestionService;
        this.queryService = queryService;
    }

    @Operation(summary = "Upload a shipment-notice CSV",
            description = "Valid rows are accepted and invalid rows are rejected with one reason each. "
                    + "File-level problems return an RFC 7807 error and persist nothing.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "File processed; see outcome and row counts",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ShipmentNoticeResponse.class),
                                    examples = {
                                            @ExampleObject(name = "All rows accepted", value = ApiExamples.UPLOAD_ACCEPTED),
                                            @ExampleObject(name = "Some rows rejected", value = ApiExamples.UPLOAD_PARTIALLY_ACCEPTED),
                                            @ExampleObject(name = "All rows rejected", value = ApiExamples.UPLOAD_ALL_REJECTED)})),
                    @ApiResponse(responseCode = "400", description = "File-level validation failed",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = {
                                            @ExampleObject(name = "FILE_EMPTY (0 bytes)", value = ApiExamples.FILE_EMPTY_ZERO_BYTES),
                                            @ExampleObject(name = "FILE_EMPTY (header only)", value = ApiExamples.FILE_EMPTY_HEADER_ONLY),
                                            @ExampleObject(name = "FILE_EMPTY (no file part)", value = ApiExamples.FILE_EMPTY_NO_PART),
                                            @ExampleObject(name = "ENCODING_INVALID", value = ApiExamples.ENCODING_INVALID),
                                            @ExampleObject(name = "CSV_MALFORMED", value = ApiExamples.CSV_MALFORMED),
                                            @ExampleObject(name = "MISSING_REQUIRED_COLUMNS", value = ApiExamples.MISSING_REQUIRED_COLUMNS),
                                            @ExampleObject(name = "TOO_MANY_ROWS", value = ApiExamples.TOO_MANY_ROWS)})),
                    @ApiResponse(responseCode = "401", description = "X-API-Key missing, unknown, revoked or expired",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "API_KEY_INVALID", value = ApiExamples.API_KEY_INVALID))),
                    @ApiResponse(responseCode = "403", description = "Supplier is inactive",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "SUPPLIER_INACTIVE", value = ApiExamples.SUPPLIER_INACTIVE))),
                    @ApiResponse(responseCode = "409", description = "Same file content already processed for this supplier",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "DUPLICATE_FILE", value = ApiExamples.DUPLICATE_FILE))),
                    @ApiResponse(responseCode = "413", description = "File exceeds the size limit",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = {
                                            @ExampleObject(name = "FILE_TOO_LARGE (app limit, 5 MB)", value = ApiExamples.FILE_TOO_LARGE),
                                            @ExampleObject(name = "FILE_TOO_LARGE (request cap, 6 MB)", value = ApiExamples.REQUEST_TOO_LARGE)})),
                    @ApiResponse(responseCode = "415", description = "Wrong file extension or content type",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "FILE_TYPE_INVALID", value = ApiExamples.FILE_TYPE_INVALID)))
            })
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ShipmentNoticeResponse> upload(
            @Parameter(hidden = true)
            @RequestHeader(name = SupplierResolver.API_KEY_HEADER, required = false) String apiKey,
            @Parameter(description = ApiExamples.CSV_FORMAT)
            @RequestPart("file") MultipartFile file) throws IOException {

        Supplier supplier = supplierResolver.resolveActive(apiKey);
        MDC.put("supplierCode", supplier.getSupplierCode());
        ValidatedFile validated = fileValidator.validate(file.getOriginalFilename(), file.getContentType(), file.getBytes());
        IngestionResult result;
        try {
            result = ingestionService.ingest(supplier, validated);
        } catch (DataIntegrityViolationException e) {
            throw duplicateIfConcurrentUpload(supplier, validated, e);
        }
        ShipmentNoticeResponse response = ShipmentNoticeResponse.from(result);
        MDC.put("fileId", response.fileId().toString());
        log.info("Ingested file: outcome={} totalRows={} acceptedRows={} rejectedRows={}",
                response.outcome(), response.totalRows(), response.acceptedRows(), response.rejectedRows());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Get the summary of a processed file",
            responses = {
                    @ApiResponse(responseCode = "200", description = "File summary",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ShipmentNoticeResponse.class),
                                    examples = {
                                            @ExampleObject(name = "Some rows rejected", value = ApiExamples.UPLOAD_PARTIALLY_ACCEPTED),
                                            @ExampleObject(name = "All rows accepted", value = ApiExamples.UPLOAD_ACCEPTED)})),
                    @ApiResponse(responseCode = "400", description = "fileId is not a valid UUID",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "fileId is not a UUID", value = ApiExamples.INVALID_FILE_ID))),
                    @ApiResponse(responseCode = "401", description = "X-API-Key missing, unknown, revoked or expired",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "API_KEY_INVALID", value = ApiExamples.API_KEY_INVALID))),
                    @ApiResponse(responseCode = "403", description = "Supplier is inactive",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "SUPPLIER_INACTIVE", value = ApiExamples.SUPPLIER_INACTIVE))),
                    @ApiResponse(responseCode = "404", description = "File not found or owned by another supplier",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "FILE_NOT_FOUND", value = ApiExamples.FILE_NOT_FOUND)))
            })
    @GetMapping("/{fileId}")
    public ShipmentNoticeResponse summary(
            @Parameter(hidden = true)
            @RequestHeader(name = SupplierResolver.API_KEY_HEADER, required = false) String apiKey,
            @Parameter(description = "fileId returned by the upload", example = ApiExamples.FILE_ID)
            @PathVariable UUID fileId) {
        Supplier supplier = supplierResolver.resolveActive(apiKey);
        return ShipmentNoticeResponse.from(queryService.getSummary(supplier, fileId));
    }

    @Operation(summary = "List the rejected rows of a processed file, ordered by line number",
            description = "Each rejected row carries exactly one reason code (the first failing rule, R1-R14).",
            responses = {
                    @ApiResponse(responseCode = "200", description = "One page of rejected rows",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = RejectPageResponse.class),
                                    examples = {
                                            @ExampleObject(name = "Every reason code (messy_sup001.csv)", value = ApiExamples.REJECTS_PAGE),
                                            @ExampleObject(name = "No rejects", value = ApiExamples.REJECTS_EMPTY_PAGE)})),
                    @ApiResponse(responseCode = "400", description = "Invalid fileId or paging parameter",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = {
                                            @ExampleObject(name = "fileId is not a UUID", value = ApiExamples.INVALID_FILE_ID),
                                            @ExampleObject(name = "page is not a number", value = ApiExamples.INVALID_PAGE_PARAM)})),
                    @ApiResponse(responseCode = "401", description = "X-API-Key missing, unknown, revoked or expired",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "API_KEY_INVALID", value = ApiExamples.API_KEY_INVALID))),
                    @ApiResponse(responseCode = "403", description = "Supplier is inactive",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "SUPPLIER_INACTIVE", value = ApiExamples.SUPPLIER_INACTIVE))),
                    @ApiResponse(responseCode = "404", description = "File not found or owned by another supplier",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "FILE_NOT_FOUND", value = ApiExamples.FILE_NOT_FOUND)))
            })
    @GetMapping("/{fileId}/rejects")
    public RejectPageResponse rejects(
            @Parameter(hidden = true)
            @RequestHeader(name = SupplierResolver.API_KEY_HEADER, required = false) String apiKey,
            @Parameter(description = "fileId returned by the upload", example = ApiExamples.FILE_ID)
            @PathVariable UUID fileId,
            @Parameter(description = "Zero-based page; negative values are treated as 0", example = "0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size, clamped to 1.." + MAX_PAGE_SIZE, example = "50")
            @RequestParam(defaultValue = "50") int size) {
        Supplier supplier = supplierResolver.resolveActive(apiKey);
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return RejectPageResponse.from(fileId, queryService.getRejects(supplier, fileId, safePage, safeSize));
    }

    /**
     * Two identical uploads racing past the pre-check: the loser hits uq_file_hash on insert and
     * its transaction rolls back. Report it as the same 409 the pre-check would have returned.
     */
    private RuntimeException duplicateIfConcurrentUpload(Supplier supplier, ValidatedFile file,
                                                         DataIntegrityViolationException e) {
        return queryService.findBySupplierAndHash(supplier, file.contentSha256())
                .<RuntimeException>map(existing -> new SsnsException(ErrorCode.DUPLICATE_FILE,
                        "This file was already processed for supplier " + supplier.getSupplierCode() + ".",
                        Map.of("existingFileId", existing.getPublicId())))
                .orElse(e);
    }
}
