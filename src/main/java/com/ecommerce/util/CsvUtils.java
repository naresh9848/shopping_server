package com.ecommerce.util;

import java.util.List;

/** Minimal RFC-4180 style CSV writer. */
public final class CsvUtils {

    private CsvUtils() {
    }

    public static String toCsv(List<String> headers, List<List<Object>> rows) {
        StringBuilder sb = new StringBuilder();
        appendRow(sb, headers.stream().map(h -> (Object) h).toList());
        for (List<Object> row : rows) {
            appendRow(sb, row);
        }
        return sb.toString();
    }

    private static void appendRow(StringBuilder sb, List<Object> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            Object cell = cells.get(i);
            String value = cell == null ? "" : cell.toString();
            // Guard against CSV/formula injection when opened in spreadsheet software.
            if (!value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0) {
                value = "'" + value;
            }
            if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
                sb.append('"').append(value.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(value);
            }
        }
        sb.append("\r\n");
    }
}
