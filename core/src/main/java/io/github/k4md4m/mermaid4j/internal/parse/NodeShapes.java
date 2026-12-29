// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recognises the shape delimiters and label text that follow a node id. */
final class NodeShapes {

    /**
     * A parsed shape: its kind, label and the index just after the closing delimiter. Metadata
     * matches may lack a shape or label (null) and carry extra keys.
     */
    record Match(NodeShape shape, String label, int end, Map<String, String> metadata,
            LabelType labelType) {
        Match(NodeShape shape, String label, int end) {
            this(shape, label, end, Map.of(), LabelType.TEXT);
        }
    }

    private static final List<String> KEPT_KEYS = List.of("icon", "img", "form", "pos", "w", "h", "constraint");

    private record Syntax(String open, String close, NodeShape shape) {
    }

    /** The {@code [|key:value|} opening of Mermaid's rectangle with a property (flow.jison). */
    private static final Pattern PROPERTY = Pattern.compile(
            "\\[\\|[A-Za-z0-9!\"#$%&'*+.`?\\\\_/=-]++:[A-Za-z0-9!\"#$%&'*+.`?\\\\_/=-]++\\|");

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

    /** Each row is a {@link NodeShape} constant followed by its Mermaid names (shapes.ts). */
    private static final String[] NAMES = {
            "RECT rect proc process rectangle",
            "ROUND rounded event",
            "STADIUM stadium terminal pill",
            "SUBROUTINE fr-rect subprocess subproc framed-rectangle subroutine",
            "CYLINDER cyl db database cylinder",
            "DATA_STORE datastore data-store",
            "FOLDER folder directory",
            "BUCKET bucket",
            "CONSOLE console",
            "BROWSER browser",
            "PERSON person",
            "CIRCLE circle circ",
            "BANG bang",
            "CLOUD cloud",
            "DIAMOND diam decision diamond question",
            "HEXAGON hex hexagon prepare",
            "PARALLELOGRAM lean-r lean-right in-out",
            "PARALLELOGRAM_ALT lean-l lean-left out-in",
            "TRAPEZOID trap-b priority trapezoid-bottom trapezoid",
            "INV_TRAPEZOID trap-t manual trapezoid-top inv-trapezoid",
            "DOUBLE_CIRCLE dbl-circ double-circle doublecircle",
            "TEXT text",
            "NOTCHED_RECT notch-rect card notched-rectangle",
            "LINED_RECT lin-rect lined-rectangle lined-process lin-proc shaded-process",
            "SMALL_CIRCLE sm-circ start small-circle",
            "FRAMED_CIRCLE fr-circ stop framed-circle",
            "FORK fork join",
            "HOURGLASS hourglass collate",
            "BRACE_LEFT brace comment brace-l",
            "BRACE_RIGHT brace-r",
            "BRACES braces",
            "BOLT bolt com-link lightning-bolt",
            "DOCUMENT doc document",
            "DELAY delay half-rounded-rectangle",
            "H_CYLINDER h-cyl das horizontal-cylinder",
            "LINED_CYLINDER lin-cyl disk lined-cylinder",
            "CURVED_TRAPEZOID curv-trap curved-trapezoid display",
            "DIVIDED_RECT div-rect div-proc divided-rectangle divided-process",
            "TRIANGLE tri extract triangle",
            "WINDOW_PANE win-pane internal-storage window-pane",
            "FILLED_CIRCLE f-circ junction filled-circle",
            "NOTCHED_PENTAGON notch-pent loop-limit notched-pentagon",
            "FLIPPED_TRIANGLE flip-tri manual-file flipped-triangle",
            "SLOPED_RECT sl-rect manual-input sloped-rectangle",
            "STACKED_DOCUMENT docs documents st-doc stacked-document",
            "STACKED_RECT st-rect procs processes stacked-rectangle",
            "BOW_RECT bow-rect stored-data bow-tie-rectangle",
            "CROSSED_CIRCLE cross-circ summary crossed-circle",
            "TAGGED_DOCUMENT tag-doc tagged-document",
            "TAGGED_RECT tag-rect tagged-rectangle tag-proc tagged-process",
            "FLAG flag paper-tape",
            "ASYMMETRIC odd",
            "LINED_DOCUMENT lin-doc lined-document",
            "ICON icon",
            "ICON_SQUARE icon-square",
            "ICON_CIRCLE icon-circle",
            "ICON_ROUNDED icon-rounded",
            "IMAGE_SQUARE image"
    };

