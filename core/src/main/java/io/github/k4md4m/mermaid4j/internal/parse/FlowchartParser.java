// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.FlowchartConfig;
import java.util.Arrays;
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
            config = new FlowchartConfig(config.look(), "elk", config.theme(), config.htmlLabels());
        }
        StatementParser statements = new StatementParser(limits.maxNodes(), limits.maxEdges(), MAX_SUBGRAPHS,
                limits.maxSubgraphDepth());
        statements.read(rest, headerLine + 1);
        readBody(statements, lines, headerLine);
        statements.finish();
        return new Flowchart(direction, title, config, statements.nodes(), statements.edges(),
                statements.subgraphs(), statements.classDefs());
    }

    /**
     * Feeds the body to the statement parser. A physical line that ends inside an open double-quoted
     * string is joined with the following lines, so strings may span lines; quote state is carried
     * along, which keeps the scan linear.
     */
    private static void readBody(StatementParser statements, String[] lines, int headerLine) {
        for (int i = headerLine + 1; i < lines.length; i++) {
            int start = i;
            boolean quoted = endsQuoted(lines[i], false);
            if (!quoted) {
                statements.read(lines[i], start + 1);
                continue;
            }
            StringBuilder joined = new StringBuilder(lines[i]);
            while (quoted) {
                if (++i == lines.length) {
                    throw new ParseException("Line " + (start + 1) + ": unterminated string");
                }
                joined.append('\n').append(lines[i]);
                quoted = endsQuoted(lines[i], true);
            }
            statements.read(joined.toString(), start + 1);
        }
    }

    /** Returns the quote state after a line; {@code %%} outside a string starts a comment. */
    private static boolean endsQuoted(String line, boolean quoted) {
        boolean inString = quoted;
        for (int k = 0; k < line.length(); k++) {
            char c = line.charAt(k);
            if (c == '"') {
                inString = !inString;
            } else if (!inString && c == '%' && line.startsWith("%%", k)) {
                return false;
            }
        }
        return inString;
    }

    private static boolean isBlank(String line) {
        return line.isBlank() || line.stripLeading().startsWith("%%");
    }

    private static Optional<String> frontMatterTitle(String[] lines, int from, int to) {
        for (int k = from; k < to; k++) {
            String line = lines[k];
            if (line.startsWith("title:")) {
                String value = line.substring("title:".length()).strip();
                if (value.length() >= 2 && (value.charAt(0) == '"' || value.charAt(0) == '\'')
                        && value.charAt(value.length() - 1) == value.charAt(0)) {
                    value = value.substring(1, value.length() - 1);
                }
                return value.isEmpty() ? Optional.empty() : Optional.of(value);
            }
        }
        return Optional.empty();
    }

    /** Reads the keys of the {@code config:} block that matter; unknown keys are ignored. */
    private static InitDirective.Settings frontMatterConfig(String[] lines, int from, int to) {
        String look = null;
        String layout = null;
        String theme = null;
        Boolean top = null;
        Boolean nested = null;
        int k = from;
        while (k < to && !lines[k].equals("config:")) {
            k++;
        }
        boolean inFlowchart = false;
        int flowchartIndent = 0;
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
            int colon = text.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String key = text.substring(0, colon).strip();
            String value = unquote(text.substring(colon + 1).strip());
            if (key.equals("flowchart") && value.isEmpty()) {
                inFlowchart = true;
                flowchartIndent = indent;
            } else if (inFlowchart) {
                if (key.equals("htmlLabels")) {
                    nested = parseBool(value);
                }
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
        return new InitDirective.Settings(look, layout, theme, top, nested);
    }

    private static Boolean parseBool(String value) {
        if (value.equals("true")) {
            return Boolean.TRUE;
        }
        return value.equals("false") ? Boolean.FALSE : null;
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && (value.charAt(0) == '"' || value.charAt(0) == '\'')
                && value.charAt(value.length() - 1) == value.charAt(0)) {
            return value.substring(1, value.length() - 1);
        }
        return value;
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
            case "TB", "TD", "BT", "LR", "RL", ">", "<", "^", "v" -> true;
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
}
