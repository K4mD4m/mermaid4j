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

    /** Escapes {@code & < > " '} for use in XML text or attribute values. */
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
                default -> b.append(c);
            }
        }
        return b.toString();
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
