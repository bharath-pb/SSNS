package com.ssns.api;

import com.ssns.api.AdminDtos.ApiKeyResponse;
import com.ssns.api.AdminDtos.CreateSupplierRequest;
import com.ssns.api.AdminDtos.IssueApiKeyRequest;
import com.ssns.api.AdminDtos.IssuedApiKeyResponse;
import com.ssns.api.AdminDtos.SupplierResponse;
import com.ssns.api.AdminDtos.UpdateSupplierRequest;
import com.ssns.config.OpenApiConfig;
import com.ssns.onboarding.SupplierOnboardingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Supplier onboarding (review comment 2). Every call requires X-Admin-Key (checked by AdminAuthenticator before binding/validation). */
@RestController
@RequestMapping("/api/v1/admin/suppliers")
@Tag(name = "Admin - supplier onboarding",
        description = "Register suppliers, activate/deactivate them, and issue or revoke their API keys")
@SecurityRequirement(name = OpenApiConfig.ADMIN_API_KEY_SCHEME)
@ApiResponse(responseCode = "401", description = "X-Admin-Key missing or wrong",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                schema = @Schema(implementation = ProblemDetail.class),
                examples = @ExampleObject(name = "ADMIN_UNAUTHORIZED", value = ApiExamples.ADMIN_UNAUTHORIZED)))
public class AdminSupplierController {

    private static final String SUPPLIER_CODE_DOC = "Supplier code";
    private final SupplierOnboardingService onboarding;

    public AdminSupplierController(SupplierOnboardingService onboarding) {
        this.onboarding = onboarding;
    }

