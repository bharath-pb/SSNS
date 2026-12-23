package com.ssns.ingestion;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses already-decoded CSV text (SYSTEM_DESIGN.md section 5).
 * <ul>
 *   <li>A leading UTF-8 BOM is stripped.</li>
 *   <li>Header names are trimmed and lower-cased; order does not matter and extra columns are kept but unused.</li>
 *   <li>All values are trimmed. Fully blank lines are skipped and not counted.</li>
 *   <li>Each row keeps its physical line number, so quoted multi-line values do not shift later rows.</li>
 * </ul>
 */
@Component
public class CsvParser {

    private static final char BOM = '\uFEFF';

    // Empty lines are kept as records (and skipped below): when commons-csv ignores them itself, the
    // following record's character position points at the blank line, shifting its line number by one.
    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setIgnoreEmptyLines(false)
            .setTrim(true)
            .get();

    /** @throws MalformedCsvException if the text is not well-formed CSV (e.g. an unclosed quote) */
    public ParsedCsv parse(String text) {
        String content = !text.isEmpty() && text.charAt(0) == BOM ? text.substring(1) : text;
        int[] lineStarts = lineStarts(content);

        List<CSVRecord> records;
        try (CSVParser parser = CSVParser.parse(new StringReader(content), FORMAT)) {
            records = parser.getRecords();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (UncheckedIOException | IllegalStateException e) {
            throw new MalformedCsvException(e.getMessage(), e);
        }

        int headerIndex = firstNonBlank(records, 0);
        if (headerIndex < 0) {
            return new ParsedCsv(List.of(), List.of());
        }
        List<String> headers = new ArrayList<>();
        for (String h : records.get(headerIndex)) {
            headers.add(h.toLowerCase(Locale.ROOT));
        }

        List<CsvRow> rows = new ArrayList<>();
        for (int i = headerIndex + 1; i < records.size(); i++) {
            CSVRecord record = records.get(i);
            if (isBlank(record)) {
                continue;
            }
            Map<String, String> values = new LinkedHashMap<>();
            for (int c = 0; c < headers.size(); c++) {
                values.putIfAbsent(headers.get(c), c < record.size() ? record.get(c) : "");
            }
            int start = (int) record.getCharacterPosition();
            int end = i + 1 < records.size() ? (int) records.get(i + 1).getCharacterPosition() : content.length();
            rows.add(new CsvRow(lineNumberAt(lineStarts, start), values, stripLineBreak(content.substring(start, end))));
        }
        return new ParsedCsv(headers, rows);
    }

    private static int firstNonBlank(List<CSVRecord> records, int from) {
        for (int i = from; i < records.size(); i++) {
            if (!isBlank(records.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isBlank(CSVRecord record) {
        for (String v : record) {
            if (!v.isBlank()) {
                return false;
            }
        }
        return true;
    }

    /** Offsets at which each physical line begins (handles \n, \r\n and \r). */
    private static int[] lineStarts(String s) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\n' || (ch == '\r' && (i + 1 >= s.length() || s.charAt(i + 1) != '\n'))) {
                starts.add(i + 1);
            }
        }
        return starts.stream().mapToInt(Integer::intValue).toArray();
    }

    private static int lineNumberAt(int[] lineStarts, int offset) {
        int idx = Arrays.binarySearch(lineStarts, offset);
        return (idx >= 0 ? idx : -idx - 2) + 1;
    }

    private static String stripLineBreak(String s) {
        int end = s.length();
        while (end > 0 && (s.charAt(end - 1) == '\n' || s.charAt(end - 1) == '\r')) {
            end--;
        }
        return s.substring(0, end);
    }

    public static class MalformedCsvException extends RuntimeException {
        public MalformedCsvException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