    private static final Map<String, NodeShape> BY_NAME = byName();

    private NodeShapes() {
    }

    private static Map<String, NodeShape> byName() {
        Map<String, NodeShape> map = new HashMap<>();
        for (String row : NAMES) {
            String[] parts = row.split(" ");
            NodeShape shape = NodeShape.valueOf(parts[0]);
            for (int k = 1; k < parts.length; k++) {
                map.put(parts[k], shape);
            }
        }
        return map;
    }

    /**
     * Resolves a Mermaid shape name or alias as written in {@code @{ shape: ... }}.
     *
     * @throws ParseException for upper-case, underscored or unknown names
     */
    static NodeShape lookup(String name) {
        if (!name.equals(name.toLowerCase(Locale.ROOT)) || name.indexOf('_') >= 0) {
            throw new ParseException("No such shape: " + name + ". Shape names should be lowercase.");
        }
        NodeShape shape = BY_NAME.get(name);
        if (shape == null) {
            throw new ParseException("No such shape: " + name + ".");
        }
        return shape;
    }

    /** Parses {@code @{ shape: x, label: "y" }}; any subset of keys is accepted. */
    private static Match metadata(String text, int pos) {
        int close = find(text, pos + 2, '}');
        return close < 0 ? null : fields(text.substring(pos + 2, close), close + 1);
    }

    /** Returns the index of the first {@code stop} outside quotes, or -1. */
    private static int find(String text, int from, char stop) {
        QuoteScan scan = new QuoteScan();
        for (int k = from; k < text.length(); k++) {
            if (text.charAt(k) == stop && scan.outside()) {
                return k;
            }
            scan.read(text, k);
        }
        return -1;
    }

    /**
     * Follows the quotes of metadata, one character at a time. A quote opens only at the start of
     * a key or value, so that of {@code it's} is literal, and only the same quote closes it, unless
     * escaped as in YAML.
     */
    static final class QuoteScan {

        private char quote;
        private boolean escaped;
        private boolean atStart = true;
        private boolean inValue;

        /** Returns whether the next character is outside quotes. */
        boolean outside() {
            return quote == 0;
        }

        /** Returns whether the next character is inside a single-quoted string. */
        boolean inSingleQuotes() {
            return quote == '\'';
        }

        /** Reads the character at {@code k}. */
        void read(String text, int k) {
            char c = text.charAt(k);
            if (escaped) {
                escaped = false;
            } else if (quote != 0) {
                if (quote == '"' && c == '\\' || c == '\'' && text.startsWith("''", k)) {
                    escaped = true;
                } else if (c == quote) {
                    quote = 0;
                }
            } else if (atStart && (c == '"' || c == '\'')) {
                quote = c;
                atStart = false;
            } else if (c == ',' || c == ':' && !inValue) {
                inValue = c == ':';
                atStart = true;
            } else if (!Character.isWhitespace(c)) {
                atStart = false;
            }
        }
    }

    /** Strips the quotes of a quoted YAML scalar and resolves its escapes. */
    private static String unquote(String s) {
        boolean doubled = s.startsWith("\"") && s.endsWith("\"");
        if (s.length() < 2 || !doubled && !(s.startsWith("'") && s.endsWith("'"))) {
            return s;
        }
        String inner = s.substring(1, s.length() - 1);
        return doubled ? unescape(inner) : inner.replace("''", "'");
    }

