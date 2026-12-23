package com.ssns.ingestion;

import com.ssns.common.ErrorCode;
import com.ssns.common.SsnsException;
import com.ssns.config.UploadProperties;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileValidatorTest {

    private static final String HEADER =
            "supplier_code,asn_number,po_number,po_line,item_code,quantity,ship_date,expected_delivery_date,carrier\n";
    private static final String ROW =
            "SUP-001,ASN-1,PO-1001,1,ITM-1001,10,2026-12-10,2026-12-15,DHL\n";

    private final UploadProperties props = new UploadProperties(
            DataSize.ofKilobytes(1),
            3,
            List.of("csv"),
            List.of("text/csv", "application/vnd.ms-excel", "application/octet-stream"),
            List.of("supplier_code", "asn_number", "po_number", "po_line", "item_code", "quantity",
                    "ship_date", "expected_delivery_date", "carrier"));

    private final FileValidator validator = new FileValidator(props, new CsvParser());

    @Test
    void acceptsCleanFile() {
        ValidatedFile file = validate("a.csv", "text/csv", HEADER + ROW);

        assertThat(file.csv().rows()).hasSize(1);
        assertThat(file.contentSha256()).matches("[0-9a-f]{64}");
        assertThat(file.sizeBytes()).isEqualTo((HEADER + ROW).length());
    }

    @Test
    void acceptsBomAndContentTypeParameters() {
        ValidatedFile file = validate("A.CSV", "text/csv; charset=UTF-8", "\uFEFF" + HEADER + ROW);

        assertThat(file.csv().rows()).hasSize(1);
    }

    @Test
    void zeroBytesIsEmpty() {
        assertCode(() -> validator.validate("a.csv", "text/csv", new byte[0]), ErrorCode.FILE_EMPTY);
    }

    @Test
    void headerOnlyIsEmpty() {
        assertCode(() -> validate("a.csv", "text/csv", HEADER), ErrorCode.FILE_EMPTY);
    }

    @Test
    void overSizeLimitIsTooLarge() {
        byte[] big = new byte[(int) DataSize.ofKilobytes(1).toBytes() + 1];
        assertCode(() -> validator.validate("a.csv", "text/csv", big), ErrorCode.FILE_TOO_LARGE);
    }

    @Test
    void sizeExactlyAtLimitIsAllowed() {
        String content = HEADER + ROW;
        String padded = content + " ".repeat((int) DataSize.ofKilobytes(1).toBytes() - content.length());
        assertThat(validate("a.csv", "text/csv", padded).csv().rows()).hasSize(1);
    }

    @Test
    void wrongExtensionIsInvalidType() {
        assertCode(() -> validate("notice.txt", "text/csv", HEADER + ROW), ErrorCode.FILE_TYPE_INVALID);
    }

    @Test
    void wrongContentTypeIsInvalidType() {
        assertCode(() -> validate("a.csv", "application/pdf", HEADER + ROW), ErrorCode.FILE_TYPE_INVALID);
    }

    @Test
    void invalidUtf8IsEncodingInvalid() {
        byte[] latin1 = (HEADER + "SUP-001,ASN-\u00e9,PO,1,I,1,2026-12-10,2026-12-15,DHL\n")
                .getBytes(StandardCharsets.ISO_8859_1);
        assertCode(() -> validator.validate("a.csv", "text/csv", latin1), ErrorCode.ENCODING_INVALID);
    }

    @Test
    void missingColumnsAreListed() {
        String header = HEADER.replace(",po_line", "").replace(",quantity", "");

        assertThatThrownBy(() -> validate("a.csv", "text/csv", header + "x\n"))
                .isInstanceOfSatisfying(SsnsException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(ErrorCode.MISSING_REQUIRED_COLUMNS);
                    assertThat(e.getProperties().get("missingColumns")).isEqualTo(List.of("po_line", "quantity"));
                });
    }

    @Test
    void rowsAtLimitAllowedAndOverLimitRejected() {
        assertThat(validate("a.csv", "text/csv", HEADER + ROW.repeat(3)).csv().rows()).hasSize(3);
        assertCode(() -> validate("a.csv", "text/csv", HEADER + ROW.repeat(4)), ErrorCode.TOO_MANY_ROWS);
    }

    @Test
    void unclosedQuoteIsMalformed() {
        assertCode(() -> validate("a.csv", "text/csv", HEADER + "\"SUP-001,ASN\n"), ErrorCode.CSV_MALFORMED);
    }

    private ValidatedFile validate(String name, String contentType, String text) {
        return validator.validate(name, contentType, text.getBytes(StandardCharsets.UTF_8));
    }

    private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(SsnsException.class, e -> assertThat(e.getCode()).isEqualTo(code));
    }
}
