package com.ssns.ingestion;

import com.ssns.common.ErrorCode;
import com.ssns.common.Hashing;
import com.ssns.common.SsnsException;
import com.ssns.config.UploadProperties;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * File-level checks (SYSTEM_DESIGN.md section 6.2), in this order:
 * empty, size, type, UTF-8, well-formed CSV, required columns, row count.
 * Any failure throws {@link SsnsException} and nothing is persisted.
 */
@Component
public class FileValidator {

    private static final String DEFAULT_CONTENT_TYPE = MediaType.APPLICATION_OCTET_STREAM_VALUE;

    private final UploadProperties props;
    private final CsvParser csvParser;

    public FileValidator(UploadProperties props, CsvParser csvParser) {
        this.props = props;
        this.csvParser = csvParser;
    }

    public ValidatedFile validate(String originalName, String contentType, byte[] content) {
        if (content.length == 0) {
            throw new SsnsException(ErrorCode.FILE_EMPTY, "The uploaded file is empty.");
        }
        long maxBytes = props.maxFileSize().toBytes();
        if (content.length > maxBytes) {
            throw new SsnsException(ErrorCode.FILE_TOO_LARGE,
                    "File is " + content.length + " bytes; the limit is " + maxBytes + " bytes.",
                    Map.of("maxBytes", maxBytes));
        }
        checkType(originalName, contentType);

        String text = decodeUtf8(content);
        ParsedCsv csv;
        try {
            csv = csvParser.parse(text);
        } catch (CsvParser.MalformedCsvException e) {
            throw new SsnsException(ErrorCode.CSV_MALFORMED, "The file is not well-formed CSV.");
        }
        if (csv.headers().isEmpty()) {
            throw new SsnsException(ErrorCode.FILE_EMPTY, "The file has no header row.");
        }

        List<String> missing = props.requiredColumns().stream()
                .map(c -> c.toLowerCase(Locale.ROOT))
                .filter(c -> !csv.headers().contains(c))
                .toList();
        if (!missing.isEmpty()) {
            throw new SsnsException(ErrorCode.MISSING_REQUIRED_COLUMNS,
                    "Missing required columns: " + String.join(", ", missing) + ".",
                    Map.of("missingColumns", missing));
        }

        if (csv.rows().isEmpty()) {
            throw new SsnsException(ErrorCode.FILE_EMPTY, "The file has a header but no data rows.");
        }
        if (csv.rows().size() > props.maxRows()) {
            throw new SsnsException(ErrorCode.TOO_MANY_ROWS,
                    "File has " + csv.rows().size() + " data rows; the limit is " + props.maxRows() + ".",
                    Map.of("maxRows", props.maxRows()));
        }

        return new ValidatedFile(originalName, contentType, content.length, Hashing.sha256Hex(content), csv);
    }

    private void checkType(String originalName, String contentType) {
        String extension = StringUtils.getFilenameExtension(originalName);
        boolean extensionOk = extension != null && props.allowedExtensions().stream()
                .anyMatch(e -> e.equalsIgnoreCase(extension));

        String mediaType = baseMediaType(contentType);
        boolean contentTypeOk = props.allowedContentTypes().stream()
                .anyMatch(t -> t.equalsIgnoreCase(mediaType));

        if (!extensionOk || !contentTypeOk) {
            throw new SsnsException(ErrorCode.FILE_TYPE_INVALID,
                    "Expected a ." + String.join("/.", props.allowedExtensions()) + " file with content type "
                            + String.join(", ", props.allowedContentTypes()) + "; got '" + originalName
                            + "' (" + mediaType + ").");
        }
    }

    /** Strips parameters such as {@code ;charset=UTF-8}; a missing type is treated as octet-stream. */
    private static String baseMediaType(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return DEFAULT_CONTENT_TYPE;
        }
        int semicolon = contentType.indexOf(';');
        return (semicolon >= 0 ? contentType.substring(0, semicolon) : contentType).trim();
    }

    private static String decodeUtf8(byte[] content) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content))
                    .toString();
        } catch (CharacterCodingException e) {
            throw new SsnsException(ErrorCode.ENCODING_INVALID, "The file is not valid UTF-8.");
        }
    }
}
