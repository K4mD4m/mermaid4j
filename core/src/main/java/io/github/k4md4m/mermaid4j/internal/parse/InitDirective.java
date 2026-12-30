// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.FlowchartConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Reads {@code %%{init: ...}%%} directives the way Mermaid's {@code detectDirective} does: the body ends at
 * the first closing marker, may span lines, and is JSON in which single quotes stand for double quotes.
 * A directive that cannot be read sets nothing. One linear scan; nesting depth is bounded.
 */
final class InitDirective {

    /** Deepest object or array nesting that is read; deeper directives are ignored. */
    static final int MAX_DEPTH = 16;

    /**
     * Largest node spacing, rank spacing or diagram padding that is used; larger values are cut to it, as the
     * source is untrusted and the diagram grows with them.
     */
    static final int MAX_SPACING = 10_000;

    /** The curve names of Mermaid's flowchart configuration schema. */
    private static final Set<String> CURVES = Set.of("basis", "bumpX", "bumpY", "cardinal", "catmullRom",
            "linear", "monotoneX", "monotoneY", "natural", "step", "stepAfter", "stepBefore", "rounded");

    private static final String OPEN = "%%{";
    private static final String CLOSE = "}%%";

    /** The theme names a flowchart section may set, as Mermaid skips unknown ones. */
    private static final Set<String> THEMES = Set.of("base", "dark", "default", "forest", "neutral", "neo",
            "neo-dark", "redux", "redux-dark", "redux-color", "redux-dark-color");

    /** The look names a flowchart section may set. */
    private static final Set<String> LOOKS = Set.of("classic", "handDrawn", "neo");

    /**
     * The keys a source sets; {@code null} stands for a key that is not set. The spacings are whole numbers
     * from 0 to {@link #MAX_SPACING}; the curve is the name as written; the diagram padding is at most
     * {@link #MAX_SPACING} and may be negative. The section keys are those of the {@code flowchart} object
     * and win over the global ones.
     */
    record Settings(String look, String layout, String theme, Boolean htmlLabels, Boolean flowchartHtmlLabels,
            Integer nodeSpacing, Integer rankSpacing, String curve, Double diagramPadding, String sectionLook,
            String sectionLayout, String sectionTheme) {

        static final Settings NONE = new Settings(null, null, null, null, null);

        /** Settings that leave the section's look, layout and theme unset. */
        Settings(String look, String layout, String theme, Boolean htmlLabels, Boolean flowchartHtmlLabels,
                Integer nodeSpacing, Integer rankSpacing, String curve, Double diagramPadding) {
            this(look, layout, theme, htmlLabels, flowchartHtmlLabels, nodeSpacing, rankSpacing, curve,
                    diagramPadding, null, null, null);
        }

        /** Settings that leave the diagram padding unset. */
        Settings(String look, String layout, String theme, Boolean htmlLabels, Boolean flowchartHtmlLabels,
                Integer nodeSpacing, Integer rankSpacing, String curve) {
            this(look, layout, theme, htmlLabels, flowchartHtmlLabels, nodeSpacing, rankSpacing, curve, null);
        }

        /** Settings that leave the spacings, the curve and the diagram padding unset. */
        Settings(String look, String layout, String theme, Boolean htmlLabels, Boolean flowchartHtmlLabels) {
            this(look, layout, theme, htmlLabels, flowchartHtmlLabels, null, null, null);
        }

        /** Returns these settings with every key that {@code other} sets taken from it. */
        Settings overriddenBy(Settings other) {
            return new Settings(pick(other.look, look), pick(other.layout, layout), pick(other.theme, theme),
                    pick(other.htmlLabels, htmlLabels), pick(other.flowchartHtmlLabels, flowchartHtmlLabels),
                    pick(other.nodeSpacing, nodeSpacing), pick(other.rankSpacing, rankSpacing),
                    pick(other.curve, curve), pick(other.diagramPadding, diagramPadding),
                    pick(other.sectionLook, sectionLook), pick(other.sectionLayout, sectionLayout),
                    pick(other.sectionTheme, sectionTheme));
        }

        /** Fills in the defaults; the global {@code htmlLabels} wins over the flowchart one. */
        FlowchartConfig toConfig() {
            FlowchartConfig def = FlowchartConfig.defaults();
            // Unknown section names are dropped only here, after all sources are merged, as Mermaid does.
            String usedLook = sectionLook != null && LOOKS.contains(sectionLook) ? sectionLook : look;
            String usedTheme = sectionTheme != null && THEMES.contains(sectionTheme) ? sectionTheme : theme;
            String usedLayout = sectionLayout != null && !sectionLayout.isEmpty() ? sectionLayout : layout;
            return new FlowchartConfig(pick(usedLook, def.look()), pick(usedLayout, def.layout()),
                    pick(usedTheme, def.theme()),
                    pick(htmlLabels, pick(flowchartHtmlLabels, def.htmlLabels())),
                    spacing(nodeSpacing, def.nodeSpacing()), spacing(rankSpacing, def.rankSpacing()),
                    curve != null && CURVES.contains(curve) ? curve : def.curve(),
                    pick(diagramPadding, def.diagramPadding()));
        }

        /** As in Mermaid, 0 stands for the default too. */
        private static int spacing(Integer value, int fallback) {
            return value == null || value == 0 ? fallback : value;
        }

        private static <T> T pick(T first, T second) {
            return first != null ? first : second;
        }
    }