    /** Resolves the escapes of a double-quoted scalar; unknown or incomplete ones stay as written. */
    private static String unescape(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            if (c != '\\' || k + 1 == s.length()) {
                out.append(c);
                continue;
            }
            char next = s.charAt(++k);
            int digits = next == 'x' ? 2 : next == 'u' ? 4 : 0;
            int code = hex(s, k + 1, digits);
            if (code >= 0) {
                out.append((char) code);
                k += digits;
                continue;
            }
            switch (next) {
                case '"', '\\', '/' -> out.append(next);
                case 'n' -> out.append('\n');
                case 't' -> out.append('\t');
                default -> out.append(c).append(next);
            }
        }
        return out.toString();
    }

    /** Returns the value of exactly {@code digits} hex digits at {@code from}, or -1. */
    private static int hex(String s, int from, int digits) {
        if (digits == 0 || from + digits > s.length()) {
            return -1;
        }
        int value = 0;
        for (int k = from; k < from + digits; k++) {
            char c = s.charAt(k);
            int digit = c < 0x80 ? Character.digit(c, 16) : -1;
            if (digit < 0) {
                return -1;
            }
            value = value * 16 + digit;
        }
        return value;
    }

    private static Match fields(String body, int end) {
        String shape = null;
        String label = null;
        LabelType type = LabelType.TEXT;
        Map<String, String> kept = new HashMap<>();
        for (int start = 0; start <= body.length();) {
            int comma = find(body, start, ',');
            int stop = comma < 0 ? body.length() : comma;
            String pair = body.substring(start, stop);
            int colon = pair.indexOf(':');
            start = stop + 1;
            if (colon < 0) {
                continue;
            }
            String key = unquote(pair.substring(0, colon).strip());
            String raw = pair.substring(colon + 1).strip();
            String value = unquote(raw);
            if (raw.startsWith("\"")) {
                // Labels.ofInner drops the backticks inside double quotes.
                value = Labels.ofInner(value).text();
            }
            if (key.equals("shape")) {
                shape = value;
            } else if (key.equals("label")) {
                // Mermaid keeps the backticks of a metadata label as literal text.
                label = unquote(raw);
                // Mermaid's sanitizeNodeLabelType maps the absent metadata labelType to markdown.
                type = LabelType.MARKDOWN;
            } else if (KEPT_KEYS.contains(key) && !value.isEmpty()) {
                kept.put(key, value);
            }
        }
        return new Match(shape == null || shape.isEmpty() ? null : lookup(shape),
                label == null || label.isBlank() ? null : label, end, kept, type);
    }

    /**
     * Builds the node for a matched declaration. Metadata matches keep the current shape and label
     * of an already declared node for keys they omit, and {@code icon}/{@code img} choose the shape
     * the way Mermaid's {@code getTypeFromVertex} does.
     */
    static FlowNode apply(FlowNode old, String id, Match m) {
        Map<String, String> meta = new HashMap<>();
        if (old != null) {
            meta.putAll(old.metadata());
        }
        meta.putAll(m.metadata());
        NodeShape shape = m.shape() != null ? m.shape() : old != null ? old.shape() : NodeShape.RECT;
        String label = m.label() != null ? m.label() : old != null ? old.label() : id;
        LabelType type = m.label() != null ? m.labelType()
                : old != null ? old.labelType() : LabelType.TEXT;
        if (meta.containsKey("icon") || meta.containsKey("img")) {
            shape = assetShape(meta, shape);
            if (m.label() == null && !m.metadata().isEmpty() && label.equals(id)) {
                label = "";
            }
        }
        return new FlowNode(id, shape, label, old == null ? List.of() : old.classes(),
                old == null ? List.of() : old.styles(),
                old == null ? Optional.empty() : old.link(),
                old == null ? Optional.empty() : old.tooltip(), meta, type);
    }

    private static NodeShape assetShape(Map<String, String> meta, NodeShape fallback) {
        if (meta.containsKey("img")) {
            return NodeShape.IMAGE_SQUARE;
        }
        if (!meta.containsKey("icon")) {
            return fallback;
        }
        return switch (meta.getOrDefault("form", "")) {
            case "circle" -> NodeShape.ICON_CIRCLE;
            case "square" -> NodeShape.ICON_SQUARE;
            case "rounded" -> NodeShape.ICON_ROUNDED;
            default -> NodeShape.ICON;
        };
    }

    /**
     * Matches a bracketed shape at {@code pos}, {@code @{ ... }} metadata after optional spaces
     * and tabs, or the first followed by the second; returns null when none applies.
     */
    static Match match(String text, int pos) {
        Match shape = bracketed(text, pos);
        int at = shape == null ? pos : shape.end();
        while (at < text.length() && (text.charAt(at) == ' ' || text.charAt(at) == '\t')) {
            at++;
        }
        Match meta = text.startsWith("@{", at) ? metadata(text, at) : null;
        if (meta == null) {
            return shape;
        }
        return shape == null ? meta : merge(shape, meta);
    }

    /** A key in the metadata wins over the brackets; the rest comes from the brackets. */
    private static Match merge(Match shape, Match meta) {
        boolean relabelled = meta.label() != null;
        return new Match(meta.shape() != null ? meta.shape() : shape.shape(),
                relabelled ? meta.label() : shape.label(), meta.end(), meta.metadata(),
                relabelled ? meta.labelType() : shape.labelType());
    }

    /** Of several candidates the one that closes first wins. */
    private static Match bracketed(String text, int pos) {
        if (text.startsWith("[|", pos)) {
            return withProperty(text, pos);
        }
        if (emptyPair(text, pos)) {
            return null;
        }
        Match best = null;
        for (Syntax syn : SHAPES) {
            if (!text.startsWith(syn.open(), pos)) {
                continue;
            }
            Match m = close(text, pos + syn.open().length(), syn);
            if (m != null && (best == null || m.end() < best.end())) {
                best = m;
            }
        }
        return best;
    }

    /**
     * Whether the longest opener at {@code pos} is directly followed by its closer. Mermaid rejects
     * that, so a shorter opener must not turn the inner brackets into a label.
     */
    private static boolean emptyPair(String text, int pos) {
        int longest = 0;
        for (Syntax syn : SHAPES) {
            int length = syn.open().length();
            if (length >= longest && text.startsWith(syn.open(), pos)) {
                longest = length;
                if (text.startsWith(syn.close(), pos + length)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A rectangle whose property is ignored; a bare {@code |} may not appear in its label. */
    private static Match withProperty(String text, int pos) {
        Matcher property = PROPERTY.matcher(text).region(pos, text.length());
        if (!property.lookingAt()) {
            return null;
        }
        int from = property.end();
        Match m = close(text, from, new Syntax("[|", "]", NodeShape.RECT));
        if (m == null) {
            return null;
        }
        String raw = text.substring(from, m.end() - 1).strip();
        return raw.startsWith("\"") || raw.indexOf('|') < 0 ? m : null;
    }

    private static Match close(String text, int from, Syntax syn) {
        boolean quoted = false;
        for (int k = from; k < text.length(); k++) {
            if (text.charAt(k) == '"') {
                quoted = !quoted;
            } else if (!quoted && text.startsWith(syn.close(), k)) {
                Labels label = labelText(text.substring(from, k));
                if (label != null) {
                    return new Match(syn.shape(), label.text(), k + syn.close().length(), Map.of(),
                            label.type());
                }
            }
        }
        return null;
    }

    /** Returns the label, unquoting it if needed, or null when the text is not a valid label. */
    private static Labels labelText(String raw) {
        String text = raw.strip();
        if (text.isEmpty()) {
            // Mermaid trims a label of only spaces to "", but rejects adjacent delimiters.
            return raw.isEmpty() ? null : new Labels("", LabelType.TEXT);
        }
        if (text.length() >= 2 && text.charAt(0) == '"' && text.charAt(text.length() - 1) == '"') {
            String inner = text.substring(1, text.length() - 1);
            return inner.indexOf('"') >= 0 ? null : Labels.ofInner(inner);
        }
        return text.indexOf('"') >= 0 || !balanced(text) ? null
                : new Labels(text, LabelType.TEXT);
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
