package com.ssns.common;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A file-level failure. Rendered as an RFC 7807 ProblemDetail by the API layer. */
public class SsnsException extends RuntimeException {

    private final ErrorCode code;
    private final Map<String, Object> properties;

    public SsnsException(ErrorCode code, String detail) {
        this(code, detail, Map.of());
    }

    public SsnsException(ErrorCode code, String detail, Map<String, Object> properties) {
        super(detail);
        this.code = code;
        this.properties = Collections.unmodifiableMap(new LinkedHashMap<>(properties));
    }

    public ErrorCode getCode() {
        return code;
    }

    /** Extra ProblemDetail members, e.g. {@code missingColumns} or {@code existingFileId}. */
    public Map<String, Object> getProperties() {
        return properties;
    }
}
