// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import java.util.List;

/**
 * Measures label text for the classic look, where the reference renderer's browser falls back to
 * Liberation Sans. Unlike {@link TextMeasurer}, glyph advances are not rounded one by one: only the
 * total is snapped to the browser's layout unit of 1/64 px. Kerning is not applied.
 *
 * <p>The advance table (units per 2048 em, Regular face) covers printable ASCII and was derived from
 * Liberation Sans (SIL OFL 1.1, see NOTICE). The icon markers of {@link LabelText#displayText()} are
 * 1.25 em wide. Default-ignorable code points and combining marks, as told by
 * {@link TextMeasurer#isDefaultIgnorable} and {@link TextMeasurer#isCombiningMark}, have no width;
 * other code points outside the table use {@link #FALLBACK_ADVANCE}.
 */
public final class ClassicTextMetrics {

    /** Advance, in units per 2048 em, used for code points outside the table; that of a digit. */
    static final int FALLBACK_ADVANCE = 1139;

    private static final int UNITS_PER_EM = 2048;
    private static final int LAYOUT_UNITS_PER_PX = 64;
    private static final int FIRST = 0x20;
    /** An icon box, 1.25 em. */
    private static final int ICON_ADVANCE = UNITS_PER_EM * 5 / 4;

    private static final int[] ADVANCES = {
        569, 569, 727, 1139, 1139, 1821, 1366, 391, 682, 682, 797, 1196, 569, 682, 569, 569,
        1139, 1139, 1139, 1139, 1139, 1139, 1139, 1139, 1139, 1139, 569, 569, 1196, 1196, 1196, 1139,
        2079, 1366, 1366, 1479, 1479, 1366, 1251, 1593, 1479, 569, 1024, 1366, 1139, 1706, 1479, 1593,
        1366, 1593, 1479, 1366, 1251, 1479, 1366, 1933, 1366, 1366, 1251, 569, 569, 569, 961, 1139,
        682, 1139, 1139, 1024, 1139, 1139, 569, 1139, 1139, 455, 455, 1024, 455, 1706, 1139, 1139,
        1139, 1139, 682, 1024, 569, 1139, 1024, 1479, 1024, 1024, 1024, 684, 532, 684, 1196
    };

    private ClassicTextMetrics() {
    }

    /**
     * Returns the width of a single line of text.
     *
     * @param text the text, without line breaks
     * @param fontSizePx the font size in pixels
     * @return the width in pixels, a multiple of 1/64
     */
    public static double width(String text, double fontSizePx) {
        long units = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            units += advance(cp);
        }
        double px = units * fontSizePx / UNITS_PER_EM;
        // Math.round rounds halves up, as the reference widths require.
        return (double) Math.round(px * LAYOUT_UNITS_PER_PX) / LAYOUT_UNITS_PER_PX;
    }

    /**
     * Wraps text like {@link TextMeasurer#lines}, measured with these widths.
     *
     * @param text the text, possibly with line breaks
     * @param maxWidthPx the maximum line width in pixels
     * @param fontSizePx the font size in pixels
     * @return the lines, never empty
     */
    public static List<String> lines(String text, double maxWidthPx, double fontSizePx) {
        return TextMeasurer.wrap(text, maxWidthPx, line -> width(line, fontSizePx));
    }

    /**
     * Returns the height of one label line.
     *
     * @param fontSizePx the font size in pixels
     * @return one and a half times the font size
     */
    public static double lineHeight(double fontSizePx) {
        return 1.5 * fontSizePx;
    }

    private static int advance(int codePoint) {
        if (codePoint == LabelText.EMPTY_ICON || codePoint == LabelText.MISSING_ICON) {
            return ICON_ADVANCE;
        }
        if (TextMeasurer.isDefaultIgnorable(codePoint) || TextMeasurer.isCombiningMark(codePoint)) {
            return 0;
        }
        int index = codePoint - FIRST;
        return index >= 0 && index < ADVANCES.length ? ADVANCES[index] : FALLBACK_ADVANCE;
    }
}
