// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

/**
 * Measures label widths the way the reference renderer's browser does for the Recursive font:
 * every glyph advance is rounded to whole pixels, without kerning.
 *
 * <p>The advance table (units per 1000 em, wght 400) covers U+0020..U+00FF and was derived from the
 * Recursive Variable font (SIL OFL 1.1, see NOTICE). Other code points use {@link #FALLBACK_ADVANCE}.
 */
public final class TextMeasurer {

    /** Advance, in units per 1000 em, used for code points outside the table. */
    static final int FALLBACK_ADVANCE = 600;

    private static final int FIRST = 0x20;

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

    private TextMeasurer() {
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
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            sum += Math.round(advance(cp) * fontSizePx / 1000);
        }
        return sum;
    }

    private static int advance(int codePoint) {
        int index = codePoint - FIRST;
        return index >= 0 && index < ADVANCES.length ? ADVANCES[index] : FALLBACK_ADVANCE;
    }
}