    @Operation(summary = "Onboard (register) a supplier",
            description = "Creates an active supplier. Then call POST /{supplierCode}/api-keys to issue its first key.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Supplier created",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = SupplierResponse.class),
                                    examples = @ExampleObject(name = "Created", value = ApiExamples.ADMIN_SUPPLIER_CREATED))),
                    @ApiResponse(responseCode = "400", description = "Invalid request body",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "REQUEST_INVALID", value = ApiExamples.REQUEST_INVALID))),
                    @ApiResponse(responseCode = "409", description = "Supplier code already registered",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "SUPPLIER_ALREADY_EXISTS", value = ApiExamples.SUPPLIER_ALREADY_EXISTS)))
            })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SupplierResponse create(
            @Valid @RequestBody CreateSupplierRequest request) {
        return SupplierResponse.of(onboarding.register(request.supplierCode(), request.name()));
    }

    @Operation(summary = "List suppliers",
            responses = @ApiResponse(responseCode = "200", description = "All suppliers, ordered by code",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            array = @ArraySchema(schema = @Schema(implementation = SupplierResponse.class)),
                            examples = @ExampleObject(name = "Suppliers", value = ApiExamples.ADMIN_SUPPLIER_LIST))))
    @GetMapping
    public List<SupplierResponse> list() {
        return onboarding.list().stream().map(SupplierResponse::of).toList();
    }

    @Operation(summary = "Get one supplier",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Supplier",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = SupplierResponse.class),
                                    examples = @ExampleObject(name = "Supplier", value = ApiExamples.ADMIN_SUPPLIER_CREATED))),
                    @ApiResponse(responseCode = "404", description = "Supplier not registered",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "SUPPLIER_NOT_FOUND", value = ApiExamples.SUPPLIER_NOT_FOUND)))
            })
    @GetMapping("/{supplierCode}")
    public SupplierResponse get(
            @Parameter(description = SUPPLIER_CODE_DOC, example = "SUP-010") @PathVariable String supplierCode) {
        return SupplierResponse.of(onboarding.get(supplierCode));
    }

    @Operation(summary = "Activate or deactivate a supplier",
            description = "A deactivated supplier keeps its data and keys, but every supplier call returns 403 SUPPLIER_INACTIVE.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Updated supplier",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = SupplierResponse.class),
                                    examples = @ExampleObject(name = "Deactivated", value = ApiExamples.ADMIN_SUPPLIER_DEACTIVATED))),
                    @ApiResponse(responseCode = "400", description = "Invalid request body",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "REQUEST_INVALID", value = ApiExamples.REQUEST_INVALID))),
                    @ApiResponse(responseCode = "404", description = "Supplier not registered",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "SUPPLIER_NOT_FOUND", value = ApiExamples.SUPPLIER_NOT_FOUND)))
            })
    @PatchMapping(path = "/{supplierCode}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public SupplierResponse update(
            @Parameter(description = SUPPLIER_CODE_DOC, example = "SUP-010") @PathVariable String supplierCode,
            @Valid @RequestBody UpdateSupplierRequest request) {
        return SupplierResponse.of(onboarding.setActive(supplierCode, request.active()));
    }

    @Operation(summary = "Issue an API key for a supplier",
            description = "Returns the plain key ONCE; only its SHA-256 hash is stored. A supplier may hold several "
                    + "active keys, so rotate by issuing a new key, switching the client, then revoking the old one.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Key issued",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = IssuedApiKeyResponse.class),
                                    examples = @ExampleObject(name = "Issued", value = ApiExamples.ADMIN_API_KEY_ISSUED))),
                    @ApiResponse(responseCode = "400", description = "Invalid request body (e.g. expiresAt in the past)",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "REQUEST_INVALID", value = ApiExamples.REQUEST_INVALID))),
                    @ApiResponse(responseCode = "404", description = "Supplier not registered",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "SUPPLIER_NOT_FOUND", value = ApiExamples.SUPPLIER_NOT_FOUND)))
            })
    @PostMapping("/{supplierCode}/api-keys")
    @ResponseStatus(HttpStatus.CREATED)
    public IssuedApiKeyResponse issueKey(
            @Parameter(description = SUPPLIER_CODE_DOC, example = "SUP-010") @PathVariable String supplierCode,
            @Valid @RequestBody(required = false) IssueApiKeyRequest request) {
        return IssuedApiKeyResponse.of(supplierCode,
                onboarding.issueKey(supplierCode, request == null ? null : request.expiresAt()));
    }

    @Operation(summary = "List a supplier's API keys (metadata only, never the key)",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Keys, oldest first",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    array = @ArraySchema(schema = @Schema(implementation = ApiKeyResponse.class)),
                                    examples = @ExampleObject(name = "Keys", value = ApiExamples.ADMIN_API_KEY_LIST))),
                    @ApiResponse(responseCode = "404", description = "Supplier not registered",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = @ExampleObject(name = "SUPPLIER_NOT_FOUND", value = ApiExamples.SUPPLIER_NOT_FOUND)))
            })
    @GetMapping("/{supplierCode}/api-keys")
    public List<ApiKeyResponse> listKeys(
            @Parameter(description = SUPPLIER_CODE_DOC, example = "SUP-010") @PathVariable String supplierCode) {
        return onboarding.listKeys(supplierCode).stream().map(ApiKeyResponse::of).toList();
    }

    @Operation(summary = "Revoke an API key",
            description = "Takes effect immediately: the next call with this key gets 401 API_KEY_INVALID. Idempotent.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Revoked key",
                            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                                    schema = @Schema(implementation = ApiKeyResponse.class),
                                    examples = @ExampleObject(name = "Revoked", value = ApiExamples.ADMIN_API_KEY_REVOKED))),
                    @ApiResponse(responseCode = "404", description = "Supplier or key not found",
                            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                                    schema = @Schema(implementation = ProblemDetail.class),
                                    examples = {
                                            @ExampleObject(name = "SUPPLIER_NOT_FOUND", value = ApiExamples.SUPPLIER_NOT_FOUND),
                                            @ExampleObject(name = "API_KEY_NOT_FOUND", value = ApiExamples.API_KEY_NOT_FOUND)}))
            })
    @DeleteMapping("/{supplierCode}/api-keys/{keyId}")
    public ApiKeyResponse revokeKey(
            @Parameter(description = SUPPLIER_CODE_DOC, example = "SUP-010") @PathVariable String supplierCode,
            @Parameter(description = "Key id from the issue/list response", example = "7") @PathVariable long keyId) {
        return ApiKeyResponse.of(onboarding.revokeKey(supplierCode, keyId));
    }
}
