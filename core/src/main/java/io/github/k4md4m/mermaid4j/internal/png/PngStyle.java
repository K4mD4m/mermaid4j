// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.model.ClassDef;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * The few style properties the PNG renderer honours: {@code fill}, {@code stroke}, {@code stroke-width},
 * {@code stroke-dasharray} and {@code color}. Everything else, and every value that does not parse, is
 * ignored so that the theme default applies. Input is parsed by hand, without regular expressions.
 *
 * @param fill the fill colour
 * @param stroke the stroke colour
 * @param strokeWidth the stroke width in pixels, at most {@link #MAX_STROKE_WIDTH}
 * @param dashes the dash pattern; an empty list means a solid line
 * @param color the text colour
 */
record PngStyle(Optional<Color> fill, Optional<Color> stroke, OptionalDouble strokeWidth,
        Optional<List<Float>> dashes, Optional<Color> color) {

    /** The widest stroke that is drawn. */
    static final double MAX_STROKE_WIDTH = 20;
    /** The most numbers read from a dash pattern. */
    static final int MAX_DASH_VALUES = 16;
    private static final double MAX_DASH_LENGTH = 1000;
    private static final String IMPORTANT = "!important";
    private static final Color TRANSPARENT = new Color(0, 0, 0, 0);
    private static final String[] NAMES = {"black", "white", "red", "green", "blue", "yellow", "orange", "purple",
        "pink", "gray", "grey", "cyan", "magenta", "lime", "navy", "teal", "maroon", "olive", "silver", "aqua",
        "fuchsia", "brown", "gold", "transparent", "none"};
    private static final int[] RGB = {0x000000, 0xFFFFFF, 0xFF0000, 0x008000, 0x0000FF, 0xFFFF00, 0xFFA500,
        0x800080, 0xFFC0CB, 0x808080, 0x808080, 0x00FFFF, 0xFF00FF, 0x00FF00, 0x000080, 0x008080, 0x800000,
        0x808000, 0xC0C0C0, 0x00FFFF, 0xFF00FF, 0xA52A2A, 0xFFD700, 0, 0};

    /** A style that sets nothing. */
    static final PngStyle NONE = new PngStyle(Optional.empty(), Optional.empty(), OptionalDouble.empty(),
            Optional.empty(), Optional.empty());

    PngStyle {
        dashes = dashes.map(List::copyOf);
    }

    /** This style with {@code fallback} as the text colour if it sets none. */
    PngStyle withColor(Color fallback) {
        return new PngStyle(fill, stroke, strokeWidth, dashes, color.or(() -> Optional.of(fallback)));
    }

    /** This style with the given line colour and width where it sets none. */
    PngStyle withStroke(Color fallback, double fallbackWidth) {
        return new PngStyle(fill, stroke.or(() -> Optional.of(fallback)),
                OptionalDouble.of(strokeWidth.orElse(fallbackWidth)), dashes, color);
    }

    /**
     * Converts a dash list for {@code BasicStroke}.
     *
     * @param list the dash lengths
     * @return the lengths as an array, empty when the list is empty or sums to nothing
     */
    static float[] toArray(List<Float> list) {
        float[] out = new float[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = list.get(i);
        }
        return out;
    }

    /**
     * Resolves the style of an element: the declarations of its classes in order, then its inline styles.
     * A later declaration wins unless an earlier one for the same property is {@code !important}.
     *
     * @param classDefs the class definitions of the diagram
     * @param classes the class names applied to the element
     * @param inline the inline style declarations of the element
     * @return the resolved style
     */
    static PngStyle resolve(Map<String, ClassDef> classDefs, List<String> classes, List<String> inline) {
        List<String> all = new ArrayList<>();
        for (String name : classes) {
            ClassDef def = classDefs.get(name);
            if (def != null) {
                all.addAll(def.styles());
            }
        }
        all.addAll(inline);
        return parse(all);
    }

    /**
     * Reads a list of declarations such as {@code fill:#f9f}.
     *
     * @param declarations the declarations, in source order
     * @return the style; unknown properties and invalid values are left out
     */
    static PngStyle parse(List<String> declarations) {
        Slot<Color> fill = new Slot<>();
        Slot<Color> stroke = new Slot<>();
        Slot<Double> width = new Slot<>();
        Slot<List<Float>> dashes = new Slot<>();
        Slot<Color> color = new Slot<>();
        for (String declaration : declarations) {
            int colon = declaration.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String key = declaration.substring(0, colon).strip().toLowerCase(Locale.ROOT);
            String value = declaration.substring(colon + 1).strip();
            boolean important = value.toLowerCase(Locale.ROOT).endsWith(IMPORTANT);
            if (important) {
                value = value.substring(0, value.length() - IMPORTANT.length()).strip();
            }
            switch (key) {
                case "fill" -> fill.offer(parseColor(value), important);
                case "stroke" -> stroke.offer(parseColor(value), important);
                case "color" -> color.offer(parseColor(value), important);
                case "stroke-width" -> width.offer(parseWidth(value), important);
                case "stroke-dasharray" -> dashes.offer(parseDashes(value), important);
                default -> { }
            }
        }
        return new PngStyle(Optional.ofNullable(fill.value), Optional.ofNullable(stroke.value),
                width.value == null ? OptionalDouble.empty() : OptionalDouble.of(width.value),
                Optional.ofNullable(dashes.value), Optional.ofNullable(color.value));
    }

    /** A property value with the rule that an {@code !important} value is only replaced by another one. */
    private static final class Slot<T> {
        private T value;
        private boolean important;

        void offer(T candidate, boolean candidateImportant) {
            if (candidate != null && (candidateImportant || !important)) {
                value = candidate;
                important = candidateImportant;
            }
        }
    }

    /**
     * Parses a colour: {@code #rgb}, {@code #rrggbb}, {@code rgb()}, {@code rgba()} or a name from a fixed table.
     *
     * @param text the value
     * @return the colour, or {@code null} if the value is not one
     */
    static Color parseColor(String text) {
        String s = text.strip().toLowerCase(Locale.ROOT);
        if (s.startsWith("#")) {
            return parseHex(s.substring(1));
        }
        if (s.startsWith("rgba(") || s.startsWith("rgb(")) {
            return parseFunction(s);
        }
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(s)) {
                return i >= NAMES.length - 2 ? TRANSPARENT : new Color(RGB[i]);
            }
        }
        return null;
    }

    private static Color parseHex(String digits) {
        if (digits.length() != 3 && digits.length() != 6) {
            return null;
        }
        int[] v = new int[digits.length()];
        for (int i = 0; i < v.length; i++) {
            v[i] = Character.digit(digits.charAt(i), 16);
            if (v[i] < 0 || digits.charAt(i) > 'f') {
                return null;
            }
        }
        if (v.length == 3) {
            return new Color(v[0] * 17, v[1] * 17, v[2] * 17);
        }
        return new Color(v[0] * 16 + v[1], v[2] * 16 + v[3], v[4] * 16 + v[5]);
    }

    private static Color parseFunction(String s) {
        int open = s.indexOf('(');
        if (!s.endsWith(")")) {
            return null;
        }
        List<String> parts = tokens(s.substring(open + 1, s.length() - 1), true);
        if (parts.size() != 3 && parts.size() != 4) {
            return null;
        }
        int[] c = new int[3];
        for (int i = 0; i < 3; i++) {
            String p = parts.get(i);
            boolean percent = p.endsWith("%");
            double n = number(percent ? p.substring(0, p.length() - 1) : p);
            if (Double.isNaN(n)) {
                return null;
            }
            c[i] = (int) Math.round(Math.max(0, Math.min(percent ? 100 : 255, n)) * (percent ? 2.55 : 1));
        }
        double alpha = 1;
        if (parts.size() == 4) {
            String p = parts.get(3);
            alpha = p.endsWith("%") ? number(p.substring(0, p.length() - 1)) / 100 : number(p);
            if (Double.isNaN(alpha)) {
                return null;
            }
            alpha = Math.max(0, Math.min(1, alpha));
        }
        return new Color(c[0], c[1], c[2], (int) Math.round(alpha * 255));
    }

    private static Double parseWidth(String value) {
        String s = value.strip().toLowerCase(Locale.ROOT);
        if (s.endsWith("px")) {
            s = s.substring(0, s.length() - 2);
        }
        double n = number(s);
        return Double.isNaN(n) ? null : Math.min(MAX_STROKE_WIDTH, n);
    }

    private static List<Float> parseDashes(String value) {
        String s = value.strip().toLowerCase(Locale.ROOT);
        if (s.equals("none")) {
            return List.of();
        }
        List<String> parts = tokens(s, true);
        if (parts.isEmpty() || parts.size() > MAX_DASH_VALUES) {
            return null;
        }
        List<Float> out = new ArrayList<>();
        double sum = 0;
        for (String p : parts) {
            double n = number(p.endsWith("px") ? p.substring(0, p.length() - 2) : p);
            if (Double.isNaN(n)) {
                return null;
            }
            sum += n;
            out.add((float) Math.min(MAX_DASH_LENGTH, n));
        }
        if (sum <= 0) {
            return null;
        }
        if (out.size() % 2 == 1) {
            out.addAll(new ArrayList<>(out));
        }
        return out;
    }

    /** Splits at spaces and, when allowed, at commas and slashes. */
    private static List<String> tokens(String s, boolean commas) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i <= s.length(); i++) {
            char c = i < s.length() ? s.charAt(i) : ' ';
            if (Character.isWhitespace(c) || commas && (c == ',' || c == '/')) {
                if (cur.length() > 0) {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
            } else {
                cur.append(c);
            }
        }
        return out;
    }

    /** A non-negative decimal number made only of digits and at most one dot, or NaN. */
    private static double number(String s) {
        if (s.isEmpty() || s.length() > 12) {
            return Double.NaN;
        }
        boolean dot = false;
        boolean digit = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                digit = true;
            } else if (c == '.' && !dot) {
                dot = true;
            } else {
                return Double.NaN;
            }
        }
        return digit ? Double.parseDouble(s) : Double.NaN;
    }
}
