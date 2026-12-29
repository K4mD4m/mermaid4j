// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

/** Decodes the text between the quotes of a quoted YAML scalar. */
final class YamlScalars {

    private YamlScalars() {
    }

    /**
     * Decodes {@code inner}, the text between the quotes. Single quotes only fold {@code ''}; double
     * quotes resolve the YAML 1.2 escapes. An unknown or incomplete escape, and a code point above
     * 10FFFF, stay as written.
     */
    static String decode(String inner, char quote) {
        if (quote == '\'') {
            return inner.replace("''", "'");
        }
        if (inner.indexOf('\\') < 0) {
            return inner;
        }
        StringBuilder out = new StringBuilder(inner.length());
        for (int i = 0; i < inner.length(); i++) {
            char c = inner.charAt(i);
            if (c != '\\' || i + 1 == inner.length()) {
                out.append(c);
                continue;
            }
            char next = inner.charAt(i + 1);
            int digits = next == 'x' ? 2 : next == 'u' ? 4 : next == 'U' ? 8 : 0;
            if (digits > 0) {
                long code = hex(inner, i + 2, digits);
                if (code < 0 || code > Character.MAX_CODE_POINT) {
                    out.append(c);
                } else {
                    out.appendCodePoint((int) code);
                    i += 1 + digits;
                }
                continue;
            }
            String simple = simple(next);
            if (simple == null) {
                out.append(c);
            } else {
                out.append(simple);
                i++;
            }
        }
        return out.toString();
    }

    private static String simple(char c) {
        return switch (c) {
            case '0' -> "\0";
            case 'a' -> "\u0007";
            case 'b' -> "\b";
            case 't', '\t' -> "\t";
            case 'n' -> "\n";
            case 'v' -> "\u000B";
            case 'f' -> "\f";
            case 'r' -> "\r";
            case 'e' -> "\u001B";
            case ' ' -> " ";
            case '"' -> "\"";
            case '/' -> "/";
            case '\\' -> "\\";
            case 'N' -> "\u0085";
            case '_' -> "\u00A0";
            case 'L' -> "\u2028";
            case 'P' -> "\u2029";
            default -> null;
        };
    }

    /** Returns the value of exactly {@code digits} hex digits at {@code from}, or -1. */
    private static long hex(String s, int from, int digits) {
        if (from + digits > s.length()) {
            return -1;
        }
        long value = 0;
        for (int k = from; k < from + digits; k++) {
            char c = s.charAt(k);
            int digit = c < 0x80 ? Character.digit(c, 16) : -1;
            if (digit < 0) {
                return -1;
            }
            value = value * 16 + digit;
        }
        return value;
    }
}
