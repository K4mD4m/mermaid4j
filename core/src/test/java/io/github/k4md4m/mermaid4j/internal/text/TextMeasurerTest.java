// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class TextMeasurerTest {

    @Test
    void measuresRecursiveLabels() {
        assertEquals(112, TextMeasurer.width("This is the text!", 14));
        assertEquals(107, TextMeasurer.width("This is the text", 14));
        assertEquals(70, TextMeasurer.width("subgraph1", 14));
        assertEquals(62, TextMeasurer.width("My Group", 14));
        assertEquals(37, TextMeasurer.width("three", 14));
        assertEquals(26, TextMeasurer.width("two", 14));
        assertEquals(63, TextMeasurer.width("Link text", 14));
        assertEquals(53, TextMeasurer.width("Storage", 14));
        assertEquals(17, TextMeasurer.width("No", 14));
    }

    @Test
    void svgTextHeightMatchesMermaidRows() {
        assertEquals(32.4, TextMeasurer.svgTextHeight(2, 14), 0.1);
        assertEquals(17, TextMeasurer.svgTextHeight(1, 14), 0.1);
        assertEquals(47.8, TextMeasurer.svgTextHeight(3, 14), 0.1);
    }

    @Test
    void appliesKerningPairs() {
        assertEquals(24, TextMeasurer.width("Yes", 14));
        assertEquals(38, TextMeasurer.width("token", 14));
    }

    @Test
    void usesFallbackAdvanceOutsideTable() {
        assertEquals(Math.round(0.6 * 14), TextMeasurer.width("\u4e2d", 14));
        assertEquals(Math.round(0.6 * 14), TextMeasurer.width("\uD83D\uDE00", 14));
        assertEquals(0, TextMeasurer.width("", 14));
    }

    @Test
    void wrapCountsTrailingSpaceOfInnerWord() {
        assertEquals(List.of("This is the", "(text) in the box"),
                TextMeasurer.lines("This is the (text) in the box", 120, 14));
    }

    @Test
    void wrapsLongLabelGreedily() {
        assertEquals(List.of("This is the text", "in the box"),
                TextMeasurer.lines("This is the text in the box", 120, 14));
    }

    @Test
    void keepsLabelThatFitsOnOneLine() {
        assertEquals(List.of("Link text"), TextMeasurer.lines("Link text", 120, 14));
    }

    @Test
    void honoursExplicitBreaksAndOverlongWords() {
        assertEquals(List.of("a", "b"), TextMeasurer.lines("a\nb", 120, 14));
        assertEquals(List.of("supercalifragilistic", "x"),
                TextMeasurer.lines("supercalifragilistic x", 50, 14));
    }

    @Test
    void lineHeightIsOneAndAHalfFontSize() {
        assertEquals(21, TextMeasurer.lineHeight(14));
    }

    @Test
    void glyphPositionsMatchTextMeasurer() {
        String text = "This is the text!";
        double[] starts = TextMeasurer.glyphStarts(text, 14);
        assertEquals(text.length() + 1, starts.length);
        assertEquals(112, TextMeasurer.width(text, 14));
        assertEquals(112, starts[text.length()]);
        // The start of a glyph is the width up to and including it, less its own advance.
        for (int i = 1; i <= text.length(); i++) {
            double expected = TextMeasurer.width(text.substring(0, i), 14)
                    - TextMeasurer.width(text.substring(i - 1, i), 14);
            assertEquals(expected, starts[i - 1], 0.0001, "start of glyph " + (i - 1));
        }
    }

    @Test
    void glyphStartsCountSurrogatePairsOnce() {
        double[] starts = TextMeasurer.glyphStarts("a\uD83D\uDE00b", 14);
        assertEquals(4, starts.length);
        assertEquals(TextMeasurer.width("a\uD83D\uDE00b", 14), starts[3]);
    }

    @Test
    void iconBoxIsOnePointTwoFiveEmWide() {
        String text = LabelText.parse("a fa:fa-ban b").displayText();
        assertEquals(TextMeasurer.width("a  b", 14) + 17.5, TextMeasurer.width(text, 14));
    }

    @Test
    void heartAdvancesTwelvePixels() {
        assertEquals(12, TextMeasurer.width("\u2764", 14));
    }

    @Test
    @Timeout(value = 3, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void unlimitedWidthIsLinear() {
        String text = "ab ".repeat(16_000).strip();
        assertEquals(List.of(text), TextMeasurer.lines(text, Double.MAX_VALUE, 14));
        assertEquals(List.of(text), TextMeasurer.lines(text, Double.POSITIVE_INFINITY, 14));
    }
}
