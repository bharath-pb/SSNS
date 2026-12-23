package com.ssns.ingestion;

import java.util.Map;

/**
 * One non-blank data row.
 *
 * @param lineNumber physical line in the file (line 1 is the header)
 * @param values     trimmed values keyed by lower-case header name; missing cells are {@code ""}
 * @param rawLine    the row as it appeared in the file, stored on rejects
 */
public record CsvRow(int lineNumber, Map<String, String> values, String rawLine) {

    public CsvRow {
        values = Map.copyOf(values);
    }

    /** Returns the trimmed value, or {@code ""} when the column is absent. */
    public String get(String column) {
        return values.getOrDefault(column, "");
    }
}
