package com.ssns.ingestion;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvParserTest {

    private final CsvParser parser = new CsvParser();

    @Test
    void stripsBomAndNormalisesHeaders() {
        ParsedCsv csv = parser.parse("\uFEFF Supplier_Code ,ASN_NUMBER\nSUP-001,ASN-1\n");

        assertThat(csv.headers()).containsExactly("supplier_code", "asn_number");
        assertThat(csv.rows()).singleElement().satisfies(row -> {
            assertThat(row.get("supplier_code")).isEqualTo("SUP-001");
            assertThat(row.get("asn_number")).isEqualTo("ASN-1");
        });
    }

    @Test
    void trimsValuesAndHandlesColumnOrderAndExtraColumns() {
        ParsedCsv csv = parser.parse("extra,qty,code\nx,  5 , A \n");

        CsvRow row = csv.rows().get(0);
        assertThat(row.get("qty")).isEqualTo("5");
        assertThat(row.get("code")).isEqualTo("A");
        assertThat(row.get("missing")).isEmpty();
    }

    @Test
    void skipsBlankLinesButKeepsPhysicalLineNumbers() {
        String text = "a,b\r\n1,2\r\n\r\n , \r\n3,4\r\n";

        ParsedCsv csv = parser.parse(text);

        assertThat(csv.rows()).extracting(CsvRow::lineNumber).containsExactly(2, 5);
        assertThat(csv.rows()).extracting(CsvRow::rawLine).containsExactly("1,2", "3,4");
    }

    @Test
    void rowDirectlyAfterEmptyLineKeepsItsPhysicalLineNumber() {
        String text = "a,b\n1,2\n\n3,4\n";

        ParsedCsv csv = parser.parse(text);

        assertThat(csv.rows()).extracting(CsvRow::lineNumber).containsExactly(2, 4);
        assertThat(csv.rows()).extracting(CsvRow::rawLine).containsExactly("1,2", "3,4");
    }

    @Test
    void quotedMultiLineValueDoesNotShiftLaterLineNumbers() {
        String text = "a,b\n\"x\ny\",1\n2,3\n";

        ParsedCsv csv = parser.parse(text);

        assertThat(csv.rows()).extracting(CsvRow::lineNumber).containsExactly(2, 4);
        assertThat(csv.rows().get(0).get("a")).isEqualTo("x\ny");
    }

    @Test
    void shortRowFillsMissingCellsWithEmptyString() {
        ParsedCsv csv = parser.parse("a,b,c\n1\n");

        assertThat(csv.rows().get(0).get("b")).isEmpty();
        assertThat(csv.rows().get(0).get("c")).isEmpty();
    }

    @Test
    void headerOnlyFileHasNoRows() {
        ParsedCsv csv = parser.parse("a,b\n\n");

        assertThat(csv.headers()).containsExactly("a", "b");
        assertThat(csv.rows()).isEmpty();
    }

    @Test
    void blankTextHasNoHeader() {
        assertThat(parser.parse("\n \n").headers()).isEmpty();
    }

    @Test
    void unclosedQuoteIsMalformed() {
        assertThatThrownBy(() -> parser.parse("a,b\n\"oops,1\n"))
                .isInstanceOf(CsvParser.MalformedCsvException.class);
    }
}
