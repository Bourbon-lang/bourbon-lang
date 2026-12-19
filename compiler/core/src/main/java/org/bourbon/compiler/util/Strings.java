package org.bourbon.compiler.util;

public final class Strings {
    private Strings() {
        throw new UnsupportedOperationException("Do not instantiate!");
    }

    public static String quoted(char c) {
        return switch (c) {
            case '\'' -> "\"'\"";
            case '"' -> "'\"'";
            default -> "'" + escape(c) + "'";
        };
    }

    public static String quoted(CharSequence string) {
        if (string.isEmpty()) {
            return "\"\"";
        }

        if (string.length() == 1) {
            var c = string.charAt(0);
            if (Character.isLetterOrDigit(c)) {
                return string.toString();
            }
            return quoted(c);
        }

        boolean hasDQ = false;
        boolean hasSQ = false;
        boolean hasSpace = false;
        boolean hasEscape = false;

        int i = 0;
        var s = new StringBuilder();
        while (i < string.length()) {
            char c =  string.charAt(i++);
            hasDQ |= c == '"';
            hasSQ |= c == '\'';
            hasSpace |= Character.isWhitespace(c);
            var escaped = escape(c);
            hasEscape |= escaped.length() > 1;
            s.append(escaped);
        }

        if (hasDQ && hasSQ) {
            return '"' + s.toString().replace("\"", "\\\"") + '"';
        } else if (hasDQ) {
            return "'" + s + "'";
        } else if (hasSQ || hasSpace || hasEscape) {
            return '"' + s.toString() + '"';
        }

        return s.toString();
    }

    public static String quoted(Object object) {
        return switch (object) {
            case Character c -> quoted(c);
            case CharSequence cs -> quoted(cs);
            default -> quoted(object.toString());
        };
    }


    public static String escape(char c) {
        return switch (c) {
            case '\0' -> "\\0";
            case '\b' -> "\\b";
            case '\n' -> "\\n";
            case '\r' -> "\\r";
            case '\f' -> "\\f";
            case '\t' -> "\\t";
            case '\\' -> "\\\\";
            default -> String.valueOf(c);
        };
    }

}
 