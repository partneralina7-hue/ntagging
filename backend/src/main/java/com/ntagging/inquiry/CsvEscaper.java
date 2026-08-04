package com.ntagging.inquiry;

/** CSV 字段统一引号转义，并拦截常见表格公式注入前缀。 */
public final class CsvEscaper {

    private CsvEscaper() {
    }

    public static String escape(String value) {
        String safe = value == null ? "" : value;
        String withoutLeadingWhitespace = safe.stripLeading();
        boolean controlPrefix = containsLeadingControlWhitespace(safe);
        boolean formulaPrefix = !withoutLeadingWhitespace.isEmpty()
                && "=+-@".indexOf(withoutLeadingWhitespace.charAt(0)) >= 0;
        if (controlPrefix || formulaPrefix) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private static boolean containsLeadingControlWhitespace(String value) {
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (!Character.isWhitespace(character)) {
                return false;
            }
            if (character == '\t' || character == '\r' || character == '\n') {
                return true;
            }
        }
        return false;
    }
}