    /**
     * The outcome of a scan.
     *
     * @param text the source without its directives, with as many lines as before
     * @param settings the settings of all init directives, later ones winning
     */
    record Result(String text, Settings settings) {
    }

    private final String body;
    private int pos;

    private InitDirective(String body) {
        this.body = body;
    }

    /** Removes the directives from a source with {@code \n} line ends and collects their settings. */
    static Result read(String source) {
        StringBuilder text = new StringBuilder(source.length());
        Settings settings = Settings.NONE;
        int copied = 0;
        int close = -1;
        int open = source.indexOf(OPEN);
        while (open >= 0) {
            int from = open + OPEN.length();
            if (close < from) {
                close = source.indexOf(CLOSE, from);
                if (close < 0) {
                    break;
                }
            }
            int next = source.indexOf(OPEN, from);
            // An opening marker followed by another one before any closing marker is only a comment.
            if (next < 0 || next > close) {
                InitDirective directive = new InitDirective(source.substring(from, close));
                String name = directive.name();
                if (!name.isEmpty()) {
                    if (name.equals("init") || name.equals("initialize")) {
                        settings = settings.overriddenBy(directive.settings());
                    }
                    text.append(source, copied, open);
                    copied = close + CLOSE.length();
                    source.substring(open, copied).chars().filter(c -> c == '\n').forEach(c -> text.append('\n'));
                    next = source.indexOf(OPEN, copied);
                }
            }
            open = next;
        }
        text.append(source, copied, source.length());
        return new Result(text.toString(), settings);
    }

    private String name() {
        skipSpace();
        int start = pos;
        while (pos < body.length() && (Character.isLetterOrDigit(body.charAt(pos)) || body.charAt(pos) == '_')) {
            pos++;
        }
        return body.substring(start, pos);
    }

    /** Reads the {@code : {...}} after the name. */
    private Settings settings() {
        try {
            expect(':');
            Object value = value(0);
            skipSpace();
            if (pos < body.length() || !(value instanceof Map<?, ?> map)) {
                return Settings.NONE;
            }
            // Mermaid moves a nested "config" object to "flowchart", replacing what is there.
            Object flowchart = map.get("config") != null ? map.get("config") : map.get("flowchart");
            Map<?, ?> nested = flowchart instanceof Map<?, ?> m ? m : Map.of();
            return new Settings(string(map.get("look")), string(map.get("layout")), string(map.get("theme")),
                    bool(map.get("htmlLabels")), bool(nested.get("htmlLabels")),
                    spacing(nested.get("nodeSpacing")), spacing(nested.get("rankSpacing")),
                    string(nested.get("curve")), padding(nested.get("diagramPadding")),
                    string(nested.get("look")), string(nested.get("layout")), string(nested.get("theme")));
        } catch (IllegalArgumentException malformed) {
            return Settings.NONE;
        }
    }

    private static String string(Object value) {
        return value instanceof String s ? s : null;
    }

    private static Boolean bool(Object value) {
        if ("true".equals(value) || Boolean.TRUE.equals(value)) {
            return Boolean.TRUE;
        }
        return "false".equals(value) || Boolean.FALSE.equals(value) ? Boolean.FALSE : null;
    }

