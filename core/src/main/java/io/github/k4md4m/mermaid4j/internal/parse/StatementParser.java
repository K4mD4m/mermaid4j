// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.ClassDef;
import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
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

    /** Declarations per {@code linkStyle}; default styles are copied to edges, so this bounds that. */
    static final int MAX_LINK_STYLES = 100;

    private static final List<String> KEYWORDS =
            List.of("subgraph", "direction", "classDef", "class", "style", "linkStyle", "click");

    private final int maxNodes;
    private final int maxEdges;
    private final int maxSubgraphs;
    private final int maxDepth;
    private int closedCount;
    private int openedCount;
    /** Mermaid's {@code vertexCounter}: it advances on every {@code addVertex} call, not only for new nodes. */
    private int vertexCounter;
    private final Map<String, FlowNode> nodes = new LinkedHashMap<>();
    private final List<FlowEdge> edges = new ArrayList<>();
    private final Map<String, ClassDef> classDefs = new LinkedHashMap<>();
    private final Map<String, Integer> pairCounts = new HashMap<>();
    private final Map<Integer, List<String>> linkStyles = new HashMap<>();
    private List<String> defaultLinkStyle = List.of();
    private Optional<String> defaultCurve = Optional.empty();

    private final List<FlowSubgraph> subgraphs = new ArrayList<>();
    private final Set<String> placed = new HashSet<>();
    private final Deque<Frame> open = new ArrayDeque<>();

    /** An open subgraph: header data plus the member ids and direction seen so far. */
    private static final class Frame {
        final String id;
        final String title;
        final LabelType titleType;
        final int line;
        final Set<String> members = new LinkedHashSet<>();
        Optional<Direction> direction = Optional.empty();

        Frame(String id, String title, LabelType titleType, int line) {
            this.id = id;
            this.title = title;
            this.titleType = titleType;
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

    Map<String, ClassDef> classDefs() {
        return classDefs;
    }

    List<FlowSubgraph> subgraphs() {
        return subgraphs;
    }

    /**
     * Checks that every subgraph was closed, removes memberships that close a containment cycle, checks
     * the depth of the resulting containment and puts the link styles and default curve on the edges.
     */
    void finish() {
        if (!open.isEmpty()) {
            throw new ParseException("Line " + open.peek().line + ": subgraph '" + open.peek().title
                    + "' has no matching 'end'");
        }
        checkDepth(breakContainmentCycles());
        applyLinkStyles();
        applyDefaultCurve();
        applySubgraphStyles();
    }

    /** {@code style} may name a subgraph before it is declared, so its styles are collected on a node first. */
    private void applySubgraphStyles() {
        for (int k = 0; k < subgraphs.size(); k++) {
            FlowSubgraph sg = subgraphs.get(k);
            FlowNode node = nodes.get(sg.id());
            if (node != null && !node.styles().isEmpty()) {
                subgraphs.set(k, new FlowSubgraph(sg.id(), sg.title(), sg.members(), sg.direction(), sg.metadata(),
                        sg.titleType(), sg.classes(), node.styles()));
            }
        }
    }

    /** As in Mermaid, the default styles reach every edge, also later ones, and precede its own. */
    private void applyLinkStyles() {
        for (int k = 0; k < edges.size(); k++) {
            List<String> own = linkStyles.getOrDefault(k, List.of());
            if (own.isEmpty() && defaultLinkStyle.isEmpty()) {
                continue;
            }
            List<String> styles = defaultLinkStyle;
            if (!own.isEmpty()) {
                styles = new ArrayList<>(defaultLinkStyle);
                styles.addAll(own);
            }
            FlowEdge edge = edges.get(k);
            edges.set(k, new FlowEdge(edge.id(), edge.from(), edge.to(), edge.stroke(), edge.startHead(),
                    edge.endHead(), edge.length(), edge.label(), edge.metadata(), edge.labelType(),
                    edge.classes(), styles));
        }
    }

    /** The default curve of {@code linkStyle} reaches every edge without one, also later edges. */
    private void applyDefaultCurve() {
        if (defaultCurve.isEmpty()) {
            return;
        }
        for (int k = 0; k < edges.size(); k++) {
            if (!edges.get(k).metadata().containsKey("curve")) {
                setCurve(k, defaultCurve.get());
            }
        }
    }

    private void setCurve(int k, String curve) {
        FlowEdge edge = edges.get(k);
        // An index list can repeat an edge thousands of times; copy its metadata only on a change.
        if (curve.equals(edge.metadata().get("curve"))) {
            return;
        }
        Map<String, String> data = new LinkedHashMap<>(edge.metadata());
        data.put("curve", curve);
        edges.set(k, new FlowEdge(edge.id(), edge.from(), edge.to(), edge.stroke(), edge.startHead(),
                edge.endHead(), edge.length(), edge.label(), data, edge.labelType(),
                edge.classes(), edge.styles()));
    }

    /**
     * Ids can be reopened, so subgraphs may end up containing each other. As Mermaid does, the subgraphs
     * are visited from last to first and a membership that would close a cycle is skipped.
     *
     * @return the containing subgraph of every contained subgraph, by id
     */
    private Map<String, String> breakContainmentCycles() {
        Set<String> ids = new HashSet<>();
        for (FlowSubgraph sg : subgraphs) {
            ids.add(sg.id());
        }
        Map<String, String> parents = new HashMap<>();
        for (int k = subgraphs.size() - 1; k >= 0; k--) {
            FlowSubgraph sg = subgraphs.get(k);
            List<String> members = new ArrayList<>(sg.members().size());
            for (String member : sg.members()) {
                if (!ids.contains(member)) {
                    members.add(member);
                } else if (!isSelfOrAncestor(member, sg.id(), parents)) {
                    parents.put(member, sg.id());
                    members.add(member);
                }
            }
            if (members.size() != sg.members().size()) {
                subgraphs.set(k, new FlowSubgraph(sg.id(), sg.title(), members, sg.direction(), sg.metadata(),
                        sg.titleType(), sg.classes()));
            }
        }
        return parents;
    }

    /**
     * Reopened ids can chain blocks deeper than they were ever open at once, and later stages recurse over
     * the containment. Each walk up stops at the limit.
     */
    private void checkDepth(Map<String, String> parents) {
        for (FlowSubgraph sg : subgraphs) {
            int depth = 0;
            for (String current = sg.id(); current != null; current = parents.get(current)) {
                if (++depth > maxDepth) {
                    throw new LimitException("subgraph depth", maxDepth, depth);
                }
            }
        }
    }

    private static boolean isSelfOrAncestor(String candidate, String id, Map<String, String> parents) {
        for (String current = id; current != null; current = parents.get(current)) {
            if (current.equals(candidate)) {
                return true;
            }
        }
        return false;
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

    /** Splits at the semicolons that separate statements; comments are already cut off. */
    private static List<String> splitStatements(String line) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        for (int end : FlowchartParser.separators(line)) {
            parts.add(line.substring(start, end));
            start = end + 1;
        }
        parts.add(line.substring(start));
        return parts;
    }

    /** Returns whether a statement declares nodes or edges: it is not blank and has no leading keyword. */
    static boolean isNodeStatement(String statement) {
        String s = statement.strip();
        if (s.isEmpty() || s.equals("end") || s.equals("subgraph")) {
            return false;
        }
        for (String keyword : KEYWORDS) {
            if (startsWithKeyword(s, keyword)) {
                return false;
            }
        }
        return true;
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
        if (startsWithKeyword(stripped, "direction")) {
            String word = stripped.substring("direction".length()).strip();
            if (!open.isEmpty()) {
                setDirection(word);
                return;
            }
            // Mermaid ignores it outside a subgraph; anything else is read as a node named "direction".
            if (parseDirection(word).isPresent()) {
                return;
            }
        }
        if (startsWithKeyword(stripped, "classDef")) {
            classDef(stripped.substring("classDef".length()).strip());
            return;
        }
        if (startsWithKeyword(stripped, "class")) {
            classStatement(stripped.substring("class".length()).strip());
            return;
        }
        if (startsWithKeyword(stripped, "style")) {
            styleStatement(stripped.substring("style".length()).strip());
            return;
        }
        if (startsWithKeyword(stripped, "linkStyle")) {
            linkStyle(stripped.substring("linkStyle".length()).strip());
            return;
        }
        if (startsWithKeyword(stripped, "click")) {
            clickStatement(stripped.substring("click".length()).strip());
            return;
        }
        if (subgraphMetadata(stripped) || edgeMetadata(stripped)) {
            return;
        }
        List<String> left = group();
        skipSpaces();
        while (pos < text.length()) {
            EdgeLink link;
            String label;
            LabelType labelType;
            String linkId = linkId();
            int end = EdgeLink.matchLink(text, pos, null);
            if (end >= 0) {
                link = EdgeLink.fromToken(text.substring(pos, end).strip());
                pos = end;
                skipSpaces();
                Labels piped = pipeLabel();
                label = piped.text();
                labelType = piped.type();
            } else {
                int open = EdgeLink.matchStart(text, pos);
                if (open < 0) {
                    throw error("unsupported statement '" + text.strip() + "'");
                }
                int[] closeAt = inlineTextEnd(open, EdgeLink.startKind(text, pos));
                link = EdgeLink.fromParts(text.substring(pos, open).strip(),
                        text.substring(closeAt[0], closeAt[1]).strip());
                Labels inline = Labels.of(text.substring(open, closeAt[0]).strip());
                label = inline.text();
                labelType = inline.type();
                pos = closeAt[1];
            }
            skipSpaces();
            List<String> right = group();
            for (String from : left) {
                for (String to : right) {
                    // As in Mermaid's addLink, the id belongs to the last source and first target.
                    boolean carriesId = from.equals(left.get(left.size() - 1)) && to.equals(right.get(0));
                    addEdge(from, to, link, label, labelType, carriesId ? linkId : "");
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

    /**
     * Handles {@code id@{ view: collapsed }} for a closed subgraph: the pairs are merged into it,
     * the first value of a key wins, and no node is created. Checked before edge ids, as in Mermaid.
     */
    private boolean subgraphMetadata(String stripped) {
        int at = stripped.indexOf("@{");
        if (at <= 0 || !stripped.endsWith("}")) {
            return false;
        }
        String id = stripped.substring(0, at).strip();
        for (int k = 0; k < subgraphs.size(); k++) {
            FlowSubgraph sg = subgraphs.get(k);
            if (sg.id().equals(id)) {
                Map<String, String> data = new LinkedHashMap<>(metadataPairs(
                        stripped.substring(at + 2, stripped.length() - 1)));
                data.putAll(sg.metadata());
                subgraphs.set(k, new FlowSubgraph(sg.id(), sg.title(), sg.members(), sg.direction(), data, sg.titleType(),
                        sg.classes()));
                // Mermaid counts the id itself as a node mention, but not its metadata.
                vertexCounter++;
                return true;
            }
        }
        return false;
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
                        edge.startHead(), edge.endHead(), edge.length(), edge.label(), data,
                        edge.labelType(), edge.classes(), edge.styles()));
                return true;
            }
        }
        return false;
    }

    /**
     * Splits {@code key: value, key: value} outside quotes. As in YAML, a single quote opens a
     * string only at the start of a value, so that of {@code it's} is literal.
     */
    private static Map<String, String> metadataPairs(String body) {
        Map<String, String> result = new LinkedHashMap<>();
        StringBuilder cur = new StringBuilder();
        char quote = 0;
        boolean inValue = false;
        boolean valueStart = false;
        for (int k = 0; k <= body.length(); k++) {
            char c = k < body.length() ? body.charAt(k) : ',';
            if (c == ',' && quote == 0) {
                putPair(result, cur.toString());
                cur.setLength(0);
                inValue = false;
                valueStart = false;
                continue;
            }
            cur.append(c);
            if (quote == '\'' && body.startsWith("''", k)) {
                cur.append('\'');
                k++;
            } else if (quote != 0) {
                quote = c == quote ? 0 : quote;
            } else if (c == '"' || c == '\'' && valueStart) {
                quote = c;
                valueStart = false;
            } else if (c == ':' && !inValue) {
                inValue = true;
                valueStart = true;
            } else if (!Character.isWhitespace(c)) {
                valueStart = false;
            }
        }
        return result;
    }

    private static void putPair(Map<String, String> result, String pair) {
        int colon = pair.indexOf(':');
        if (colon <= 0) {
            return;
        }
        String value = pair.substring(colon + 1).strip();
        boolean singleQuoted = value.length() >= 2 && value.startsWith("'") && value.endsWith("'");
        result.put(pair.substring(0, colon).strip(), singleQuoted
                ? value.substring(1, value.length() - 1).replace("''", "'")
                : Labels.of(value).text());
    }

    /** Handles {@code classDef a,b fill:#f9f,stroke:#333}; {@code \,} keeps a comma in a value. */
    private void classDef(String rest) {
        String[] parts = splitWord(rest);
        if (parts[0].isEmpty() || parts[1].isEmpty()) {
            throw error("expected 'classDef <name> <styles>'");
        }
        List<String> styles = styleList(parts[1], true);
        for (String id : parts[0].split(",")) {
            if (id.isEmpty()) {
                continue;
            }
            ClassDef old = classDefs.get(id);
            List<String> all = new ArrayList<>(old == null ? List.of() : old.styles());
            List<String> textStyles = new ArrayList<>(old == null ? List.of() : old.textStyles());
            for (String style : styles) {
                if (style.contains("color")) {
                    textStyles.add(style.replace("fill", "bgFill"));
                }
                all.add(style);
            }
            classDefs.put(id, new ClassDef(id, all, textStyles));
        }
    }

    /** Handles {@code class A,B name}; ids that are not nodes yet are ignored, as in Mermaid. */
    private void classStatement(String rest) {
        String[] parts = splitWord(rest);
        if (parts[0].isEmpty() || parts[1].isEmpty() || hasWhitespace(parts[1])) {
            throw error("expected 'class <ids> <name>'");
        }
        for (String id : parts[0].split(",")) {
            addClass(id, parts[1]);
        }
    }

    /** Handles {@code style A fill:#f9f,stroke:#333}; an unknown node is created. */
    private void styleStatement(String rest) {
        String[] parts = splitWord(rest);
        if (parts[0].isEmpty() || parts[1].isEmpty()) {
            throw error("expected 'style <id> <styles>'");
        }
        FlowNode node = nodes.get(parts[0]);
        if (node == null) {
            if (nodes.size() >= maxNodes) {
                throw new LimitException("nodes", maxNodes, maxNodes + 1);
            }
            node = new FlowNode(parts[0]).withDomNumber(vertexCounter);
        }
        vertexCounter++;
        List<String> styles = new ArrayList<>(node.styles());
        styles.addAll(styleList(parts[1], false));
        nodes.put(node.id(), new FlowNode(node.id(), node.shape(), node.label(), node.classes(), styles, node.link(),
                node.tooltip(), node.metadata(), node.labelType(), node.domNumber()));
    }

    /**
     * Handles {@code linkStyle default|0,1 [interpolate name] styles}. The name sets the curve of the
     * listed edges as {@code e1@{ curve: name }} does, so the later statement wins; the default curve is
     * for edges without one. Styles may only be left out after a curve.
     */
    private void linkStyle(String rest) {
        String[] parts = splitWord(rest);
        String body = parts[1];
        String[] first = splitWord(body);
        Optional<String> curve = Optional.empty();
        if (first[0].equals("interpolate")) {
            String[] name = splitWord(first[1]);
            body = name[1];
            curve = Optional.of(name[0]).filter(word -> !word.isEmpty());
        }
        List<String> styles = styleList(body, false);
        if (styles.isEmpty() && (curve.isEmpty() || !body.isEmpty())) {
            throw error("expected 'linkStyle <default|indices> <styles>'");
        }
        if (styles.size() > MAX_LINK_STYLES) {
            throw new LimitException("link styles", MAX_LINK_STYLES, styles.size());
        }
        if (parts[0].equals("default")) {
            if (curve.isPresent()) {
                defaultCurve = curve;
            }
            if (!styles.isEmpty()) {
                defaultLinkStyle = List.copyOf(styles);
            }
            return;
        }
        // Mermaid adds fill:none unless a declaration starts with "fill", spaces after a comma included.
        if (!styles.isEmpty() && !body.startsWith("fill") && !body.contains(",fill")) {
            styles.add("fill:none");
        }
        List<String> own = List.copyOf(styles);
        for (String index : parts[0].split(",", -1)) {
            int edge = edgeIndex(index);
            if (!own.isEmpty()) {
                linkStyles.put(edge, own);
            }
            curve.ifPresent(name -> setCurve(edge, name));
        }
    }

    /** Parses the index of an edge declared so far; stops early, so long digit runs cannot overflow. */
    private int edgeIndex(String digits) {
        long value = 0;
        for (int k = 0; k < digits.length(); k++) {
            char c = digits.charAt(k);
            if (c < '0' || c > '9') {
                throw error("invalid linkStyle index '" + digits + "'");
            }
            value = value * 10 + (c - '0');
            if (value >= edges.size()) {
                throw error("linkStyle index " + digits + " is out of range, edges so far: " + edges.size());
            }
        }
        if (digits.isEmpty()) {
            throw error("expected a linkStyle index");
        }
        return (int) value;
    }

    /** Handles {@code click A href "url" "tip" _blank} and callback forms; unknown nodes are ignored. */
    private void clickStatement(String rest) {
        String[] parts = splitWord(rest);
        ClickStatement click;
        try {
            click = ClickStatement.parse(parts[1]);
        } catch (IllegalArgumentException e) {
            throw error(e.getMessage());
        }
        if (parts[0].isEmpty()) {
            throw error("expected 'click <ids> ...'");
        }
        for (String id : parts[0].split(",")) {
            FlowNode node = nodes.get(id);
            if (node != null) {
                nodes.put(id, node.withClick(Optional.of(click.link()), click.tooltip()));
            }
        }
    }

    private void addClass(String id, String name) {
        for (int k = 0; k < edges.size(); k++) {
            FlowEdge edge = edges.get(k);
            if (edge.id().equals(id)) {
                List<String> classes = new ArrayList<>(edge.classes());
                classes.add(name);
                edges.set(k, new FlowEdge(edge.id(), edge.from(), edge.to(), edge.stroke(),
                        edge.startHead(), edge.endHead(), edge.length(), edge.label(), edge.metadata(),
                        edge.labelType(), classes, edge.styles()));
                return;
            }
        }
        for (int k = 0; k < subgraphs.size(); k++) {
            FlowSubgraph sg = subgraphs.get(k);
            if (sg.id().equals(id)) {
                List<String> classes = new ArrayList<>(sg.classes());
                classes.add(name);
                subgraphs.set(k, new FlowSubgraph(sg.id(), sg.title(), sg.members(), sg.direction(),
                        sg.metadata(), sg.titleType(), classes));
                return;
            }
        }
        FlowNode node = nodes.get(id);
        if (node != null) {
            List<String> classes = new ArrayList<>(node.classes());
            classes.add(name);
            nodes.put(id, new FlowNode(id, node.shape(), node.label(), classes, node.styles(), node.link(),
                    node.tooltip(), node.metadata(), node.labelType(), node.domNumber()));
        }
    }

    /** Splits off the first whitespace-delimited word; the second element is the stripped rest. */
    private static String[] splitWord(String s) {
        int e = 0;
        while (e < s.length() && !Character.isWhitespace(s.charAt(e))) {
            e++;
        }
        return new String[] {s.substring(0, e), s.substring(e).strip()};
    }

    /** Splits style declarations at commas, honouring {@code \,} when {@code escapes} is set. */
    private static List<String> styleList(String body, boolean escapes) {
        List<String> result = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int k = 0; k <= body.length(); k++) {
            char c = k < body.length() ? body.charAt(k) : ',';
            if (escapes && c == '\\' && k + 1 < body.length() && body.charAt(k + 1) == ',') {
                cur.append(',');
                k++;
            } else if (c == ',') {
                String piece = cur.toString().strip();
                if (!piece.isEmpty()) {
                    result.add(piece);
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
            throw new LimitException("subgraphs", maxSubgraphs, maxSubgraphs + 1);
        }
        if (open.size() >= maxDepth) {
            throw new LimitException("subgraph depth", maxDepth, open.size() + 1);
        }
        String id;
        String title;
        Labels parsed;
        int bracket = header.indexOf('[');
        if (bracket > 0 && header.endsWith("]")) {
            id = Labels.of(header.substring(0, bracket).strip()).text();
            parsed = Labels.of(header.substring(bracket + 1, header.length() - 1).strip());
            title = parsed.text();
        } else {
            parsed = Labels.of(header);
            title = parsed.text();
            id = title;
        }
        boolean bare = !(bracket > 0 && header.endsWith("]"));
        if (header.isEmpty() || id.isEmpty() || (bare && id.equals(title) && hasWhitespace(id))) {
            // Mermaid's counter advances at every subgraph end, explicit ids included.
            id = null;
        }
        Frame frame = new Frame(id, title, parsed.type(), lineNo);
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
        Direction d = parseDirection(word).orElseThrow(() -> error("unknown direction '" + word + "'"));
        open.peek().direction = Optional.of(d);
    }

    private static Optional<Direction> parseDirection(String word) {
        return Optional.ofNullable(switch (word) {
            case "TB", "TD" -> Direction.TB;
            case "BT" -> Direction.BT;
            case "LR" -> Direction.LR;
            case "RL" -> Direction.RL;
            default -> null;
        });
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
            subgraphs.add(new FlowSubgraph(id, frame.title, members, frame.direction, Map.of(),
                    frame.titleType));
        } else {
            // A repeated id merges its members into the first declaration.
            members.addAll(0, existing.members());
            subgraphs.set(at, new FlowSubgraph(id, existing.title(), members, existing.direction(),
                    existing.metadata(), existing.titleType(), existing.classes()));
        }
        if (!open.isEmpty()) {
            open.peek().members.add(id);
        }
    }

    /** Finds the closing operator after inline text; returns its start and end indexes. */
    private int[] inlineTextEnd(int from, EdgeLink.Kind kind) {
        for (int q = afterQuoted(from, "unterminated edge text"); q < text.length(); q++) {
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

    /**
     * Returns where to look for the delimiter that ends an edge label starting at {@code from}: after
     * the closing quote if the label is quoted, because delimiters inside quotes belong to the text.
     * As in Mermaid's grammar, only a quote at the start of the label opens such a string.
     */
    private int afterQuoted(int from, String unterminated) {
        int q = from;
        while (q < text.length() && Character.isWhitespace(text.charAt(q))) {
            q++;
        }
        if (q >= text.length() || text.charAt(q) != '"') {
            return from;
        }
        int close = text.indexOf('"', q + 1);
        if (close < 0) {
            throw error(unterminated);
        }
        return close + 1;
    }

    private Labels pipeLabel() {
        if (pos >= text.length() || text.charAt(pos) != '|') {
            return new Labels("", LabelType.TEXT);
        }
        int close = text.indexOf('|', afterQuoted(pos + 1, "unterminated edge label"));
        if (close < 0) {
            throw error("unterminated edge label");
        }
        Labels label = Labels.of(text.substring(pos + 1, close).strip());
        pos = close + 1;
        skipSpaces();
        return label;
    }

    /** Reads {@code A & B & C} and registers the nodes. */
    private List<String> group() {
        List<String> group = new ArrayList<>();
        boolean previousBlock = false;
        while (true) {
            skipSpaces();
            String id = id();
            if (id.isEmpty()) {
                throw error("expected a node id in '" + text.strip() + "'");
            }
            boolean block = declare(id);
            // Mermaid counts a @{ } block only after it has read the next node of the group.
            if (previousBlock) {
                vertexCounter++;
            }
            if (text.startsWith(":::", pos)) {
                pos += 3;
                String name = id();
                if (name.isEmpty()) {
                    throw error("expected a class name after ':::'");
                }
                addClass(id, name);
                block |= metadataAfterClass(id);
            }
            if (!open.isEmpty()) {
                open.peek().members.add(id);
            }
            group.add(id);
            previousBlock = block;
            skipSpaces();
            if (pos < text.length() && text.charAt(pos) == '&') {
                pos++;
            } else {
                if (previousBlock) {
                    vertexCounter++;
                }
                return group;
            }
        }
    }

    /** Mermaid's grammar also allows {@code @{ ... }} after a class name, but no brackets there. */
    private boolean metadataAfterClass(String id) {
        int at = pos;
        while (at < text.length() && (text.charAt(at) == ' ' || text.charAt(at) == '\t')) {
            at++;
        }
        if (!text.startsWith("@{", at)) {
            return false;
        }
        NodeShapes.Match meta = NodeShapes.match(text, at);
        if (meta == null) {
            return false;
        }
        nodes.put(id, NodeShapes.apply(nodes.get(id), id, meta));
        pos = meta.end();
        return true;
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
        if (c == ':') {
            return !text.startsWith(":::", i);
        }
        return Character.isLetterOrDigit(c) || "_./#*'+!?$%\\,".indexOf(c) >= 0;
    }

    private void skipSpaces() {
        while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
    }

    /**
     * Registers a node mention, reading its optional shape and label; a later shaped declaration redefines
     * the node. Returns whether it had a {@code @{ ... }} block, which the caller still has to count.
     */
    private boolean declare(String id) {
        NodeShapes.Match shape = NodeShapes.match(text, pos);
        FlowNode node;
        if (shape == null) {
            node = new FlowNode(id);
        } else {
            node = NodeShapes.apply(nodes.get(id), id, shape);
            pos = shape.end();
        }
        int number = vertexCounter++;
        if (!nodes.containsKey(id)) {
            nodes.put(id, node.withDomNumber(number));
            if (nodes.size() > maxNodes) {
                throw new LimitException("nodes", maxNodes, maxNodes + 1);
            }
        } else if (shape != null) {
            nodes.put(id, node);
        }
        return shape != null && shape.block();
    }

    private void addEdge(String from, String to, EdgeLink link, String label, LabelType labelType,
            String linkId) {
        if (edges.size() >= maxEdges) {
            throw new LimitException("edges", maxEdges, maxEdges + 1);
        }
        int existing = pairCounts.merge(from + '\0' + to, 1, Integer::sum) - 1;
        int counter = existing == 0 ? 0 : existing + 1;
        String id = "L_" + from + "_" + to + "_" + counter;
        if (!linkId.isEmpty() && edges.stream().noneMatch(e -> e.id().equals(linkId))) {
            id = linkId;
        }
        edges.add(new FlowEdge(id, from, to, link.stroke(), link.startHead(), link.endHead(),
                link.length(), trimLikeJavaScript(label), Map.of(), labelType));
    }

    // Mermaid trims edge labels with JavaScript's trim(), which unlike strip() also removes no-break spaces.
    private static String trimLikeJavaScript(String s) {
        int start = 0;
        int end = s.length();
        while (start < end && isJavaScriptSpace(s.charAt(start))) {
            start++;
        }
        while (end > start && isJavaScriptSpace(s.charAt(end - 1))) {
            end--;
        }
        return s.substring(start, end);
    }

    private static boolean isJavaScriptSpace(char c) {
        return c >= '\t' && c <= '\r' || c == '\u2028' || c == '\u2029' || c == '\ufeff'
                || Character.getType(c) == Character.SPACE_SEPARATOR;
    }

    private ParseException error(String message) {
        return new ParseException("Line " + lineNo + ": " + message);
    }
}
