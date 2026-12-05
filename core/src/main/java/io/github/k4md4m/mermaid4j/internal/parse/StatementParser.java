// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads flowchart statements (node groups joined by edge operators) and collects nodes and edges.
 * Scanning is linear in the line length apart from the search for the end of inline edge text.
 */
final class StatementParser {

    private final int maxNodes;
    private final int maxEdges;
    private final Map<String, FlowNode> nodes = new LinkedHashMap<>();
    private final List<FlowEdge> edges = new ArrayList<>();
    private final Map<String, Integer> pairCounts = new HashMap<>();

    private String text = "";
    private int pos;
    private int lineNo;

    StatementParser(int maxNodes, int maxEdges) {
        this.maxNodes = maxNodes;
        this.maxEdges = maxEdges;
    }

    List<FlowNode> nodes() {
        return new ArrayList<>(nodes.values());
    }

    List<FlowEdge> edges() {
        return edges;
    }

    /** Reads every statement on a source line. */
    void read(String line, int number) {
        lineNo = number;
        for (String part : splitStatements(line)) {
            if (!part.isBlank()) {
                text = part;
                pos = 0;
                statement();
            }
        }
    }

    /** Splits at semicolons and drops comments, ignoring both inside double quotes. */
    private static List<String> splitStatements(String line) {
        List<String> parts = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int k = 0; k < line.length(); k++) {
            char c = line.charAt(k);
            if (c == '"') {
                quoted = !quoted;
            } else if (!quoted && c == '%' && line.startsWith("%%", k)) {
                break;
            } else if (!quoted && c == ';') {
                parts.add(cur.toString());
                cur.setLength(0);
                continue;
            }
            cur.append(c);
        }
        parts.add(cur.toString());
        return parts;
    }

    private void statement() {
        List<String> left = group();
        skipSpaces();
        while (pos < text.length()) {
            EdgeLink link;
            String label;
            int end = EdgeLink.matchLink(text, pos, null);
            if (end >= 0) {
                link = EdgeLink.fromToken(text.substring(pos, end).strip());
                pos = end;
                skipSpaces();
                label = pipeLabel();
            } else {
                int open = EdgeLink.matchStart(text, pos);
                if (open < 0) {
                    throw error("unsupported statement '" + text.strip() + "'");
                }
                int[] closeAt = inlineTextEnd(open, EdgeLink.startKind(text, pos));
                link = EdgeLink.fromParts(text.substring(pos, open).strip(),
                        text.substring(closeAt[0], closeAt[1]).strip());
                label = unquote(text.substring(open, closeAt[0]).strip());
                pos = closeAt[1];
            }
            skipSpaces();
            List<String> right = group();
            for (String from : left) {
                for (String to : right) {
                    addEdge(from, to, link, label);
                }
            }
            left = right;
            skipSpaces();
        }
    }

    /** Finds the closing operator after inline text; returns its start and end indexes. */
    private int[] inlineTextEnd(int from, EdgeLink.Kind kind) {
        for (int q = from; q < text.length(); q++) {
            int end = EdgeLink.matchLink(text, q, kind);
            if (end >= 0) {
                return new int[] {q, end};
            }
            q = lastOfRun(q);
        }
        throw error("unterminated edge text");
    }

    /**
     * Returns the index of the last character of the run of operator characters starting at
     * {@code q}. A match that fails at the start of a run also fails inside it, so the caller
     * can skip ahead and stay linear.
     */
    private int lastOfRun(int q) {
        char c = text.charAt(q);
        if ("-=.~".indexOf(c) < 0) {
            return q;
        }
        int r = q;
        while (r + 1 < text.length() && text.charAt(r + 1) == c) {
            r++;
        }
        return r;
    }

    private String pipeLabel() {
        if (pos >= text.length() || text.charAt(pos) != '|') {
            return "";
        }
        int close = text.indexOf('|', pos + 1);
        if (close < 0) {
            throw error("unterminated edge label");
        }
        String label = unquote(text.substring(pos + 1, close).strip());
        pos = close + 1;
        skipSpaces();
        return label;
    }

    private static String unquote(String s) {
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    /** Reads {@code A & B & C} and registers the nodes. */
    private List<String> group() {
        List<String> group = new ArrayList<>();
        while (true) {
            skipSpaces();
            String id = id();
            if (id.isEmpty()) {
                throw error("expected a node id in '" + text.strip() + "'");
            }
            declare(id);
            group.add(id);
            skipSpaces();
            if (pos < text.length() && text.charAt(pos) == '&') {
                pos++;
            } else {
                return group;
            }
        }
    }

    private String id() {
        int start = pos;
        while (pos < text.length() && isIdChar(pos)) {
            pos++;
        }
        return text.substring(start, pos);
    }

    private boolean isIdChar(int i) {
        char c = text.charAt(i);
        char next = i + 1 < text.length() ? text.charAt(i + 1) : '\0';
        if (c == '-') {
            return next != '>' && next != '-' && next != '.';
        }
        if (c == '=') {
            return next != '=';
        }
        return Character.isLetterOrDigit(c) || c == '_' || c == '.';
    }

    private void skipSpaces() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }

    /** Registers a node, reading its optional shape and label; a later shaped declaration redefines it. */
    private void declare(String id) {
        NodeShapes.Match shape = NodeShapes.match(text, pos);
        FlowNode node;
        if (shape == null) {
            node = new FlowNode(id);
        } else {
            node = new FlowNode(id, shape.shape(), shape.label());
            pos = shape.end();
        }
        if (!nodes.containsKey(id)) {
            nodes.put(id, node);
            if (nodes.size() > maxNodes) {
                throw new ParseException("More than " + maxNodes + " nodes");
            }
        } else if (shape != null) {
            nodes.put(id, node);
        }
    }

    private void addEdge(String from, String to, EdgeLink link, String label) {
        if (edges.size() >= maxEdges) {
            throw new ParseException("More than " + maxEdges + " edges");
        }
        int existing = pairCounts.merge(from + '\0' + to, 1, Integer::sum) - 1;
        int counter = existing == 0 ? 0 : existing + 1;
        String id = "L_" + from + "_" + to + "_" + counter;
        edges.add(new FlowEdge(id, from, to, link.stroke(), link.startHead(), link.endHead(),
                link.length(), label));
    }

    private ParseException error(String message) {
        return new ParseException("Line " + lineNo + ": " + message);
    }
}
