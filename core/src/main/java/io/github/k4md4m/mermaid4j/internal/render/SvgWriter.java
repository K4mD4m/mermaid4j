// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import java.util.ArrayDeque;
import java.util.Deque;

/** Minimal XML writer that escapes all text and attribute values. */
final class SvgWriter {

    private final StringBuilder out = new StringBuilder();
    private final Deque<String> open = new ArrayDeque<>();

    /** Writes an opening tag; attributes are given as alternating names and values. */
    SvgWriter start(String name, String... attrs) {
        tag(name, attrs);
        out.append('>');
        open.push(name);
        return this;
    }

    /** Writes a self-closing tag. */
    SvgWriter empty(String name, String... attrs) {
        tag(name, attrs);
        out.append("/>");
        return this;
    }

    /** Returns the attributes with a {@code style} attribute added, unless the style is empty. */
    static String[] styled(String style, String... attrs) {
        if (style.isEmpty()) {
            return attrs;
        }
        String[] all = java.util.Arrays.copyOf(attrs, attrs.length + 2);
        all[attrs.length] = "style";
        all[attrs.length + 1] = style;
        return all;
    }

    /** Closes the most recently opened element. */
    SvgWriter end() {
        out.append("</").append(open.pop()).append('>');
        return this;
    }

    /** Writes escaped character data. */
    SvgWriter text(String text) {
        out.append(escape(text));
        return this;
    }

    /** Returns the document; every opened element must have been closed. */
    String finish() {
        if (!open.isEmpty()) {
            throw new IllegalStateException("unclosed element: " + open.peek());
        }
        return out.toString();
    }

    /**
     * Escapes {@code & < > " '} for use in XML text or attribute values and drops characters that
     * XML 1.0 cannot represent: C0 controls except tab, line feed and carriage return, U+FFFE, U+FFFF
     * and unpaired surrogates.
     */
    static String escape(String s) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> b.append("&amp;");
                case '<' -> b.append("&lt;");
                case '>' -> b.append("&gt;");
                case '"' -> b.append("&quot;");
                case '\'' -> b.append("&apos;");
                default -> {
                    if (Character.isHighSurrogate(c) && i + 1 < s.length()
                            && Character.isLowSurrogate(s.charAt(i + 1))) {
                        b.append(c).append(s.charAt(++i));
                    } else if (validXmlChar(c)) {
                        b.append(c);
                    }
                }
            }
        }
        return b.toString();
    }

    private static boolean validXmlChar(char c) {
        if (c < 0x20) {
            return c == '\t' || c == '\n' || c == '\r';
        }
        return !Character.isSurrogate(c) && c != '\uFFFE' && c != '\uFFFF';
    }

    /** Formats a number with at most three decimals, never in scientific notation. */
    static String num(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return "0";
        }
        String s = java.math.BigDecimal.valueOf(Math.round(v * 1000) / 1000.0).stripTrailingZeros().toPlainString();
        return s.equals("-0") ? "0" : s;
    }

    private void tag(String name, String[] attrs) {
        if (attrs.length % 2 != 0) {
            throw new IllegalArgumentException("attributes must be name/value pairs");
        }
        out.append('<').append(name);
        for (int i = 0; i < attrs.length; i += 2) {
            out.append(' ').append(attrs[i]).append("=\"").append(escape(attrs[i + 1])).append('"');
        }
    }
}
