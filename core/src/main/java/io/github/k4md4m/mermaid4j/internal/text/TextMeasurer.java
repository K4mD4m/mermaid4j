// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Measures label widths the way the reference renderer's browser does for the Recursive font:
 * every glyph advance and every kerning value is rounded to whole pixels on its own.
 *
 * <p>The advance table (units per 1000 em, wght 400) covers U+0020..U+00FF and was derived from the
 * Recursive Variable font (SIL OFL 1.1, see NOTICE). Above U+00FF the advances of the bundled static font
 * are read from the resource {@code recursive-advances.txt}; full-width code points that the font lacks
 * use {@link #FULL_WIDTH_ADVANCE}, all others {@link #FALLBACK_ADVANCE}.
 * Default-ignorable code points, and non-spacing or enclosing marks outside the tables, have no advance.
 * Kerning applies between the neighbours of a default-ignorable code point.
 * Kerning pairs exist for printable ASCII only and are read from the bundled resource
 * {@code recursive-kerning.txt}.
 */
public final class TextMeasurer {

    /** Advance, in units per 1000 em, used for code points outside the tables. */
    static final int FALLBACK_ADVANCE = 600;
    /** Advance of a CJK or full-width code point drawn by a fallback font: one em. */
    static final int FULL_WIDTH_ADVANCE = 1000;

    /** First and last code point of each block of full-width characters, in ascending order. */
    private static final int[] FULL_WIDTH = {
        0x1100, 0x115F, // Hangul Jamo initials
        0x2E80, 0x303E, // CJK radicals, symbols and punctuation
        0x3041, 0x33FF, // Hiragana, Katakana, Hangul compatibility Jamo, enclosed CJK
        0x3400, 0x4DBF, 0x4E00, 0x9FFF, // CJK ideographs
        0xA000, 0xA4CF, // Yi
        0xAC00, 0xD7A3, // Hangul syllables
        0xF900, 0xFAFF, // CJK compatibility ideographs
        0xFE10, 0xFE19, 0xFE30, 0xFE6F, // vertical and small forms
        0xFF00, 0xFF60, 0xFFE0, 0xFFE6, // full-width forms
        0x1B000, 0x1B16F, // Kana supplement and extensions
        0x20000, 0x3FFFD // supplementary ideographic planes
    };

    private static final int FIRST = 0x20;
    /** U+2764 is not in the font; the browser draws it from a fallback font with a 12 px advance at 14 px. */
    static final int HEART = 0x2764;
    private static final int HEART_ADVANCE = 838;

    private static final int[] ADVANCES = {
        300, 350, 600, 600, 600, 600, 600, 350, 400, 400, 600, 600, 350, 450, 350, 600,
        600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 350, 350, 600, 600, 600, 600,
        1050, 650, 600, 600, 650, 550, 550, 650, 650, 500, 500, 600, 550, 800, 650, 650,
        600, 650, 600, 600, 600, 650, 650, 950, 600, 650, 600, 450, 600, 450, 600, 600,
        350, 600, 600, 500, 600, 600, 400, 600, 600, 350, 350, 600, 350, 850, 600, 600,
        600, 600, 450, 550, 500, 600, 600, 800, 600, 600, 550, 550, 300, 550, 600, 600,
        600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600,
        600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600,
        300, 350, 600, 600, 600, 600, 350, 600, 600, 600, 600, 600, 600, 600, 600, 600,
        600, 600, 400, 400, 600, 600, 600, 350, 600, 400, 600, 600, 800, 800, 800, 600,
        650, 650, 650, 650, 650, 650, 800, 600, 550, 550, 550, 550, 500, 500, 500, 500,
        650, 650, 650, 650, 650, 650, 650, 600, 650, 650, 650, 650, 650, 650, 600, 600,
        600, 600, 600, 600, 600, 600, 850, 500, 600, 600, 600, 600, 350, 350, 350, 350,
        600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600, 600
    };

    private static final int ASCII_FIRST = 0x20;
    private static final int ASCII_LAST = 0x7E;
    private static final int ASCII_COUNT = ASCII_LAST - ASCII_FIRST + 1;

    /** Kerning in units per 1000 em, indexed by (left - 0x20) * ASCII_COUNT + (right - 0x20). */
    private static final short[] KERNING = loadKerning();

    /** Advances above U+00FF: ranges in ascending order as first, last, units per 1000 em. */
    private static final int[][] EXTENDED = loadAdvances();

    private TextMeasurer() {
    }

    /**
     * A wrapped line.
     *
     * @param text the line, without the space it was broken at
     * @param wrappedAtSpace whether the line ended because the next word did not fit, at a space between words;
     *        false for the last line, a line ended by a line break and a break inside a word
     */
    public record Line(String text, boolean wrappedAtSpace) {}

    /**
     * Tells whether a code point is default-ignorable: an invisible format character or variation selector
     * that takes no room and leaves no ink.
     *
     * @param codePoint the code point
     * @return whether it is ignored
     */
    public static boolean isDefaultIgnorable(int codePoint) {
        return codePoint == 0x00AD || codePoint == 0x034F || codePoint == 0x061C
                || codePoint >= 0x200B && codePoint <= 0x200F
                || codePoint >= 0x202A && codePoint <= 0x202E
                || codePoint >= 0x2060 && codePoint <= 0x206F
                || codePoint >= 0xFE00 && codePoint <= 0xFE0F
                || codePoint == 0xFEFF
                || codePoint >= 0xE0000 && codePoint <= 0xE0FFF;
    }

    /**
     * Tells whether a code point is a mark that sits on the preceding character.
     *
     * @param codePoint the code point
     * @return whether it is a non-spacing or enclosing mark
     */
    public static boolean isCombiningMark(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK;
    }

    /**
     * Returns the width of a single line of text.
     *
     * @param text the text, without line breaks
     * @param fontSizePx the font size in pixels
     * @return the width in pixels, an integer-valued number
     */
    public static double width(String text, double fontSizePx) {
        double sum = 0;
        int previous = -1;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            sum += advancePx(cp, fontSizePx);
            sum += Math.round(kerning(previous, cp) * fontSizePx / 1000);
            previous = isDefaultIgnorable(cp) ? previous : cp;
        }
        return sum;
    }

    /**
     * Returns where each code point of a line starts, using the same rounded advances and kerning as
     * {@link #width(String, double)}.
     *
     * @param text the text, without line breaks
     * @param fontSizePx the font size in pixels
     * @return one start per code point, then the end of the text, so the last value equals the width
     */
    public static double[] glyphStarts(String text, double fontSizePx) {
        double[] starts = new double[text.codePointCount(0, text.length()) + 1];
        double sum = 0;
        int previous = -1;
        int n = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            sum += Math.round(kerning(previous, cp) * fontSizePx / 1000);
            starts[n++] = sum;
            sum += advancePx(cp, fontSizePx);
            previous = isDefaultIgnorable(cp) ? previous : cp;
        }
        starts[n] = sum;
        return starts;
    }

    /**
     * Returns where each code point of a line starts when advances and kerning are not rounded, as the
     * browser lays out SVG {@code <text>} (HTML labels round each advance, see {@link #glyphStarts}).
     *
     * @param text the text, without line breaks
     * @param fontSizePx the font size in pixels
     * @return one start per code point, then the end of the text
     */
    public static double[] fractionalGlyphStarts(String text, double fontSizePx) {
        double[] starts = new double[text.codePointCount(0, text.length()) + 1];
        double sum = 0;
        int previous = -1;
        int n = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            sum += kerning(previous, cp) * fontSizePx / 1000;
            starts[n++] = sum;
            sum += cp == LabelText.EMPTY_ICON || cp == LabelText.MISSING_ICON
                    ? 1.25 * fontSizePx : advance(cp) * fontSizePx / 1000;
            previous = isDefaultIgnorable(cp) ? previous : cp;
        }
        starts[n] = sum;
        return starts;
    }

    /**
     * Returns the line height used for wrapped labels.
     *
     * @param fontSizePx the font size in pixels
     * @return one and a half times the font size
     */
    public static double lineHeight(double fontSizePx) {
        return 1.5 * fontSizePx;
    }

    /**
     * Returns the height of an SVG {@code <text>} label (htmlLabels off), as the browser reports it for
     * the bounding box of the text element. Rows are {@code tspan}s placed {@code 1.1em} apart (see
     * {@code createText.ts}); the last row adds the glyph box of one line, 17px at 14px.
     *
     * @param rows the number of rows, at least one
     * @param fontSizePx the font size in pixels
     * @return the height in pixels, 32.4 for two rows at 14px
     */
    public static double svgTextHeight(int rows, double fontSizePx) {
        return (Math.max(rows, 1) - 1) * 1.1 * fontSizePx + fontSizePx * 17 / 14;
    }

    /**
     * Wraps text greedily at a maximum width. Explicit line breaks ({@code \n}) are kept first; each
     * resulting line is then split at spaces and at the break points inside words, such as after a hyphen.
     * A piece of a word wider than the limit stays alone on its line.
     *
     * @param text the text, possibly with line breaks
     * @param maxWidthPx the maximum line width in pixels
     * @param fontSizePx the font size in pixels
     * @return the lines, never empty
     */
    public static List<String> lines(String text, double maxWidthPx, double fontSizePx) {
        return wrap(text, maxWidthPx, line -> width(line, fontSizePx));
    }

    /**
     * Wraps text like {@link #lines} and tells which lines ended at a wrap. A browser that keeps the spaces of
     * a wrapped label ({@code white-space: break-spaces}) leaves the space at such a break on the line.
     *
     * @param text the text, possibly with line breaks
     * @param maxWidthPx the maximum line width in pixels
     * @param fontSizePx the font size in pixels
     * @return the lines, never empty
     */
    public static List<Line> wrappedLines(String text, double maxWidthPx, double fontSizePx) {
        return breakLines(text, maxWidthPx, line -> width(line, fontSizePx));
    }

    /** The wrapping of {@link #lines}, with the widths of the caller's font. */
    static List<String> wrap(String text, double maxWidthPx, ToDoubleFunction<String> width) {
        return breakLines(text, maxWidthPx, width).stream().map(Line::text).toList();
    }

    private static List<Line> breakLines(String text, double maxWidthPx, ToDoubleFunction<String> width) {
        List<Line> result = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            wrapParagraph(paragraph, maxWidthPx, width, result);
        }
        return result;
    }

    private static void wrapParagraph(String paragraph, double maxWidthPx, ToDoubleFunction<String> width,
            List<Line> out) {
        StringBuilder line = new StringBuilder();
        String[] words = paragraph.split(" +");
        int last = words.length - 1;
        // Without a limit nothing wraps, and measuring the growing line for every word is quadratic.
        boolean limited = maxWidthPx < Double.MAX_VALUE;
        while (last >= 0 && words[last].isEmpty()) {
            last--;
        }
        for (int i = 0; i <= last; i++) {
            String word = words[i];
            if (word.isEmpty()) {
                continue;
            }
            List<String> pieces = limited ? pieces(word) : List.of(word);
            for (int j = 0; j < pieces.size(); j++) {
                String space = j == 0 && line.length() > 0 ? " " : "";
                if (limited && line.length() > 0) {
                    // An inner word is followed by a space in the HTML label, and that space counts too.
                    String after = i < last && j == pieces.size() - 1 ? " " : "";
                    if (width.applyAsDouble(line + space + pieces.get(j) + after) > maxWidthPx) {
                        out.add(new Line(line.toString(), j == 0));
                        line.setLength(0);
                        space = "";
                    }
                }
                line.append(space).append(pieces.get(j));
            }
        }
        out.add(new Line(line.toString(), false));
    }

    /** Cuts a word where the browser may end a row inside it; a word without such a place is one piece. */
    static List<String> pieces(String word) {
        List<String> pieces = new ArrayList<>();
        int start = 0;
        for (int i = 1; i < word.length(); i++) {
            if (breaksBefore(word, i)) {
                pieces.add(word.substring(start, i));
                start = i;
            }
        }
        pieces.add(word.substring(start));
        return pieces;
    }

    /** The rule measured in Chrome for the position before {@code word.charAt(i)}, with {@code i > 0}. */
    private static boolean breaksBefore(String word, int i) {
        char previous = word.charAt(i - 1);
        if (previous != '-' && previous != '?' && previous != '\u2013' && previous != '\u2014') {
            return false;
        }
        int next = word.codePointAt(i);
        if (previous == '-') {
            if (next == '(' || next == '_' || next == '-') {
                return true;
            }
            // A minus sign stays with its number; a hyphen between a word or number and digits may break.
            if (Character.isDigit(next)) {
                return i > 1 && Character.isLetterOrDigit(word.codePointBefore(i - 1));
            }
        }
        return Character.isLetterOrDigit(next);
    }

    /** An icon box is 1.25 em wide, not rounded; every other advance is rounded to a whole pixel. */
    private static double advancePx(int cp, double fontSizePx) {
        if (cp == LabelText.EMPTY_ICON || cp == LabelText.MISSING_ICON) {
            return 1.25 * fontSizePx;
        }
        return Math.round(advance(cp) * fontSizePx / 1000);
    }

    private static int advance(int codePoint) {
        if (codePoint == HEART) {
            return HEART_ADVANCE;
        }
        if (isDefaultIgnorable(codePoint)) {
            return 0;
        }
        int index = codePoint - FIRST;
        if (index >= 0 && index < ADVANCES.length) {
            return ADVANCES[index];
        }
        return extendedAdvance(codePoint);
    }

    private static int extendedAdvance(int codePoint) {
        int low = 0;
        int high = EXTENDED.length - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (codePoint < EXTENDED[mid][0]) {
                high = mid - 1;
            } else if (codePoint > EXTENDED[mid][1]) {
                low = mid + 1;
            } else {
                return EXTENDED[mid][2];
            }
        }
        if (isCombiningMark(codePoint)) {
            return 0;
        }
        return isFullWidth(codePoint) ? FULL_WIDTH_ADVANCE : FALLBACK_ADVANCE;
    }

    private static boolean isFullWidth(int codePoint) {
        for (int i = 0; i < FULL_WIDTH.length; i += 2) {
            if (codePoint >= FULL_WIDTH[i] && codePoint <= FULL_WIDTH[i + 1]) {
                return true;
            }
        }
        return false;
    }

    private static int kerning(int left, int right) {
        if (left < ASCII_FIRST || left > ASCII_LAST || right < ASCII_FIRST || right > ASCII_LAST) {
            return 0;
        }
        return KERNING[(left - ASCII_FIRST) * ASCII_COUNT + (right - ASCII_FIRST)];
    }

    private static short[] loadKerning() {
        short[] table = new short[ASCII_COUNT * ASCII_COUNT];
        for (String line : dataLines("recursive-kerning.txt")) {
            parseKerningLine(line, table);
        }
        return table;
    }

    private static int[][] loadAdvances() {
        return dataLines("recursive-advances.txt").stream()
                .map(TextMeasurer::parseAdvanceLine)
                .toArray(int[][]::new);
    }

    private static int[] parseAdvanceLine(String line) {
        String[] parts = line.split(" ");
        String[] range = parts[0].split("-");
        return new int[] {
            Integer.parseInt(range[0], 16),
            Integer.parseInt(range[range.length - 1], 16),
            Integer.parseInt(parts[1])
        };
    }

    /** The lines of a bundled resource without blank lines and comments. */
    private static List<String> dataLines(String resource) {
        try (InputStream in = TextMeasurer.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + resource);
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.US_ASCII));
            return reader.lines().filter(line -> !line.isEmpty() && line.charAt(0) != '#').toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void parseKerningLine(String line, short[] table) {
        String[] parts = line.split(" ");
        int left = Integer.parseInt(parts[0], 16) - ASCII_FIRST;
        for (int i = 1; i < parts.length; i++) {
            int colon = parts[i].indexOf(':');
            int right = Integer.parseInt(parts[i].substring(0, colon), 16) - ASCII_FIRST;
            table[left * ASCII_COUNT + right] = Short.parseShort(parts[i].substring(colon + 1));
        }
    }
}
