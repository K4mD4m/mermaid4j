// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reads flowchart statements (node groups joined by edge operators) and collects nodes and edges.
 * Scanning is linear in the line length apart from the search for the end of inline edge text.
 */
final class StatementParser {

    private final int maxNodes;
    private final int maxEdges;
    private final int maxSubgraphs;
    private final int maxDepth;
    private int closedCount;
    private int openedCount;
    private final Map<String, FlowNode> nodes = new LinkedHashMap<>();
    private final List<FlowEdge> edges = new ArrayList<>();
    private final Map<String, Integer> pairCounts = new HashMap<>();

    private final List<FlowSubgraph> subgraphs = new ArrayList<>();
    private final Set<String> placed = new HashSet<>();
    private final Deque<Frame> open = new ArrayDeque<>();

    /** An open subgraph: header data plus the member ids and direction seen so far. */
    private static final class Frame {
        final String id;
        final String title;
        final int line;
        final Set<String> members = new LinkedHashSet<>();
        Optional<Direction> direction = Optional.empty();

        Frame(String id, String title, int line) {
            this.id = id;
            this.title = title;
            this.line = line;
        }
    }

    private String text = "";
    private int pos;
    private int lineNo;

    StatementParser(int maxNodes, int maxEdges, int maxSubgraphs, int maxDepth) {
        this.maxNodes = maxNodes;
        this.maxEdges = maxEdges;
        this.maxSubgraphs = maxSubgraphs;
        this.maxDepth = maxDepth;
    }

    /** Returns the nodes; ids of subgraphs are clusters, not nodes, and are left out. */
    List<FlowNode> nodes() {
        List<FlowNode> result = new ArrayList<>();
        Set<String> clusterIds = new HashSet<>();
        for (FlowSubgraph sg : subgraphs) {
            clusterIds.add(sg.id());
        }
        for (FlowNode node : nodes.values()) {
            if (!clusterIds.contains(node.id())) {
                result.add(node);
            }
        }
        return result;
    }

    List<FlowSubgraph> subgraphs() {
        return subgraphs;
    }

