package com.ssns.ingestion;

import java.util.List;

/**
 * @param headers lower-case, trimmed header names in file order (empty if the file has no header)
 * @param rows    non-blank data rows in file order
 */
public record ParsedCsv(List<String> headers, List<CsvRow> rows) {

    public ParsedCsv {
        headers = List.copyOf(headers);
        rows = List.copyOf(rows);
    }
}
