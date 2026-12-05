// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import io.github.k4md4m.mermaid4j.internal.model.Stroke;

/**
 * The lexical form of an edge operator such as {@code -->} or {@code <-.->}, following the token
 * rules of Mermaid's flowchart grammar.
 *
 * @param stroke the line style
 * @param startHead the marker at the source end
 * @param endHead the marker at the target end
 * @param length the rank length
 */
record EdgeLink(Stroke stroke, ArrowHead startHead, ArrowHead endHead, int length) {

    private static final int MAX_LENGTH = 10;

    /** The three families of operators that can carry inline text. */
    enum Kind {
        /** Solid operators made of dashes. */
        NORMAL,
        /** Thick operators made of equals signs. */
        THICK,
        /** Dotted operators. */
        DOTTED
    }

    /**
     * Matches a complete operator at {@code p}.
     *
     * @param s the text
     * @param p the start index
     * @param kind the only family to accept, or {@code null} for any
     * @return the index after the operator, or -1
     */
    static int matchLink(String s, int p, Kind kind) {
        int end = -1;
        if (kind == null || kind == Kind.NORMAL) {
            end = matchLine(s, p, '-');
        }
        if (end < 0 && (kind == null || kind == Kind.THICK)) {
            end = matchLine(s, p, '=');
        }
        if (end < 0 && (kind == null || kind == Kind.DOTTED)) {
            end = matchDotted(s, p);
        }
        if (end < 0 && kind == null) {
            end = matchInvisible(s, p);
        }
        return end;
    }

    /**
     * Matches the opening part of an operator with inline text, such as {@code --} in
     * {@code -- text -->}.
     *
     * @param s the text
     * @param p the start index
     * @return the index after the opening part, or -1
     */
    static int matchStart(String s, int p) {
        int q = skipPrefix(s, p);
        if (s.startsWith("--", q) || s.startsWith("==", q) || s.startsWith("-.", q)) {
            return q + 2;
        }
        return -1;
    }

    /**
     * Returns the family of an opening part found by {@link #matchStart}.
     *
     * @param s the text
     * @param p the start index
     * @return the family
     */
    static Kind startKind(String s, int p) {
        int q = skipPrefix(s, p);
        if (s.charAt(q) == '=') {
            return Kind.THICK;
        }
        return s.charAt(q + 1) == '.' ? Kind.DOTTED : Kind.NORMAL;
    }

    private static int skipPrefix(String s, int p) {
        if (p < s.length() && "xo<".indexOf(s.charAt(p)) >= 0) {
            return p + 1;
        }
        return p;
    }

    private static int matchLine(String s, int p, char c) {
        int q = skipPrefix(s, p);
        int r = q;
        while (r < s.length() && s.charAt(r) == c) {
            r++;
        }
        int dashes = r - q;
        if (dashes < 2) {
            return -1;
        }
        if (r < s.length() && "xo>".indexOf(s.charAt(r)) >= 0) {
            return r + 1;
        }
        return dashes >= 3 ? r : -1;
    }

    private static int matchDotted(String s, int p) {
        int q = skipPrefix(s, p);
        if (q < s.length() && s.charAt(q) == '-') {
            q++;
        }
        int dots = q;
        while (q < s.length() && s.charAt(q) == '.') {
            q++;
        }
        if (q == dots || q >= s.length() || s.charAt(q) != '-') {
            return -1;
        }
        q++;
        if (q < s.length() && "xo>".indexOf(s.charAt(q)) >= 0) {
            q++;
        }
        return q;
    }

    private static int matchInvisible(String s, int p) {
        int q = p;
        while (q < s.length() && s.charAt(q) == '~') {
            q++;
        }
        return q - p >= 3 ? q : -1;
    }

    /**
     * Interprets an operator token (Mermaid's {@code destructEndLink}).
     *
     * @param token the operator, without surrounding whitespace
     * @return the link
     */
    static EdgeLink fromToken(String token) {
        String line = token.substring(0, token.length() - 1);
        char last = token.charAt(token.length() - 1);
        ArrowHead end = head(last == '>' ? 'p' : last);
        ArrowHead start = ArrowHead.NONE;
        boolean doubled = end != ArrowHead.NONE && token.charAt(0) == (last == '>' ? '<' : last);
        if (doubled) {
            start = end;
            line = line.substring(1);
        }
        Stroke stroke = Stroke.NORMAL;
        int length = line.length() - 1;
        if (line.startsWith("=")) {
            stroke = Stroke.THICK;
        } else if (line.startsWith("~")) {
            stroke = Stroke.INVISIBLE;
        }
        int dots = (int) line.chars().filter(ch -> ch == '.').count();
        if (dots > 0) {
            stroke = Stroke.DOTTED;
            length = dots;
        }
        return new EdgeLink(stroke, start, end, clamp(length));
    }

    /**
     * Combines an opening part and a closing operator (Mermaid's {@code destructLink}).
     *
     * @param open the opening part such as {@code --} or {@code x--}
     * @param close the closing operator such as {@code -->}
     * @return the link
     * @throws ParseException if the two parts do not fit together
     */
    static EdgeLink fromParts(String open, String close) {
        EdgeLink end = fromToken(close);
        Stroke stroke = Stroke.NORMAL;
        if (open.contains(".")) {
            stroke = Stroke.DOTTED;
        } else if (open.contains("=")) {
            stroke = Stroke.THICK;
        }
        ArrowHead start = switch (open.charAt(0)) {
            case '<' -> ArrowHead.POINT;
            case 'x' -> ArrowHead.CROSS;
            case 'o' -> ArrowHead.CIRCLE;
            default -> ArrowHead.NONE;
        };
        if (stroke != end.stroke() || end.startHead() != ArrowHead.NONE) {
            throw new ParseException("Mismatched edge operator '" + open + "' ... '" + close + "'");
        }
        if (start == ArrowHead.NONE) {
            return end;
        }
        if (start != end.endHead()) {
            throw new ParseException("Mismatched edge operator '" + open + "' ... '" + close + "'");
        }
        return new EdgeLink(stroke, start, start, end.length());
    }

    private static ArrowHead head(char c) {
        return switch (c) {
            case 'p' -> ArrowHead.POINT;
            case 'x' -> ArrowHead.CROSS;
            case 'o' -> ArrowHead.CIRCLE;
            default -> ArrowHead.NONE;
        };
    }

    private static int clamp(int length) {
        return Math.max(1, Math.min(MAX_LENGTH, length));
    }
}
