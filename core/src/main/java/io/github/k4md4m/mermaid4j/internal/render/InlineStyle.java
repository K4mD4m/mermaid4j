// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.model.ClassDef;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The user styles of a node, an edge or a subgraph as they are written into {@code style} attributes. Only {@code fill},
 * {@code stroke}, {@code stroke-width}, {@code stroke-dasharray}, {@code color}, {@code opacity},
 * {@code stroke-opacity}, {@code fill-opacity}, {@code rx}, {@code ry}, {@code font-weight}, {@code font-style} and
 * {@code text-decoration} are kept, and only with a hex colour, a colour name, {@code rgb()}, {@code rgba()}, numbers,
 * or for the last three one of a closed list of keywords. A stroke width may end in {@code px} or {@code pt}, a dash
 * length or a corner radius ({@code rx}, {@code ry}) in {@code px} and an opacity in {@code %}; a negative opacity is
 * written as {@code 0}. {@code !important}, the units {@code px} and {@code pt} of
 * a number and keywords are matched without regard to case and written in lower case.
 * Everything else is dropped, so that no text from the input can add further CSS.
 *
 * @param declarations the accepted values by property name, in the order the properties first appear
 */
record InlineStyle(Map<String, String> declarations) {

    private static final String IMPORTANT = "!important";
    private static final String COLOR = "color";
    private static final String FILL = "fill";
    private static final String FILL_OPACITY = "fill-opacity";
    private static final String FONT_WEIGHT = "font-weight";
    private static final String FONT_STYLE = "font-style";
    private static final String TEXT_DECORATION = "text-decoration";
    private static final Set<String> WEIGHTS = Set.of("normal", "bold", "bolder", "lighter", "100", "200", "300",
            "400", "500", "600", "700", "800", "900");
    private static final Set<String> FONT_STYLES = Set.of("normal", "italic", "oblique");
    private static final Set<String> DECORATIONS = Set.of("none", "underline", "line-through");
    private static final int MAX_NAME_LENGTH = 30;
    private static final int MAX_NUMBER_LENGTH = 12;
    private static final int MAX_DASH_VALUES = 16;

    InlineStyle {
        declarations = Collections.unmodifiableMap(new LinkedHashMap<>(declarations));
    }

    /**
     * Resolves the style of a node as Mermaid does: the classes {@code default} and {@code node}, the classes
     * of the node, then its own {@code style} declarations. A later value of a property replaces an earlier one.
     */
    static InlineStyle of(Map<String, ClassDef> classDefs, FlowNode node) {
        List<String> classes = new ArrayList<>(List.of("default", "node"));
        classes.addAll(node.classes());
        return of(classDefs, classes, node.styles());
    }

    /** Resolves the style of an edge: its classes, then its {@code linkStyle} declarations. */
    static InlineStyle of(Map<String, ClassDef> classDefs, FlowEdge edge) {
        return of(classDefs, edge.classes(), edge.styles());
    }

    /**
     * Resolves the style of a subgraph: its classes, then its {@code style} declarations. As in Mermaid,
     * the {@code default} class does not apply.
     */
    static InlineStyle of(Map<String, ClassDef> classDefs, FlowSubgraph subgraph) {
        return of(classDefs, subgraph.classes(), subgraph.styles());
    }

