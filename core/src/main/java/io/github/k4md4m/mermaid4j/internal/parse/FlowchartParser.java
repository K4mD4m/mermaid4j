// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.FlowchartConfig;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Parses the flowchart header, optional front matter title, init directives, comments, node declarations
 * and edges.
 * Linear scanning only; input size and node count are bounded.
 */
public final class FlowchartParser {

    private static final String ELK_KEYWORD = "flowchart-elk";

    /** Maximum number of subgraphs. */
    static final int MAX_SUBGRAPHS = 1_000;

    private FlowchartParser() {
    }

    /**
     * Parses a flowchart definition.
     *
     * @param source the Mermaid source
     * @return the parsed chart
     * @throws ParseException if the source is malformed or exceeds a limit
     */
    public static Flowchart parse(String source) {
        return parse(source, ParseLimits.DEFAULTS);
    }

    /**
     * Parses a flowchart definition under the given limits.
     *
     * @param source the Mermaid source
     * @param limits the input limits to enforce while parsing
     * @return the parsed chart
     * @throws ParseException if the source is malformed; {@link LimitException} if a limit is exceeded
     */
    public static Flowchart parse(String source, ParseLimits limits) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(limits, "limits");
        if (source.length() > limits.maxTextSize()) {
            throw new LimitException("text size", limits.maxTextSize(), source.length());
        }
        String[] lines = source.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int i = 0;
        while (i < lines.length && isBlank(lines[i])) {
            i++;
        }
        Optional<String> title = Optional.empty();
        InitDirective.Settings frontMatter = InitDirective.Settings.NONE;
        if (i < lines.length && lines[i].strip().equals("---")) {
            int end = i + 1;
            while (end < lines.length && !lines[end].strip().equals("---")) {
                end++;
            }
            if (end == lines.length) {
                throw new ParseException("Unterminated front matter starting at line " + (i + 1));
            }
            title = frontMatterTitle(lines, i + 1, end);
            frontMatter = frontMatterConfig(lines, i + 1, end);
            Arrays.fill(lines, i, end + 1, "");
        }
        // Front matter is blanked first: Mermaid looks for directives only outside it.
        InitDirective.Result directives = InitDirective.read(String.join("\n", lines));
        lines = directives.text().split("\n", -1);
        // As in Mermaid's preprocessDiagram, a directive overrides the front matter.
        FlowchartConfig config = frontMatter.overriddenBy(directives.settings()).toConfig();
        while (i < lines.length && isBlank(lines[i])) {
            i++;
        }
        if (i == lines.length) {
            throw new ParseException("Missing flowchart header");
        }
        int headerLine = i;
        String rest = parseHeader(lines[i], headerLine + 1);
        Direction direction = headerDirection(lines[i]);
        if (headerKeyword(lines[i].strip()).equals(ELK_KEYWORD)) {
            // As in Mermaid's detector, the keyword wins over a configured layout.
            config = new FlowchartConfig(config.look(), "elk", config.theme(), config.htmlLabels(),
                    config.nodeSpacing(), config.rankSpacing(), config.curve(), config.diagramPadding());
        }
        StatementParser statements = new StatementParser(limits.maxNodes(), limits.maxEdges(), MAX_SUBGRAPHS,
                limits.maxSubgraphDepth());
        // What follows the direction belongs to the body, so that it can be continued as well.
        lines[headerLine] = rest;
        readBody(statements, lines, headerLine);
        statements.finish();
        return new Flowchart(direction, title, config, statements.nodes(), statements.edges(),
                statements.subgraphs(), statements.classDefs());
    }

    /**
     * Feeds the body to the statement parser. A physical line that ends inside an open double-quoted string,
     * label bracket, flag label, {@code |...|} edge label or inline edge text is joined with the following
     * lines, so these may span lines; the scan state is carried along. A semicolon on an appended line ends
     * the joined text, so that what follows keeps its own line number. As Mermaid's link tokens take in the
     * surrounding line breaks, a node or edge statement is also joined with the next one, across blank and
     * comment lines, when it ends with an operator or the next one starts with an operator. Each line is
     * scanned a bounded number of times.
     */
    private static void readBody(StatementParser statements, String[] lines, int headerLine) {
        StringBuilder pending = new StringBuilder();
        int pendingLine = 0;
        boolean joinable = false;
        boolean awaitsNode = false;
        for (int i = headerLine; i < lines.length; i++) {
            int start = i;
            String text = lines[i];
            LineScan scan = new LineScan();
            scan.feed(text);
            int comment = scan.comment;
            if (scan.isOpen()) {
                StringBuilder joined = new StringBuilder(text);
                while (scan.isOpen()) {
                    if (++i == lines.length) {
                        throw new ParseException("Line " + (start + 1) + ": " + scan.unclosed());
                    }
                    // As in Mermaid, a comment line inside a label is dropped.
                    if (!scan.quoted && lines[i].stripLeading().startsWith("%%")) {
                        continue;
                    }
                    int cut = scan.feed(lines[i]);
                    joined.append('\n');
                    comment = cut < 0 && scan.comment >= 0 ? joined.length() + scan.comment : -1;
                    if (cut >= 0) {
                        joined.append(lines[i], 0, cut);
                        // The rest is read next, as a line of its own.
                        lines[i] = lines[i].substring(cut);
                        i--;
                        break;
                    }
                    joined.append(lines[i]);
                }
                text = joined.toString();
            }
            String code = text.substring(0, comment < 0 ? text.length() : comment).stripTrailing();
            if (code.isEmpty()) {
                continue;
            }
            List<Integer> separators = separators(code);
            int first = separators.isEmpty() ? -1 : separators.get(0);
            boolean continues = joinable && (awaitsNode
                    ? StatementParser.isNodeStatement(first < 0 ? code : code.substring(0, first))
                    : startsWithOperator(code.stripLeading()));
            if (continues && first < 0) {
                pending.append(' ').append(code);
            } else {
                String fresh = code;
                if (continues) {
                    // Only the text up to the first semicolon belongs to the statement begun earlier.
                    pending.append(' ').append(code, 0, first);
                    fresh = code.substring(first + 1);
                }
                statements.read(pending.toString(), pendingLine);
                pending.setLength(0);
                pending.append(fresh);
                pendingLine = start + 1;
            }
            int last = separators.isEmpty() ? -1 : separators.get(separators.size() - 1);
            // A continuation without a semicolon is still the same node or edge statement.
            joinable = continues && last < 0 || StatementParser.isNodeStatement(code.substring(last + 1));
            awaitsNode = joinable && endsWithOperator(code);
        }
        statements.read(pending.toString(), pendingLine);
    }

    /** Returns the indexes of the semicolons that separate statements, in order. */
    static List<Integer> separators(String code) {
        LineScan scan = new LineScan();
        scan.feed(code);
        return scan.separators;
    }

    /**
     * Returns whether a continuation line starts with an operator. A leading {@code x} or {@code o}
     * is read as a node id, not as the head of an operator.
     */
    private static boolean startsWithOperator(String s) {
        return !s.startsWith("x") && !s.startsWith("o")
                && (EdgeLink.matchLink(s, 0, null) >= 0 || EdgeLink.matchStart(s, 0) >= 0);
    }

    /** Returns whether the text ends with a complete operator. */
    private static boolean endsWithOperator(String s) {
        for (int k = 0; k < s.length(); k++) {
            if (EdgeLink.matchLink(s, k, null) == s.length()) {
                return true;
            }
            // A match that fails at the start of a run also fails inside it, which keeps this linear.
            char c = s.charAt(k);
            while ("-=.~".indexOf(c) >= 0 && k + 1 < s.length() && s.charAt(k + 1) == c) {
                k++;
            }
        }
        return false;
    }

    private static boolean isBlank(String line) {
        return line.isBlank() || line.stripLeading().startsWith("%%");
    }

    private static Optional<String> frontMatterTitle(String[] lines, int from, int to) {
        for (int k = from; k < to; k++) {
            Optional<YamlEntry> entry = topLevelEntry(lines[k]);
            if (entry.isPresent() && entry.get().key().equals("title")) {
                return entry.map(YamlEntry::value).filter(value -> !value.isEmpty());
            }
        }
        return Optional.empty();
    }

    /** Reads the keys of the {@code config:} mapping that matter; unknown keys are ignored. */
    private static InitDirective.Settings frontMatterConfig(String[] lines, int from, int to) {
        String look = null;
        String layout = null;
        String theme = null;
        Boolean top = null;
        Boolean nested = null;
        Integer nodeSpacing = null;
        Integer rankSpacing = null;
        String curve = null;
        Double diagramPadding = null;
        String sectionLook = null;
        String sectionLayout = null;
        String sectionTheme = null;
        int k = from;
        while (k < to && !opensConfig(lines[k])) {
            k++;
        }
        if (k < to) {
            String raw = topLevelEntry(lines[k]).orElseThrow().raw();
            if (raw.startsWith("{")) {
                return flowConfig(FlowMapping.read(raw));
            }
        }
        boolean inFlowchart = false;
        int flowchartIndent = 0;
        // Only keys as deep as the first one of their mapping belong to it; -1 until that one is seen.
        int configKeyIndent = -1;
        int flowchartKeyIndent = -1;
        for (k++; k < to; k++) {
            String line = lines[k];
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) {
                continue;
            }
            int indent = line.length() - line.stripLeading().length();
            if (indent == 0) {
                break;
            }
            if (inFlowchart && indent <= flowchartIndent) {
                inFlowchart = false;
            }
            Optional<YamlEntry> entry = yamlEntry(text);
            if (entry.isEmpty()) {
                continue;
            }
            if (inFlowchart) {
                flowchartKeyIndent = flowchartKeyIndent < 0 ? indent : flowchartKeyIndent;
            } else {
                configKeyIndent = configKeyIndent < 0 ? indent : configKeyIndent;
            }
            if (indent != (inFlowchart ? flowchartKeyIndent : configKeyIndent)) {
                continue;
            }
            String key = entry.get().key();
            String value = entry.get().value();
            if (!inFlowchart && key.equals("flowchart") && value.isEmpty()) {
                inFlowchart = true;
                flowchartIndent = indent;
                flowchartKeyIndent = -1;
            } else if (inFlowchart) {
                if (key.equals("htmlLabels")) {
                    nested = parseBool(value);
                } else if (key.equals("nodeSpacing")) {
                    nodeSpacing = blockSpacing(entry.get());
                } else if (key.equals("rankSpacing")) {
                    rankSpacing = blockSpacing(entry.get());
                } else if (key.equals("curve")) {
                    curve = value;
                } else if (key.equals("diagramPadding")) {
                    diagramPadding = InitDirective.padding(value);
                } else if (key.equals("look")) {
                    sectionLook = value;
                } else if (key.equals("layout")) {
                    sectionLayout = value;
                } else if (key.equals("theme")) {
                    sectionTheme = value;
                }
            } else if (key.equals("flowchart") && entry.get().raw().startsWith("{")) {
                Map<String, Object> flow = FlowMapping.read(entry.get().raw());
                Boolean html = flowHtmlLabels(flow);
                Integer node = flowSpacing(flow, "nodeSpacing");
                Integer rank = flowSpacing(flow, "rankSpacing");
                nested = html != null ? html : nested;
                nodeSpacing = node != null ? node : nodeSpacing;
                rankSpacing = rank != null ? rank : rankSpacing;
                String name = flowString(flow, "curve");
                curve = name != null ? name : curve;
                Double padding = InitDirective.padding(flowString(flow, "diagramPadding"));
                diagramPadding = padding != null ? padding : diagramPadding;
                String flowLook = flowString(flow, "look");
                sectionLook = flowLook != null ? flowLook : sectionLook;
                String flowLayout = flowString(flow, "layout");
                sectionLayout = flowLayout != null ? flowLayout : sectionLayout;
                String flowTheme = flowString(flow, "theme");
                sectionTheme = flowTheme != null ? flowTheme : sectionTheme;
            } else if (key.equals("look")) {
                look = value;
            } else if (key.equals("layout")) {
                layout = value;
            } else if (key.equals("theme")) {
                theme = value;
            } else if (key.equals("htmlLabels")) {
                top = parseBool(value);
            }
        }
        return new InitDirective.Settings(look, layout, theme, top, nested, nodeSpacing, rankSpacing, curve,
                diagramPadding, sectionLook, sectionLayout, sectionTheme);
    }

    /** Returns the settings of a {@code config:} written as a flow mapping. */
    private static InitDirective.Settings flowConfig(Map<String, Object> config) {
        Map<?, ?> flowchart = config.get("flowchart") instanceof Map<?, ?> m ? m : Map.of();
        return new InitDirective.Settings(flowString(config, "look"), flowString(config, "layout"),
                flowString(config, "theme"), flowHtmlLabels(config), flowHtmlLabels(flowchart),
                flowSpacing(flowchart, "nodeSpacing"), flowSpacing(flowchart, "rankSpacing"),
                flowString(flowchart, "curve"), InitDirective.padding(flowString(flowchart, "diagramPadding")),
                flowString(flowchart, "look"), flowString(flowchart, "layout"), flowString(flowchart, "theme"));
    }

    private static String flowString(Map<?, ?> mapping, String key) {
        Object value = mapping.get(key);
        if (value instanceof Quoted quoted) {
            return quoted.text();
        }
        return value instanceof String plain ? plain : null;
    }

    /** A quoted number is a string and sets nothing. */
    private static Integer flowSpacing(Map<?, ?> mapping, String key) {
        return mapping.get(key) instanceof String plain ? InitDirective.spacing(InitDirective.plainNumber(plain)) : null;
    }

    private static Integer blockSpacing(YamlEntry entry) {
        boolean quoted = entry.raw().startsWith("\"") || entry.raw().startsWith("'");
        return quoted ? null : InitDirective.spacing(InitDirective.plainNumber(entry.value()));
    }

    private static Boolean flowHtmlLabels(Map<?, ?> mapping) {
        String value = flowString(mapping, "htmlLabels");
        return value == null ? null : parseBool(value);
    }

    private static Boolean parseBool(String value) {
        if (value.equals("true")) {
            return Boolean.TRUE;
        }
        return value.equals("false") ? Boolean.FALSE : null;
    }

    /** A quoted scalar of a flow mapping, kept apart from a plain one. */
    private record Quoted(String text) {
    }

    /**
     * A {@code key: value} line of the front matter. The value is without quotes and comment; {@code raw}
     * is the text after the colon as written, for flow mappings.
     */
    private record YamlEntry(String key, String value, String raw) {
    }

    private static boolean opensConfig(String line) {
        return topLevelEntry(line)
                .filter(e -> e.key().equals("config") && (e.value().isEmpty() || e.raw().startsWith("{")))
                .isPresent();
    }

    private static Optional<YamlEntry> topLevelEntry(String line) {
        boolean indented = !line.isEmpty() && Character.isWhitespace(line.charAt(0));
        return indented ? Optional.empty() : yamlEntry(line.strip());
    }

    /** Splits a stripped line at the colon after its key; empty if there is none. */
    private static Optional<YamlEntry> yamlEntry(String text) {
        int keyEnd = closingQuote(text, 0);
        int colon = text.indexOf(':', keyEnd + 1);
        if (colon < 0 || keyEnd > 0 && !text.substring(keyEnd + 1, colon).isBlank()) {
            return Optional.empty();
        }
        String key = keyEnd > 0 ? text.substring(1, keyEnd) : text.substring(0, colon).strip();
        String raw = text.substring(colon + 1).strip();
        return Optional.of(new YamlEntry(key, yamlValue(raw), raw));
    }

    /**
     * Reads a YAML scalar on one line. A quoted value ends at its closing quote if only a comment
     * follows, and is otherwise taken as written; an unquoted one ends where a comment starts.
     * The escapes of a quoted value are decoded.
     */
    private static String yamlValue(String text) {
        int end = closingQuote(text, 0);
        if (end > 0) {
            String rest = text.substring(end + 1).strip();
            return rest.isEmpty() || rest.startsWith("#")
                    ? YamlScalars.decode(text.substring(1, end), text.charAt(0)) : text;
        }
        for (int i = text.indexOf('#'); i >= 0; i = text.indexOf('#', i + 1)) {
            if (i == 0 || text.charAt(i - 1) == ' ' || text.charAt(i - 1) == '\t') {
                return text.substring(0, i).strip();
            }
        }
        return text;
    }

    /** Returns the index of the quote that closes a string starting at {@code from}, or -1. */
    private static int closingQuote(String text, int from) {
        if (from >= text.length() || text.charAt(from) != '"' && text.charAt(from) != '\'') {
            return -1;
        }
        char quote = text.charAt(from);
        for (int i = from + 1; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean doubled = quote == '\'' && i + 1 < text.length() && text.charAt(i + 1) == quote;
            if (quote == '"' && c == '\\' || c == quote && doubled) {
                i++;
            } else if (c == quote) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Reads a YAML flow mapping written on one line, such as {@code {layout: dagre}}. A plain scalar
     * becomes a string, a quoted one a {@link Quoted} with its escapes decoded, a nested
     * mapping a map, and a sequence an empty map, as no key uses one. One pass; nesting deeper than
     * {@link InitDirective#MAX_DEPTH} is rejected.
     */
    private static final class FlowMapping {

        private final String text;
        private int pos;

        private FlowMapping(String text) {
            this.text = text;
        }

        /**
         * Returns the mapping that {@code text} starts with, which only a comment may follow; an empty
         * one if the text is malformed.
         */
        static Map<String, Object> read(String text) {
            FlowMapping reader = new FlowMapping(text);
            try {
                Map<String, Object> map = reader.mapping(1);
                int end = reader.pos;
                reader.skipSpace();
                boolean done = reader.pos == text.length() || reader.pos > end && text.charAt(reader.pos) == '#';
                return done ? map : Map.of();
            } catch (IllegalArgumentException malformed) {
                return Map.of();
            }
        }

        private Map<String, Object> mapping(int depth) {
            Map<String, Object> map = new HashMap<>();
            expect('{');
            while (!skip('}')) {
                String key = scalar();
                if (skip(':')) {
                    skipSpace();
                    // A key without a value stands for null, which sets nothing.
                    if (peek() != ',' && peek() != '}') {
                        map.put(key, value(depth));
                    }
                }
                if (!skip(',')) {
                    expect('}');
                    break;
                }
            }
            return map;
        }

        private Object value(int depth) {
            skipSpace();
            char c = peek();
            if (c == '"' || c == '\'') {
                return new Quoted(scalar());
            }
            if (c != '{' && c != '[') {
                return scalar();
            }
            if (depth == InitDirective.MAX_DEPTH) {
                throw new IllegalArgumentException("nested too deeply");
            }
            if (c == '{') {
                return mapping(depth + 1);
            }
            pos++;
            while (!skip(']')) {
                value(depth + 1);
                if (!skip(',')) {
                    expect(']');
                    break;
                }
            }
            return Map.of();
        }

        /** Reads a quoted or plain scalar. */
        private String scalar() {
            skipSpace();
            int start = pos;
            char first = peek();
            if (first == '"' || first == '\'') {
                int end = closingQuote(text, start);
                if (end < 0) {
                    throw new IllegalArgumentException("unterminated string");
                }
                pos = end + 1;
                return YamlScalars.decode(text.substring(start + 1, end), first);
            }
            while (pos < text.length() && !endsPlain(pos)) {
                pos++;
            }
            if (pos == start) {
                throw new IllegalArgumentException("scalar expected");
            }
            return text.substring(start, pos).strip();
        }

        /** As in YAML, a colon ends a plain scalar only before a space or an indicator. */
        private boolean endsPlain(int at) {
            char c = text.charAt(at);
            if (c == ':') {
                return at + 1 == text.length() || " \t,[]{}".indexOf(text.charAt(at + 1)) >= 0;
            }
            // A comment here would leave the mapping unclosed.
            boolean comment = c == '#' && at > 0 && Character.isWhitespace(text.charAt(at - 1));
            return comment || ",[]{}".indexOf(c) >= 0;
        }

        private char peek() {
            if (pos >= text.length()) {
                throw new IllegalArgumentException("unexpected end");
            }
            return text.charAt(pos);
        }

        private void skipSpace() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }

        private boolean skip(char c) {
            skipSpace();
            if (pos < text.length() && text.charAt(pos) == c) {
                pos++;
                return true;
            }
            return false;
        }

        private void expect(char c) {
            if (!skip(c)) {
                throw new IllegalArgumentException("'" + c + "' expected");
            }
        }
    }

    /** Returns the header keyword that {@code s} starts with, or an empty string. */
    private static String headerKeyword(String s) {
        // The longer keyword comes first, since "flowchart" is its prefix.
        for (String keyword : new String[] {ELK_KEYWORD, "flowchart", "graph"}) {
            if (s.startsWith(keyword)) {
                return keyword;
            }
        }
        return "";
    }

    /** Returns the text after the direction on the header line. */
    private static String parseHeader(String line, int lineNo) {
        String s = line.strip();
        int len = headerKeyword(s).length();
        if (len == 0) {
            throw new ParseException("Line " + lineNo + ": expected 'flowchart' or 'graph'");
        }
        String after = s.substring(len);
        if (!after.isEmpty() && !Character.isWhitespace(after.charAt(0)) && after.charAt(0) != ';') {
            throw new ParseException("Line " + lineNo + ": expected 'flowchart' or 'graph'");
        }
        String trimmed = after.strip();
        String word = firstWord(trimmed);
        if (isDirection(word)) {
            return trimmed.substring(word.length());
        }
        if (!word.isEmpty() && !word.startsWith(";") && !word.startsWith("%%")) {
            // A word that is not a direction: only an error when it looks like one was intended.
            if (word.length() <= 2 && word.chars().allMatch(Character::isUpperCase)) {
                throw new ParseException("Line " + lineNo + ": unknown direction '" + word + "'");
            }
        }
        return trimmed;
    }

    private static Direction headerDirection(String line) {
        String s = line.strip();
        String after = s.substring(headerKeyword(s).length());
        String word = firstWord(after.strip());
        return isDirection(word) ? toDirection(word) : Direction.TB;
    }

    private static String firstWord(String s) {
        int e = 0;
        while (e < s.length() && !Character.isWhitespace(s.charAt(e)) && s.charAt(e) != ';') {
            e++;
        }
        return s.substring(0, e);
    }

    private static boolean isDirection(String w) {
        return switch (w) {
            case "TB", "TD", "BT", "LR", "RL", "BR", ">", "<", "^", "v" -> true;
            default -> false;
        };
    }

    private static Direction toDirection(String w) {
        return switch (w) {
            case "BT", "^" -> Direction.BT;
            case "LR", ">" -> Direction.LR;
            case "RL", "<" -> Direction.RL;
            default -> Direction.TB;
        };
    }

    /**
     * Tracks what is still open at the end of a line: a double-quoted string, the brackets of a label, a flag
     * label, a pipe edge label or inline edge text. Brackets count only where {@link StatementParser} reads a
     * label, so they are ignored in inline edge text, in {@code @{ }} metadata and in style and click
     * statements.
     */
    private static final class LineScan {

        /** What the current statement is, as far as joining lines is concerned. */
        private enum Statement { UNKNOWN, NODES, SUBGRAPH, OTHER }

        private static final List<String> UNJOINED = List.of("style", "classDef", "class", "linkStyle", "click");

        boolean quoted;
        /** The indexes of the statement separators of the lines scanned so far, each within its line. */
        final List<Integer> separators = new ArrayList<>();
        /** Where the comment of the last scanned line starts, or -1. */
        int comment;
        private Statement statement = Statement.UNKNOWN;
        private int depth;
        private boolean pipe;
        private boolean flag;
        private EdgeLink.Kind inline;
        /** The quotes of the open {@code @{ }} metadata, or null outside metadata. */
        private NodeShapes.QuoteScan metadata;
        private boolean hasTitle;

        boolean isOpen() {
            return quoted || depth > 0 || pipe || flag || inline != null;
        }

        /** Names what is still open, for the error at the end of the input. */
        String unclosed() {
            if (quoted) {
                return "unterminated string";
            }
            return inline != null ? "unterminated edge text" : "unclosed label";
        }

        /** A {@code %%} inside a label or edge text is part of that text. */
        private boolean inText() {
            return depth > 0 || pipe || flag || inline != null || metadata != null;
        }

        /** Scans one line; returns the index after its first statement separator, or -1. */
        int feed(String line) {
            int cut = -1;
            comment = -1;
            for (int k = 0; k < line.length(); k++) {
                char c = line.charAt(k);
                if (c == '"') {
                    quoted = !quoted;
                    hasTitle = true;
                    if (metadata != null) {
                        metadata.read(line, k);
                    }
                } else if (metadata != null) {
                    scanMetadata(line, k);
                } else if (quoted) {
                    continue;
                } else if (c == '%' && line.startsWith("%%", k) && !inText()) {
                    comment = k;
                    break;
                } else if (c == ';') {
                    separators.add(k);
                    cut = cut < 0 ? k + 1 : cut;
                    reset();
                } else {
                    if (statement == Statement.UNKNOWN && !Character.isWhitespace(c)) {
                        statement = classify(line, k);
                        if (statement == Statement.SUBGRAPH) {
                            k += "subgraph".length() - 1;
                            continue;
                        }
                    }
                    if (statement == Statement.NODES) {
                        k = scanNodes(line, k);
                    } else if (statement == Statement.SUBGRAPH) {
                        scanSubgraph(c);
                    }
                }
            }
            return cut;
        }

        private void reset() {
            statement = Statement.UNKNOWN;
            depth = 0;
            pipe = false;
            flag = false;
            inline = null;
            metadata = null;
            hasTitle = false;
        }

        private static Statement classify(String line, int from) {
            int end = from;
            while (end < line.length() && !Character.isWhitespace(line.charAt(end))) {
                end++;
            }
            String word = line.substring(from, end);
            if (word.equals("subgraph")) {
                return Statement.SUBGRAPH;
            }
            return end < line.length() && UNJOINED.contains(word) ? Statement.OTHER : Statement.NODES;
        }

        /** Only {@code id [title]} has a bracket; a bare title may hold any character. */
        private void scanSubgraph(char c) {
            if (c == '[' && hasTitle) {
                depth++;
            } else if (c == ']' && depth > 0) {
                depth--;
            } else if (!Character.isWhitespace(c)) {
                hasTitle = true;
            }
        }

        /** Handles the character at {@code k}; returns the last index consumed. */
        private int scanNodes(String line, int k) {
            char c = line.charAt(k);
            if (flag) {
                // Nothing in a flag label opens anything.
                flag = c != ']';
            } else if (pipe) {
                pipe = c != '|';
            } else if (depth > 0) {
                scanBracket(c);
            } else if (inline != null) {
                int end = EdgeLink.matchLink(line, k, inline);
                if (end < 0) {
                    return lastOfRun(line, k);
                }
                inline = null;
                return end - 1;
            } else if (c == '@' && line.startsWith("@{", k)) {
                metadata = new NodeShapes.QuoteScan();
                return k + 1;
            } else if (c == '>') {
                // No operator starts with '>', so here it opens a flag shape.
                flag = true;
            } else if (c == '|') {
                pipe = true;
            } else if (c == '.' && k > 0 && isIdChar(line.charAt(k - 1))) {
                // Part of an id such as "v1.", not the start of a dotted operator.
                return k;
            } else {
                int end = EdgeLink.matchLink(line, k, null);
                if (end >= 0) {
                    return end - 1;
                }
                end = EdgeLink.matchStart(line, k);
                if (end >= 0) {
                    inline = EdgeLink.startKind(line, k);
                    return end - 1;
                }
                scanBracket(c);
                return lastOfRun(line, k);
            }
            return k;
        }

        /** The characters of a {@link StatementParser} id that cannot also start an operator. */
        private static boolean isIdChar(char c) {
            return Character.isLetterOrDigit(c) || "_./#*'+!?$%\\,".indexOf(c) >= 0;
        }

        private void scanBracket(char c) {
            if (c == '[' || c == '(' || c == '{') {
                depth++;
            } else if ((c == ']' || c == ')' || c == '}') && depth > 0) {
                depth--;
            }
        }

        /** As in Mermaid, everything up to the closing brace, semicolons too, belongs to the metadata. */
        private void scanMetadata(String line, int k) {
            if (line.charAt(k) == '}' && !quoted && !metadata.inSingleQuotes()) {
                metadata = null;
            } else {
                metadata.read(line, k);
            }
        }

        /** As {@link StatementParser}, skips the rest of a run in which no operator can start. */
        private static int lastOfRun(String line, int k) {
            char c = line.charAt(k);
            int r = k;
            while ("-=.~".indexOf(c) >= 0 && r + 1 < line.length() && line.charAt(r + 1) == c) {
                r++;
            }
            return r;
        }
    }
}
