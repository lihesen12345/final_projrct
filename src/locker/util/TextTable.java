package locker.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class TextTable {

    private final String[] headers;

    private final List<String[]> rows = new ArrayList<>();
    public TextTable(String... headers) {
        if (headers == null || headers.length == 0) {
            throw new IllegalArgumentException("表头不能为空");
        }
        this.headers = headers.clone();
    }

    public TextTable addRow(String... cells) {
        String[] row = new String[headers.length];
        for (int i = 0; i < headers.length; i++) {
            row[i] = (cells != null && i < cells.length && cells[i] != null) ? cells[i] : "";
        }
        rows.add(row);
        return this;
    }

    public int rowCount() {
        return rows.size();
    }

    public String render() {
        int columnCount = headers.length;
        int[] widths = new int[columnCount];
        for (int i = 0; i < columnCount; i++) {
            widths[i] = displayWidth(headers[i]);
        }
        for (String[] row : rows) {
            for (int i = 0; i < columnCount; i++) {
                widths[i] = Math.max(widths[i], displayWidth(row[i]));
            }
        }

        StringBuilder sb = new StringBuilder();
        appendSeparator(sb, widths);
        appendRow(sb, headers, widths);
        appendSeparator(sb, widths);
        for (String[] row : rows) {
            appendRow(sb, row, widths);
        }
        appendSeparator(sb, widths);
        return sb.toString();
    }

    private static void appendSeparator(StringBuilder sb, int[] widths) {
        sb.append('+');
        for (int width : widths) {
            sb.append("-".repeat(width + 2)).append('+');
        }
        sb.append('\n');
    }

    private static void appendRow(StringBuilder sb, String[] cells, int[] widths) {
        sb.append('|');
        for (int i = 0; i < cells.length; i++) {
            sb.append(' ').append(padRight(cells[i], widths[i])).append(' ').append('|');
        }
        sb.append('\n');
    }

    public static int displayWidth(String text) {
        if (text == null) {
            return 0;
        }
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            width += isWide(text.charAt(i)) ? 2 : 1;
        }
        return width;
    }

    public static String padRight(String text, int width) {
        String safe = text == null ? "" : text;
        int pad = width - displayWidth(safe);
        return pad <= 0 ? safe : safe + " ".repeat(pad);
    }

    public static String padLeft(String text, int width) {
        String safe = text == null ? "" : text;
        int pad = width - displayWidth(safe);
        return pad <= 0 ? safe : " ".repeat(pad) + safe;
    }

    public static String center(String text, int width) {
        String safe = text == null ? "" : text;
        int pad = width - displayWidth(safe);
        if (pad <= 0) {
            return safe;
        }
        int left = pad / 2;
        int right = pad - left;
        return " ".repeat(left) + safe + " ".repeat(right);
    }

    private static boolean isWide(char c) {
        return (c >= 0x1100 && c <= 0x115F)
                || (c >= 0x2E80 && c <= 0xA4CF)
                || (c >= 0xA960 && c <= 0xA97F)
                || (c >= 0xAC00 && c <= 0xD7A3)
                || (c >= 0xF900 && c <= 0xFAFF)
                || (c >= 0xFE30 && c <= 0xFE6F)
                || (c >= 0xFF00 && c <= 0xFF60)
                || (c >= 0xFFE0 && c <= 0xFFE6);
    }

    public List<String[]> rowsSnapshot() {
        List<String[]> copy = new ArrayList<>(rows.size() + 1);
        copy.add(headers.clone());
        for (String[] row : rows) {
            copy.add(Arrays.copyOf(row, row.length));
        }
        return copy;
    }
}