    private static InlineStyle of(Map<String, ClassDef> classDefs, List<String> classes, List<String> styles) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String name : classes) {
            ClassDef def = classDefs.get(name);
            if (def != null) {
                def.styles().forEach(d -> add(result, d));
            }
        }
        styles.forEach(d -> add(result, d));
        return new InlineStyle(result);
    }

    /** The declarations for the shape element, empty if there are none. */
    String shape() {
        return join(false);
    }

    /** The declarations for a shape that must stay unfilled. */
    String outline() {
        return join(true);
    }

    /** The declarations for an HTML label: text colour, font weight and style, decoration; empty if none is set. */
    String label() {
        StringBuilder b = new StringBuilder();
        declarations.forEach((key, value) -> {
            if (isText(key)) {
                append(b, key, value);
            }
        });
        return b.toString();
    }

    /** The declaration for an SVG text label, which takes its colour from {@code fill}. */
    String svgLabel() {
        String value = declarations.get(COLOR);
        return value == null ? "" : FILL + ":" + value + " " + IMPORTANT;
    }

    private String join(boolean unfilled) {
        StringBuilder b = new StringBuilder();
        declarations.forEach((key, value) -> {
            if (!isText(key) && !(unfilled && (key.equals(FILL) || key.equals(FILL_OPACITY)))) {
                append(b, key, value);
            }
        });
        return b.toString();
    }

    /** Whether Mermaid puts the property on the label instead of the shape. */
    private static boolean isText(String key) {
        return key.equals(COLOR) || key.equals(FONT_WEIGHT) || key.equals(FONT_STYLE) || key.equals(TEXT_DECORATION);
    }

    private static void append(StringBuilder b, String key, String value) {
        b.append(b.length() == 0 ? "" : ";").append(key).append(':').append(value).append(' ').append(IMPORTANT);
    }

    private static void add(Map<String, String> result, String declaration) {
        int colon = declaration.indexOf(':');
        if (colon < 0) {
            return;
        }
        String key = declaration.substring(0, colon).strip().toLowerCase(Locale.ROOT);
        String value = declaration.substring(colon + 1).strip();
        int end = value.length() - IMPORTANT.length();
        if (value.regionMatches(true, end, IMPORTANT, 0, IMPORTANT.length())) {
            value = value.substring(0, end).strip();
        }
        String normal = switch (key) {
            case FILL, "stroke", COLOR -> color(value);
            case "stroke-width" -> width(value);
            case "rx", "ry" -> radius(value);
            case "stroke-dasharray" -> dashes(value);
            case "opacity", "stroke-opacity", FILL_OPACITY -> opacity(value);
            case FONT_WEIGHT -> keyword(value, WEIGHTS);
            case FONT_STYLE -> keyword(value, FONT_STYLES);
            case TEXT_DECORATION -> keyword(value, DECORATIONS);
            default -> null;
        };
        if (normal != null) {
            result.put(key, normal);
        }
    }

    /** The keyword in lower case if it is one of the allowed ones, or {@code null}. */
    private static String keyword(String value, Set<String> allowed) {
        String lower = value.toLowerCase(Locale.ROOT);
        return allowed.contains(lower) ? lower : null;
    }

    /** The colour as it is written, or {@code null} if the value is not one. */
    private static String color(String value) {
        if (value.endsWith(")")) {
            return colorFunction(value);
        }
        if (!isColor(value)) {
            return null;
        }
        return value.equalsIgnoreCase("none") ? "none" : value;
    }

    /** {@code rgb()} or {@code rgba()} of 3 or 4 numbers, separated by commas, or {@code null}. */
    private static String colorFunction(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        int open = lower.indexOf('(');
        if (!lower.startsWith("rgb(") && !lower.startsWith("rgba(")) {
            return null;
        }
        String arguments = separators(lower.substring(open + 1, lower.length() - 1).strip());
        String[] parts = arguments.split("[ ,]", -1);
        if (parts.length != 3 && parts.length != 4) {
            return null;
        }
        for (String part : parts) {
            if (!isPlainNumber(part.endsWith("%") ? part.substring(0, part.length() - 1) : part)) {
                return null;
            }
        }
        return lower.substring(0, open + 1) + String.join(",", parts) + ")";
    }

    /**
     * Writes each run of white space as one space, and drops it next to a comma. Two plain steps, because one
     * pattern with white space on both sides of the comma takes quadratic time on a long run of white space.
     */
    private static String separators(String value) {
        return value.replaceAll("\\s+", " ").replace(" ,", ",").replace(", ", ",");
    }

    /** The width with a lower-case unit, or {@code null}. */
    private static String width(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        boolean points = lower.endsWith("pt");
        boolean valid = points ? isPlainNumber(lower.substring(0, lower.length() - 2)) : isNumber(lower);
        return valid ? lower : null;
    }

    /** The corner radius with a lower-case unit, or {@code null}. */
    private static String radius(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        return isNumber(lower) ? lower : null;
    }

    /** {@code none} or the dash list with single spaces or commas, or {@code null}. */
    private static String dashes(String value) {
        String lower = separators(value.toLowerCase(Locale.ROOT));
        return lower.equals("none") || isDashList(lower) ? lower : null;
    }

    /** A plain number or percentage, {@code 0} for a negative one, or {@code null}. */
    private static String opacity(String value) {
        String number = value.endsWith("%") ? value.substring(0, value.length() - 1) : value;
        if (number.startsWith("-")) {
            return isPlainNumber(number.substring(1)) ? "0" : null;
        }
        return isPlainNumber(number) ? value : null;
    }

    /** A hex colour of 3, 4, 6 or 8 digits, or a word of ASCII letters. */
    private static boolean isColor(String value) {
        if (value.startsWith("#")) {
            int digits = value.length() - 1;
            return (digits == 3 || digits == 4 || digits == 6 || digits == 8)
                    && value.chars().skip(1).allMatch(c -> "0123456789abcdefABCDEF".indexOf(c) >= 0);
        }
        return !value.isEmpty() && value.length() <= MAX_NAME_LENGTH
                && value.chars().allMatch(c -> c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z');
    }

    /** A number with an optional {@code px}. */
    private static boolean isNumber(String value) {
        return isPlainNumber(value.endsWith("px") ? value.substring(0, value.length() - 2) : value);
    }

    /** Digits with at most one dot. */
    private static boolean isPlainNumber(String s) {
        boolean digit = false;
        boolean dot = false;
        if (s.length() > MAX_NUMBER_LENGTH) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                digit = true;
            } else if (c == '.' && !dot) {
                dot = true;
            } else {
                return false;
            }
        }
        return digit;
    }

    /** Numbers separated by single spaces or commas. */
    private static boolean isDashList(String value) {
        String[] parts = value.split("[ ,]", MAX_DASH_VALUES + 1);
        if (parts.length > MAX_DASH_VALUES) {
            return false;
        }
        for (String part : parts) {
            if (!isNumber(part)) {
                return false;
            }
        }
        return true;
    }
}
