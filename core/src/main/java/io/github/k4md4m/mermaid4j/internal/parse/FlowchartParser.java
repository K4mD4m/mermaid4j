// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Parses the flowchart header, optional front matter title, comments and plain node declarations.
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
        Set<String> ids = new LinkedHashSet<>();
        readStatements(rest, headerLine + 1, ids);
        for (i = headerLine + 1; i < lines.length; i++) {
            readStatements(lines[i], i + 1, ids);
        }
        List<FlowNode> nodes = new ArrayList<>(ids.size());
        for (String id : ids) {
            nodes.add(new FlowNode(id));
        }
        return new Flowchart(direction, title, nodes);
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

    private static void readStatements(String line, int lineNo, Set<String> ids) {
        String body = line;
        int comment = body.indexOf("%%");
        if (comment >= 0) {
            body = body.substring(0, comment);
        }
        for (String part : body.split(";", -1)) {
            String id = part.strip();
            if (id.isEmpty()) {
                continue;
            }
            if (!isId(id)) {
                throw new ParseException("Line " + lineNo + ": unsupported statement '" + id + "'");
            }
            if (ids.add(id) && ids.size() > MAX_NODES) {
                throw new ParseException("More than " + MAX_NODES + " nodes");
            }
        }
    }

    private static boolean isId(String s) {
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            if (!Character.isLetterOrDigit(c) && c != '_' && c != '-') {
                return false;
            }
        }
        return true;
    }
}