    /** Checks that every subgraph was closed. */
    void finish() {
        if (!open.isEmpty()) {
            throw new ParseException("Line " + open.peek().line + ": subgraph '" + open.peek().title
                    + "' has no matching 'end'");
        }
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
        String stripped = text.strip();
        if (stripped.equals("end")) {
            closeSubgraph();
            return;
        }
        if (stripped.equals("subgraph")) {
            openSubgraph("");
            return;
        }
        if (startsWithKeyword(stripped, "subgraph")) {
            openSubgraph(stripped.substring("subgraph".length()).strip());
            return;
        }
        if (startsWithKeyword(stripped, "direction") && !open.isEmpty()) {
            setDirection(stripped.substring("direction".length()).strip());
            return;
        }
        if (edgeMetadata(stripped)) {
            return;
        }
        List<String> left = group();
        skipSpaces();
        while (pos < text.length()) {
            EdgeLink link;
            String label;
            String linkId = linkId();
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
                    addEdge(from, to, link, label, linkId);
                }
            }
            left = right;
            skipSpaces();
        }
    }

    /**
     * Reads a user-defined edge id such as {@code e1@} before an operator. As in Mermaid's lexer,
     * the id is a run without whitespace, quotes or brackets, and {@code @} must not be followed
     * by {@code {} or a quote.
     */
    private String linkId() {
        int q = pos;
        while (q < text.length() && "\"[](){}|".indexOf(text.charAt(q)) < 0
                && !Character.isWhitespace(text.charAt(q)) && text.charAt(q) != '@') {
            q++;
        }
        if (q == pos || q + 1 >= text.length() || text.charAt(q) != '@'
                || text.charAt(q + 1) == '{' || text.charAt(q + 1) == '"') {
            return "";
        }
        String id = text.substring(pos, q);
        pos = q + 1;
        return id;
    }

    /** Handles {@code e1@{ animate: true }} for a known edge id; returns whether it did. */
    private boolean edgeMetadata(String stripped) {
        int at = stripped.indexOf("@{");
        if (at <= 0 || !stripped.endsWith("}")) {
            return false;
        }
        String id = stripped.substring(0, at).strip();
        for (int k = 0; k < edges.size(); k++) {
            FlowEdge edge = edges.get(k);
            if (edge.id().equals(id)) {
                Map<String, String> data = new LinkedHashMap<>(edge.metadata());
                data.putAll(metadataPairs(stripped.substring(at + 2, stripped.length() - 1)));
                edges.set(k, new FlowEdge(edge.id(), edge.from(), edge.to(), edge.stroke(),
                        edge.startHead(), edge.endHead(), edge.length(), edge.label(), data));
                return true;
            }
        }
        return false;
    }

    /** Splits {@code key: value, key: value} outside double quotes. */
    private static Map<String, String> metadataPairs(String body) {
        Map<String, String> result = new LinkedHashMap<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int k = 0; k <= body.length(); k++) {
            char c = k < body.length() ? body.charAt(k) : ',';
            if (c == '"') {
                quoted = !quoted;
            }
            if (c == ',' && !quoted) {
                String pair = cur.toString();
                int colon = pair.indexOf(':');
                if (colon > 0) {
                    result.put(pair.substring(0, colon).strip(),
                            unquote(pair.substring(colon + 1).strip()));
                }
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        return result;
    }

    private static boolean startsWithKeyword(String s, String keyword) {
        return s.startsWith(keyword) && s.length() > keyword.length()
                && Character.isWhitespace(s.charAt(keyword.length()));
    }

    /** Opens a subgraph from {@code id}, {@code id [title]} or a bare/quoted title. */
    private void openSubgraph(String header) {
        if (++openedCount > maxSubgraphs) {
            throw new ParseException("More than " + maxSubgraphs + " subgraphs");
        }
        if (open.size() >= maxDepth) {
            throw error("subgraphs nested deeper than " + maxDepth);
        }
        String id;
        String title;
        int bracket = header.indexOf('[');
        if (bracket > 0 && header.endsWith("]")) {
            id = header.substring(0, bracket).strip();
            title = unquote(header.substring(bracket + 1, header.length() - 1).strip());
        } else {
            title = unquote(header);
            id = title;
        }
        if (header.isEmpty() || id.isEmpty() || (id.equals(title) && hasWhitespace(id))) {
            // Mermaid's counter advances at every subgraph end, explicit ids included.
            id = null;
        }
        Frame frame = new Frame(id, title, lineNo);
        open.push(frame);
    }

    private static boolean hasWhitespace(String s) {
        for (int k = 0; k < s.length(); k++) {
            if (Character.isWhitespace(s.charAt(k))) {
                return true;
            }
        }
        return false;
    }

    private void setDirection(String word) {
        Direction d = switch (word) {
            case "TB", "TD" -> Direction.TB;
            case "BT" -> Direction.BT;
            case "LR" -> Direction.LR;
            case "RL" -> Direction.RL;
            default -> throw error("unknown direction '" + word + "'");
        };
        open.peek().direction = Optional.of(d);
    }

    /** Closes the innermost subgraph; a node already placed in an earlier subgraph is skipped. */
    private void closeSubgraph() {
        if (open.isEmpty()) {
            throw error("'end' without a matching 'subgraph'");
        }
        Frame frame = open.pop();
        String id = frame.id != null ? frame.id : "subGraph" + closedCount;
        closedCount++;
        List<String> members = new ArrayList<>();
        for (String member : frame.members) {
            // A subgraph never contains itself; a node of an earlier subgraph stays there.
            if (!member.equals(id) && placed.add(member)) {
                members.add(member);
            }
        }
        FlowSubgraph existing = null;
        int at = -1;
        for (int k = 0; k < subgraphs.size(); k++) {
            if (subgraphs.get(k).id().equals(id)) {
                existing = subgraphs.get(k);
                at = k;
            }
        }
        if (existing == null) {
            subgraphs.add(new FlowSubgraph(id, frame.title, members, frame.direction));
        } else {
            // A repeated id merges its members into the first declaration.
            members.addAll(0, existing.members());
            subgraphs.set(at, new FlowSubgraph(id, existing.title(), members, existing.direction()));
        }
        if (!open.isEmpty()) {
            open.peek().members.add(id);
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
            if (!open.isEmpty()) {
                open.peek().members.add(id);
            }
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

    private void addEdge(String from, String to, EdgeLink link, String label, String linkId) {
        if (edges.size() >= maxEdges) {
            throw new ParseException("More than " + maxEdges + " edges");
        }
        int existing = pairCounts.merge(from + '\0' + to, 1, Integer::sum) - 1;
        int counter = existing == 0 ? 0 : existing + 1;
        String id = "L_" + from + "_" + to + "_" + counter;
        if (!linkId.isEmpty() && edges.stream().noneMatch(e -> e.id().equals(linkId))) {
            id = linkId;
        }
        edges.add(new FlowEdge(id, from, to, link.stroke(), link.startHead(), link.endHead(),
                link.length(), label));
    }

    private ParseException error(String message) {
        return new ParseException("Line " + lineNo + ": " + message);
    }
}