    /** Returns a whole, non-negative number cut to {@link #MAX_SPACING}, or {@code null} for anything else. */
    static Integer spacing(Object value) {
        if (value instanceof Double d && Double.isFinite(d) && d >= 0 && d == Math.floor(d)) {
            return (int) Math.min(d, MAX_SPACING);
        }
        return null;
    }

    /**
     * Returns a finite number cut to {@link #MAX_SPACING}, or {@code null} for anything else. A string that
     * is a plain number counts, as Mermaid computes with it.
     */
    static Double padding(Object value) {
        Object number = value instanceof String s ? plainNumber(s) : value;
        return number instanceof Double d && Double.isFinite(d) ? Math.min(d, MAX_SPACING) : null;
    }

    /** Reads a plain decimal number, or returns {@code null} when the text is none. */
    static Double plainNumber(String text) {
        // Double.valueOf alone would also take Java forms such as 200d.
        for (int i = 0; i < text.length(); i++) {
            if ("0123456789+-.eE".indexOf(text.charAt(i)) < 0) {
                return null;
            }
        }
        return number(text);
    }

    /** Reads one JSON value; {@code null} and arrays are read as {@code null}, as no key uses them. */
    private Object value(int depth) {
        skipSpace();
        char c = peek();
        if (c == '{' || c == '[') {
            if (depth == MAX_DEPTH) {
                throw new IllegalArgumentException("nested too deeply");
            }
            pos++;
            return c == '{' ? object(depth + 1) : array(depth + 1);
        }
        if (isQuote(c)) {
            return quoted();
        }
        int start = pos;
        while (pos < body.length() && (Character.isLetterOrDigit(body.charAt(pos))
                || "+-.".indexOf(body.charAt(pos)) >= 0)) {
            pos++;
        }
        String word = body.substring(start, pos);
        if (word.equals("true") || word.equals("false")) {
            return Boolean.valueOf(word);
        }
        if (word.equals("null")) {
            return null;
        }
        if (!word.isEmpty() && (c == '-' || Character.isDigit(c))) {
            return number(word);
        }
        throw new IllegalArgumentException("value expected");
    }

    /** A malformed number is read as {@code null} and leaves the rest of the directive readable. */
    private static Double number(String word) {
        try {
            return Double.valueOf(word);
        } catch (NumberFormatException malformed) {
            return null;
        }
    }

    private Map<String, Object> object(int depth) {
        Map<String, Object> map = new HashMap<>();
        if (skip('}')) {
            return map;
        }
        do {
            skipSpace();
            String key = quoted();
            expect(':');
            map.put(key, value(depth));
        } while (skip(','));
        expect('}');
        return map;
    }

    private Object array(int depth) {
        if (!skip(']')) {
            do {
                value(depth);
            } while (skip(','));
            expect(']');
        }
        return null;
    }

    private String quoted() {
        if (!isQuote(peek())) {
            throw new IllegalArgumentException("string expected");
        }
        pos++;
        StringBuilder out = new StringBuilder();
        for (char c = peek(); !isQuote(c); c = peek()) {
            pos++;
            if (c < ' ') {
                throw new IllegalArgumentException("control character in string");
            }
            out.append(c == '\\' ? escape() : c);
        }
        pos++;
        return out.toString();
    }

    private char escape() {
        char c = peek();
        pos++;
        if (c == 'u' && pos + 4 <= body.length()) {
            pos += 4;
            return (char) Integer.parseInt(body, pos - 4, pos, 16);
        }
        int k = "\"'\\/bfnrt".indexOf(c);
        if (k < 0) {
            throw new IllegalArgumentException("unknown escape");
        }
        return "\"\"\\/\b\f\n\r\t".charAt(k);
    }

    private static boolean isQuote(char c) {
        return c == '"' || c == '\'';
    }

    private char peek() {
        if (pos >= body.length()) {
            throw new IllegalArgumentException("unexpected end");
        }
        return body.charAt(pos);
    }

    private void skipSpace() {
        while (pos < body.length() && Character.isWhitespace(body.charAt(pos))) {
            pos++;
        }
    }

    private boolean skip(char c) {
        skipSpace();
        if (pos < body.length() && body.charAt(pos) == c) {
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
