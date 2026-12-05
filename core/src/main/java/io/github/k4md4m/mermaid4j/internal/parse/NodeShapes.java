// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.List;

/** Recognises the shape delimiters and label text that follow a node id. */
final class NodeShapes {

    /** A parsed shape: its kind, label and the index just after the closing delimiter. */
    record Match(NodeShape shape, String label, int end) {
    }

    private record Syntax(String open, String close, NodeShape shape) {
    }

    /** Longest openers first, so that {@code (((} wins over {@code ((} and {@code (}. */
    private static final List<Syntax> SHAPES = List.of(
            new Syntax("(((", ")))", NodeShape.DOUBLE_CIRCLE),
            new Syntax("((", "))", NodeShape.CIRCLE),
            new Syntax("([", "])", NodeShape.STADIUM),
            new Syntax("[[", "]]", NodeShape.SUBROUTINE),
            new Syntax("[(", ")]", NodeShape.CYLINDER),
            new Syntax("{{", "}}", NodeShape.HEXAGON),
            new Syntax("[/", "/]", NodeShape.PARALLELOGRAM),
            new Syntax("[\\", "\\]", NodeShape.PARALLELOGRAM_ALT),
            new Syntax("[/", "\\]", NodeShape.TRAPEZOID),
            new Syntax("[\\", "/]", NodeShape.INV_TRAPEZOID),
            new Syntax("(", ")", NodeShape.ROUND),
            new Syntax("[", "]", NodeShape.RECT),
            new Syntax("{", "}", NodeShape.DIAMOND),
            new Syntax(">", "]", NodeShape.ASYMMETRIC));

    private NodeShapes() {
    }

    /**
     * Matches a shape starting at {@code pos}; returns null when none applies. Of several
     * candidates the one that closes first wins.
     */
    static Match match(String text, int pos) {
        Match best = null;
        for (Syntax syn : SHAPES) {
            if (!text.startsWith(syn.open(), pos)) {
                continue;
            }
            Match m = close(text, pos, syn);
            if (m != null && (best == null || m.end() < best.end())) {
                best = m;
            }
        }
        return best;
    }

    private static Match close(String text, int pos, Syntax syn) {
        int from = pos + syn.open().length();
        boolean quoted = false;
        for (int k = from; k < text.length(); k++) {
            if (text.charAt(k) == '"') {
                quoted = !quoted;
            } else if (!quoted && text.startsWith(syn.close(), k)) {
                String label = labelText(text.substring(from, k));
                if (label != null) {
                    return new Match(syn.shape(), label, k + syn.close().length());
                }
            }
        }
        return null;
    }

    /** Returns the label, unquoting it if needed, or null when the text is not a valid label. */
    private static String labelText(String raw) {
        String text = raw.strip();
        if (text.length() >= 2 && text.charAt(0) == '"' && text.charAt(text.length() - 1) == '"') {
            String inner = text.substring(1, text.length() - 1);
            return inner.indexOf('"') >= 0 ? null : inner;
        }
        return text.isEmpty() || text.indexOf('"') >= 0 || !balanced(text) ? null : text;
    }

    /** Rejects stray delimiters such as the unmatched parenthesis in {@code A((x)}. */
    private static boolean balanced(String text) {
        int round = 0;
        int square = 0;
        int curly = 0;
        for (int k = 0; k < text.length(); k++) {
            switch (text.charAt(k)) {
                case '(' -> round++;
                case ')' -> round--;
                case '[' -> square++;
                case ']' -> square--;
                case '{' -> curly++;
                case '}' -> curly--;
                default -> { }
            }
            if (round < 0 || square < 0 || curly < 0) {
                return false;
            }
        }
        return round == 0 && square == 0 && curly == 0;
    }
}
