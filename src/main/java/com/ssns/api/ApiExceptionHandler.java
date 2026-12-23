package com.ssns.api;

import com.ssns.common.ErrorCode;
import com.ssns.common.SsnsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.util.List;
import java.util.Map;

/** Renders every error as RFC 7807 {@code application/problem+json} (SYSTEM_DESIGN.md section 10). */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private static final String TYPE_BASE = "https://ssns.example/errors/";

    @ExceptionHandler(SsnsException.class)
    public ResponseEntity<ProblemDetail> handleSsns(SsnsException ex) {
        log.info("Request rejected: code={} detail={}", ex.getCode(), ex.getMessage());
        return toResponse(ex.getCode(), ex.getMessage(), ex.getProperties());
    }

    /** Spring's hard multipart cap (spring.servlet.multipart.max-file-size) sits above the app limit. */
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return toObjectResponse(ErrorCode.FILE_TOO_LARGE, "The upload exceeds the maximum request size.");
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestPart(
            MissingServletRequestPartException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return toObjectResponse(ErrorCode.FILE_EMPTY, "The multipart field '" + ex.getRequestPartName() + "' is required.");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> Map.of("field", fe.getField(),
                        "message", fe.getDefaultMessage() == null ? "is invalid" : fe.getDefaultMessage()))
                .toList();
        return ResponseEntity.status(ErrorCode.REQUEST_INVALID.status()).body(
                problem(ErrorCode.REQUEST_INVALID, "The request body is invalid.", Map.of("errors", errors)));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return toObjectResponse(ErrorCode.REQUEST_INVALID, "The request body is missing or is not valid JSON.");
    }

    private ResponseEntity<Object> toObjectResponse(ErrorCode code, String detail) {
        return ResponseEntity.status(code.status()).body(problem(code, detail, Map.of()));
    }

    private static ResponseEntity<ProblemDetail> toResponse(ErrorCode code, String detail,
                                                           @Nullable Map<String, Object> properties) {
        return ResponseEntity.status(code.status()).body(problem(code, detail, properties));
    }

    private static ProblemDetail problem(ErrorCode code, String detail, @Nullable Map<String, Object> properties) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(code.status(), detail);
        pd.setType(URI.create(TYPE_BASE + code.slug()));
        pd.setTitle(code.title());
        pd.setProperty("code", code.name());
        String traceId = MDC.get(com.ssns.config.TraceIdFilter.MDC_KEY);
        if (traceId != null) {
            pd.setProperty("traceId", traceId);
        }
        if (properties != null) {
            properties.forEach(pd::setProperty);
        }
        return pd;
    }
}
