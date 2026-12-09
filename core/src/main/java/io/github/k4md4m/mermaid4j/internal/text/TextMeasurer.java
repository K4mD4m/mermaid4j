// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import java.util.ArrayList;
import java.util.List;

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
     * Wraps text greedily at a maximum width. Explicit line breaks ({@code \n}) are kept first; each
     * resulting line is then split at spaces. A word wider than the limit stays alone on its line.
     *
     * @param text the text, possibly with line breaks
     * @param maxWidthPx the maximum line width in pixels
     * @param fontSizePx the font size in pixels
     * @return the lines, never empty
     */
    public static List<String> lines(String text, double maxWidthPx, double fontSizePx) {
        List<String> result = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            wrapParagraph(paragraph, maxWidthPx, fontSizePx, result);
        }
        return result;
    }

    private static void wrapParagraph(String paragraph, double maxWidthPx, double fontSizePx,
            List<String> out) {
        StringBuilder line = new StringBuilder();
        for (String word : paragraph.split(" +")) {
            if (word.isEmpty()) {
                continue;
            }
            if (line.length() > 0
                    && width(line + " " + word, fontSizePx) > maxWidthPx) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word);
        }
        out.add(line.toString());
    }

    private static int advance(int codePoint) {
        int index = codePoint - FIRST;
        return index >= 0 && index < ADVANCES.length ? ADVANCES[index] : FALLBACK_ADVANCE;
    }
}
