// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Parses the flowchart header, optional front matter title, comments and node declarations with basic shapes and labels.
 * Linear scanning only; input size and node count are bounded.
 */
public final class FlowchartParser {

    /** Maximum accepted definition length in characters. */
    public static final int MAX_INPUT_LENGTH = 100_000;
    /** Maximum number of distinct nodes. */
    public static final int MAX_NODES = 5_000;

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
        Objects.requireNonNull(source, "source");
        if (source.length() > MAX_INPUT_LENGTH) {
            throw new ParseException("Input exceeds " + MAX_INPUT_LENGTH + " characters");
        }
        String[] lines = source.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int i = 0;
        while (i < lines.length && isBlank(lines[i])) {
            i++;
        }
        Optional<String> title = Optional.empty();
        if (i < lines.length && lines[i].strip().equals("---")) {
            int end = i + 1;
            while (end < lines.length && !lines[end].strip().equals("---")) {
                end++;
            }
            if (end == lines.length) {
                throw new ParseException("Unterminated front matter starting at line " + (i + 1));
            }
            title = frontMatterTitle(lines, i + 1, end);
            i = end + 1;
        }
        while (i < lines.length && isBlank(lines[i])) {
            i++;
        }
        if (i == lines.length) {
            throw new ParseException("Missing flowchart header");
        }
        int headerLine = i;
        String rest = parseHeader(lines[i], headerLine + 1);
        Direction direction = headerDirection(lines[i]);
        Map<String, FlowNode> ids = new LinkedHashMap<>();
        readStatements(rest, headerLine + 1, ids);
        for (i = headerLine + 1; i < lines.length; i++) {
            readStatements(lines[i], i + 1, ids);
        }
        return new Flowchart(direction, title, new ArrayList<>(ids.values()));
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

    /** Returns the text after the direction on the header line. */
    private static String parseHeader(String line, int lineNo) {
        String s = line.strip();
        int len;
        if (s.startsWith("flowchart")) {
            len = "flowchart".length();
        } else if (s.startsWith("graph")) {
            len = "graph".length();
        } else {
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
        String after = s.startsWith("flowchart") ? s.substring(9) : s.substring(5);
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
        return w.equals("TB") || w.equals("TD") || w.equals("BT") || w.equals("LR") || w.equals("RL");
    }

    private static Direction toDirection(String w) {
        return switch (w) {
            case "BT" -> Direction.BT;
            case "LR" -> Direction.LR;
            case "RL" -> Direction.RL;
            default -> Direction.TB;
        };
    }

    private record ShapeSyntax(String open, String close, NodeShape shape) {
    }

    /** Longest openers first, so that {@code (((} wins over {@code ((} and {@code (}. */
    private static final List<ShapeSyntax> SHAPES = List.of(
            new ShapeSyntax("(((", ")))", NodeShape.DOUBLE_CIRCLE),
            new ShapeSyntax("((", "))", NodeShape.CIRCLE),
            new ShapeSyntax("([", "])", NodeShape.STADIUM),
            new ShapeSyntax("[[", "]]", NodeShape.SUBROUTINE),
            new ShapeSyntax("[(", ")]", NodeShape.CYLINDER),
            new ShapeSyntax("{{", "}}", NodeShape.HEXAGON),
            new ShapeSyntax("[/", "/]", NodeShape.PARALLELOGRAM),
            new ShapeSyntax("[\\", "\\]", NodeShape.PARALLELOGRAM_ALT),
            new ShapeSyntax("[/", "\\]", NodeShape.TRAPEZOID),
            new ShapeSyntax("[\\", "/]", NodeShape.INV_TRAPEZOID),
            new ShapeSyntax("(", ")", NodeShape.ROUND),
            new ShapeSyntax("[", "]", NodeShape.RECT),
            new ShapeSyntax("{", "}", NodeShape.DIAMOND),
            new ShapeSyntax(">", "]", NodeShape.ASYMMETRIC));

    private static void readStatements(String line, int lineNo, Map<String, FlowNode> nodes) {
        for (String part : splitStatements(line)) {
            String stmt = part.strip();
            if (stmt.isEmpty()) {
                continue;
            }
            FlowNode node = parseNode(stmt, lineNo);
            FlowNode previous = nodes.get(node.id());
            if (previous == null) {
                nodes.put(node.id(), node);
                if (nodes.size() > MAX_NODES) {
                    throw new ParseException("More than " + MAX_NODES + " nodes");
                }
            } else if (!isBare(node)) {
                // A later declaration with text or shape redefines the node, as in Mermaid.
                nodes.put(node.id(), node);
            }
        }
    }

    private static boolean isBare(FlowNode node) {
        return node.shape() == NodeShape.RECT && node.label().equals(node.id());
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

    private static FlowNode parseNode(String stmt, int lineNo) {
        int e = 0;
        while (e < stmt.length() && isIdChar(stmt.charAt(e))) {
            e++;
        }
        String id = stmt.substring(0, e);
        String rest = stmt.substring(e);
        if (id.isEmpty()) {
            throw unsupported(stmt, lineNo);
        }
        if (rest.isEmpty()) {
            return new FlowNode(id);
        }
        for (ShapeSyntax syn : SHAPES) {
            if (rest.startsWith(syn.open()) && rest.endsWith(syn.close())
                    && rest.length() >= syn.open().length() + syn.close().length()) {
                String text = rest.substring(syn.open().length(), rest.length() - syn.close().length());
                String label = labelText(text);
                if (label != null) {
                    return new FlowNode(id, syn.shape(), label);
                }
            }
        }
        throw unsupported(stmt, lineNo);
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

    private static ParseException unsupported(String stmt, int lineNo) {
        return new ParseException("Line " + lineNo + ": unsupported statement '" + stmt + "'");
    }

    private static boolean isIdChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '-';
    }
}
