// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.model.ClassDef;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * The few style properties the PNG renderer honours: {@code fill}, {@code stroke}, {@code stroke-width},
 * {@code stroke-dasharray}, {@code color}, {@code opacity}, {@code stroke-opacity}, {@code fill-opacity},
 * {@code font-weight}, {@code font-style}, {@code text-decoration}, {@code rx} and {@code ry}. Everything else, and
 * every value that does not parse, is ignored so that the theme default applies. Input is parsed by hand, without regular expressions.
 *
 * @param fill the fill colour
 * @param stroke the stroke colour
 * @param strokeWidth the stroke width in pixels, at most {@link #MAX_STROKE_WIDTH}
 * @param dashes the dash pattern; an empty list means a solid line
 * @param color the text colour
 * @param opacity the opacity of a shape, or of a line and its markers, 0 to 1
 * @param strokeOpacity the further opacity of the stroke or line alone, 0 to 1
 * @param fillOpacity the further opacity of the fill alone, 0 to 1
 * @param bold whether the label uses the bold font
 * @param italic whether the label is slanted
 * @param underline whether a line is drawn under each row of the label
 * @param lineThrough whether a line is drawn through each row of the label
 * @param cornerRadius the corner radius of a box in pixels: {@code rx}, or {@code ry} if only that is set
 */
record PngStyle(Optional<Color> fill, Optional<Color> stroke, OptionalDouble strokeWidth,
        Optional<List<Float>> dashes, Optional<Color> color, OptionalDouble opacity,
        OptionalDouble strokeOpacity, OptionalDouble fillOpacity,
        boolean bold, boolean italic, boolean underline, boolean lineThrough, OptionalDouble cornerRadius) {

    /** The widest stroke that is drawn. */
    static final double MAX_STROKE_WIDTH = 20;
    /** The most numbers read from a dash pattern. */
    static final int MAX_DASH_VALUES = 16;
    private static final double MAX_DASH_LENGTH = 1000;
    private static final double MIN_DASH_PERIOD = 0.5;
    private static final String IMPORTANT = "!important";
    private static final Color TRANSPARENT = new Color(0, 0, 0, 0);
    /** The CSS named colours, each name followed by its {@code rrggbb} value. */
    private static final Map<String, Color> NAMES = names(
            "aliceblue f0f8ff antiquewhite faebd7 aqua 00ffff aquamarine 7fffd4 azure f0ffff beige f5f5dc " +
            "bisque ffe4c4 black 000000 blanchedalmond ffebcd blue 0000ff blueviolet 8a2be2 brown a52a2a " +
            "burlywood deb887 cadetblue 5f9ea0 chartreuse 7fff00 chocolate d2691e coral ff7f50 cornflowerblue 6495ed " +
            "cornsilk fff8dc crimson dc143c cyan 00ffff darkblue 00008b darkcyan 008b8b darkgoldenrod b8860b " +
            "darkgray a9a9a9 darkgreen 006400 darkgrey a9a9a9 darkkhaki bdb76b darkmagenta 8b008b " +
            "darkolivegreen 556b2f darkorange ff8c00 darkorchid 9932cc darkred 8b0000 darksalmon e9967a " +
            "darkseagreen 8fbc8f darkslateblue 483d8b darkslategray 2f4f4f darkslategrey 2f4f4f darkturquoise 00ced1 " +
            "darkviolet 9400d3 deeppink ff1493 deepskyblue 00bfff dimgray 696969 dimgrey 696969 dodgerblue 1e90ff " +
            "firebrick b22222 floralwhite fffaf0 forestgreen 228b22 fuchsia ff00ff gainsboro dcdcdc " +
            "ghostwhite f8f8ff gold ffd700 goldenrod daa520 gray 808080 green 008000 greenyellow adff2f grey 808080 " +
            "honeydew f0fff0 hotpink ff69b4 indianred cd5c5c indigo 4b0082 ivory fffff0 khaki f0e68c lavender e6e6fa " +
            "lavenderblush fff0f5 lawngreen 7cfc00 lemonchiffon fffacd lightblue add8e6 lightcoral f08080 " +
            "lightcyan e0ffff lightgoldenrodyellow fafad2 lightgray d3d3d3 lightgreen 90ee90 lightgrey d3d3d3 " +
            "lightpink ffb6c1 lightsalmon ffa07a lightseagreen 20b2aa lightskyblue 87cefa lightslategray 778899 " +
            "lightslategrey 778899 lightsteelblue b0c4de lightyellow ffffe0 lime 00ff00 limegreen 32cd32 " +
            "linen faf0e6 magenta ff00ff maroon 800000 mediumaquamarine 66cdaa mediumblue 0000cd mediumorchid ba55d3 " +
            "mediumpurple 9370db mediumseagreen 3cb371 mediumslateblue 7b68ee mediumspringgreen 00fa9a " +
            "mediumturquoise 48d1cc mediumvioletred c71585 midnightblue 191970 mintcream f5fffa mistyrose ffe4e1 " +
            "moccasin ffe4b5 navajowhite ffdead navy 000080 oldlace fdf5e6 olive 808000 olivedrab 6b8e23 " +
            "orange ffa500 orangered ff4500 orchid da70d6 palegoldenrod eee8aa palegreen 98fb98 paleturquoise afeeee " +
            "palevioletred db7093 papayawhip ffefd5 peachpuff ffdab9 peru cd853f pink ffc0cb plum dda0dd " +
            "powderblue b0e0e6 purple 800080 rebeccapurple 663399 red ff0000 rosybrown bc8f8f royalblue 4169e1 " +
            "saddlebrown 8b4513 salmon fa8072 sandybrown f4a460 seagreen 2e8b57 seashell fff5ee sienna a0522d " +
            "silver c0c0c0 skyblue 87ceeb slateblue 6a5acd slategray 708090 slategrey 708090 snow fffafa " +
            "springgreen 00ff7f steelblue 4682b4 tan d2b48c teal 008080 thistle d8bfd8 tomato ff6347 " +
            "turquoise 40e0d0 violet ee82ee wheat f5deb3 white ffffff whitesmoke f5f5f5 yellow ffff00 " +
            "yellowgreen 9acd32");

    /** A style that sets nothing. */
    static final PngStyle NONE = new PngStyle(Optional.empty(), Optional.empty(), OptionalDouble.empty(),
            Optional.empty(), Optional.empty(), OptionalDouble.empty(), OptionalDouble.empty(),
            OptionalDouble.empty(), false, false, false, false, OptionalDouble.empty());

    PngStyle {
        dashes = dashes.map(List::copyOf);
    }

    /** This style with {@code fallback} as the text colour if it sets none. */
    PngStyle withColor(Color fallback) {
        return new PngStyle(fill, stroke, strokeWidth, dashes, color.or(() -> Optional.of(fallback)),
                opacity, strokeOpacity, fillOpacity, bold, italic,
                underline, lineThrough, cornerRadius);
    }

    /** This style with the given line colour and width where it sets none. */
    PngStyle withStroke(Color fallback, double fallbackWidth) {
        return new PngStyle(fill, stroke.or(() -> Optional.of(fallback)),
                OptionalDouble.of(strokeWidth.orElse(fallbackWidth)), dashes, color,
                opacity, strokeOpacity, fillOpacity, bold, italic,
                underline, lineThrough, cornerRadius);
    }

    /** This style without its fill colour, for shapes that are never filled. */
    PngStyle withoutFill() {
        return new PngStyle(Optional.empty(), stroke, strokeWidth, dashes, color,
                opacity, strokeOpacity, fillOpacity, bold, italic,
                underline, lineThrough, cornerRadius);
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
     * A later declaration wins unless an earlier one for the same property is {@code !important}. This is the
     * rule for edges, whose styles Mermaid writes as plain CSS; nodes follow {@link #resolveNode}.
     *
     * @param classDefs the class definitions of the diagram
     * @param classes the class names applied to the element
     * @param inline the inline style declarations of the element
     * @return the resolved style
     */
    static PngStyle resolve(Map<String, ClassDef> classDefs, List<String> classes, List<String> inline) {
        return parse(declarations(classDefs, classes, inline));
    }

    private static List<String> declarations(Map<String, ClassDef> classDefs, List<String> classes,
            List<String> inline) {
        List<String> all = new ArrayList<>();
        for (String name : classes) {
            ClassDef def = classDefs.get(name);
            if (def != null) {
                all.addAll(def.styles());
            }
        }
        all.addAll(inline);
        return all;
    }

    /**
     * Resolves the style of a node from the classes {@code default} and {@code node}, then the node's own
     * classes and inline styles, as in the SVG output. Unlike {@link #resolve}, a later declaration always wins,
     * even over an earlier {@code !important} one: Mermaid collects node styles in a map, where the later value
     * replaces the earlier one.
     *
     * @param classDefs the class definitions of the diagram
     * @param classes the class names applied to the node
     * @param inline the inline style declarations of the node
     * @return the resolved style
     */
    static PngStyle resolveNode(Map<String, ClassDef> classDefs, List<String> classes, List<String> inline) {
        List<String> all = new ArrayList<>(List.of("default", "node"));
        all.addAll(classes);
        return parse(declarations(classDefs, all, inline), false);
    }

    /**
     * Reads a list of declarations such as {@code fill:#f9f}, with the precedence of {@link #resolve}.
     *
     * @param declarations the declarations, in source order
     * @return the style; unknown properties and invalid values are left out
     */
    static PngStyle parse(List<String> declarations) {
        return parse(declarations, true);
    }

    private static PngStyle parse(List<String> declarations, boolean importantWins) {
        Slot<Color> fill = new Slot<>();
        Slot<Color> stroke = new Slot<>();
        Slot<Double> width = new Slot<>();
        Slot<List<Float>> dashes = new Slot<>();
        Slot<Color> color = new Slot<>();
        Slot<Double> opacity = new Slot<>();
        Slot<Double> strokeOpacity = new Slot<>();
        Slot<Double> fillOpacity = new Slot<>();
        Slot<Boolean> bold = new Slot<>();
        Slot<Boolean> italic = new Slot<>();
        Slot<String> decoration = new Slot<>();
        Slot<Double> rx = new Slot<>();
        Slot<Double> ry = new Slot<>();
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
            important &= importantWins;
            switch (key) {
                case "fill" -> fill.offer(parseColor(value), important);
                case "stroke" -> stroke.offer(parseColor(value), important);
                case "color" -> color.offer(parseColor(value), important);
                case "stroke-width" -> width.offer(parseWidth(value), important);
                case "stroke-dasharray" -> dashes.offer(parseDashes(value), important);
                case "opacity" -> opacity.offer(parseOpacity(value), important);
                case "stroke-opacity" -> strokeOpacity.offer(parseOpacity(value), important);
                case "fill-opacity" -> fillOpacity.offer(parseOpacity(value), important);
                case "font-weight" -> bold.offer(parseWeight(value), important);
                case "font-style" -> italic.offer(parseFontStyle(value), important);
                case "text-decoration" -> decoration.offer(parseDecoration(value), important);
                case "rx" -> rx.offer(parseRadius(value), important);
                case "ry" -> ry.offer(parseRadius(value), important);
                default -> { }
            }
        }
        return new PngStyle(Optional.ofNullable(fill.value), Optional.ofNullable(stroke.value),
                optional(width.value), Optional.ofNullable(dashes.value), Optional.ofNullable(color.value),
                optional(opacity.value), optional(strokeOpacity.value), optional(fillOpacity.value),
                Boolean.TRUE.equals(bold.value), Boolean.TRUE.equals(italic.value), "underline".equals(decoration.value),
                "line-through".equals(decoration.value), optional(rx.value != null ? rx.value : ry.value));
    }

    /** A plain number with an optional {@code px}, as in the SVG output, or {@code null}. */
    private static Double parseRadius(String value) {
        String s = value.toLowerCase(Locale.ROOT);
        double n = number(s.endsWith("px") ? s.substring(0, s.length() - 2) : s);
        return Double.isNaN(n) ? null : n;
    }

    /** Whether the weight is drawn bold (600 up; {@code bolder} counts as bold), or {@code null}. */
    private static Boolean parseWeight(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "bold", "bolder", "600", "700", "800", "900" -> true;
            case "normal", "lighter", "100", "200", "300", "400", "500" -> false;
            default -> null;
        };
    }

    private static Boolean parseFontStyle(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "italic", "oblique" -> true;
            case "normal" -> false;
            default -> null;
        };
    }

    private static String parseDecoration(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "none", "underline", "line-through" -> lower;
            default -> null;
        };
    }

    private static OptionalDouble optional(Double value) {
        return value == null ? OptionalDouble.empty() : OptionalDouble.of(value);
    }

    /** A plain number or percentage clamped to 0..1, or {@code null}. */
    private static Double parseOpacity(String value) {
        boolean percent = value.endsWith("%");
        String digits = percent ? value.substring(0, value.length() - 1) : value;
        boolean negative = digits.startsWith("-");
        double v = number(negative ? digits.substring(1) : digits);
        if (Double.isNaN(v)) {
            return null;
        }
        return negative ? 0 : Math.min(percent ? v / 100 : v, 1);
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
     * Parses a colour: hex with 3, 4, 6 or 8 digits, {@code rgb()}, {@code rgba()},
     * a CSS colour name, {@code transparent} or {@code none}.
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
        if (s.equals("transparent") || s.equals("none")) {
            return TRANSPARENT;
        }
        return NAMES.get(s);
    }

    private static Map<String, Color> names(String table) {
        String[] parts = table.split(" ");
        Map<String, Color> out = new HashMap<>();
        for (int i = 0; i < parts.length; i += 2) {
            out.put(parts[i], new Color(Integer.parseInt(parts[i + 1], 16)));
        }
        return Map.copyOf(out);
    }

    /** {@code rgb}, {@code rgba}, {@code rrggbb} or {@code rrggbbaa}. */
    private static Color parseHex(String digits) {
        int n = digits.length();
        if (n != 3 && n != 4 && n != 6 && n != 8) {
            return null;
        }
        int[] v = new int[n];
        for (int i = 0; i < n; i++) {
            v[i] = Character.digit(digits.charAt(i), 16);
            if (v[i] < 0 || digits.charAt(i) > 'f') {
                return null;
            }
        }
        if (n < 5) {
            return new Color(v[0] * 17, v[1] * 17, v[2] * 17, n == 4 ? v[3] * 17 : 255);
        }
        return new Color(v[0] * 16 + v[1], v[2] * 16 + v[3], v[4] * 16 + v[5], n == 8 ? v[6] * 16 + v[7] : 255);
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
        boolean points = s.endsWith("pt");
        if (points || s.endsWith("px")) {
            s = s.substring(0, s.length() - 2);
        }
        double n = number(s);
        // A point is 1/72 inch and a CSS pixel 1/96 inch.
        return Double.isNaN(n) ? null : Math.min(MAX_STROKE_WIDTH, points ? n * 4 / 3 : n);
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
        // Stroking makes one piece per dash, so a tiny period exhausts the heap on even a short outline; dashes
        // this fine are not visible as such anyway.
        if (sum < MIN_DASH_PERIOD) {
            return List.of();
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
