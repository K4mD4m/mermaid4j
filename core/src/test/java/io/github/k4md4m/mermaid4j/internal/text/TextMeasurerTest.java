// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.FontRenderContext;
import java.io.IOException;
import java.io.InputStream;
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
        assertEquals(14, TextMeasurer.width("\u4e2d", 14));
        assertEquals(Math.round(0.6 * 14), TextMeasurer.width("\uD83D\uDE00", 14));
        assertEquals(0, TextMeasurer.width("", 14));
    }

    @Test
    void usesFontAdvancesAboveLatin1() {
        assertEquals(5, TextMeasurer.width("\u0142", 14));
        assertEquals(7, TextMeasurer.width("\u0107", 14));
        assertEquals(11, TextMeasurer.width("\u2026", 14));
        assertEquals(5, TextMeasurer.width("\u2019", 14));
        assertEquals(0, TextMeasurer.width("\u200B", 14));
    }

    @Test
    void usesFullWidthForCjkOutsideTheFont() {
        // Ideograph, supplementary plane, Hiragana, Katakana, Hangul, CJK punctuation, full-width form.
        for (int cp : new int[] {0x4E2D, 0x20000, 0x3042, 0x30A2, 0xD55C, 0x3002, 0xFF21}) {
            assertEquals(14, TextMeasurer.width(Character.toString(cp), 14), Integer.toHexString(cp));
        }
    }

    @Test
    void advanceResourceMatchesBundledFont() throws IOException, FontFormatException {
        Font font;
        try (InputStream in = TextMeasurer.class.getResourceAsStream(
                "/io/github/k4md4m/mermaid4j/internal/png/RecursiveSansLnrSt-Regular.ttf")) {
            font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(1000f);
        }
        FontRenderContext context = new FontRenderContext(null, true, true);
        for (int cp = 0x100; cp <= Character.MAX_CODE_POINT; cp++) {
            // The two private-use code points stand for icon boxes, not for glyphs.
            if (cp == LabelText.EMPTY_ICON || cp == LabelText.MISSING_ICON || !font.canDisplay(cp)) {
                continue;
            }
            String text = Character.toString(cp);
            float advance = font.createGlyphVector(context, text).getGlyphMetrics(0).getAdvance();
            // AWT draws these invisible controls with no advance although the font has no glyph for them.
            if (cp >= 0x200C && cp <= 0x206F && advance == 0) {
                continue;
            }
            // At 1000 px the width of one code point is its advance in units per 1000 em.
            assertEquals(Math.round(advance), TextMeasurer.width(text, 1000), Integer.toHexString(cp));
        }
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
    void invisibleCharactersHaveNoWidth() {
        assertSameMeasure("cooperation", "co\u00ADope\u00ADra\u00ADtion");
        assertSameMeasure("abc", "a\u200Cb\u200Cc");
        assertSameMeasure("\u26A0".repeat(3), "\u26A0\uFE0F".repeat(3));
    }

    @Test
    void combiningMarksHaveNoWidth() {
        assertSameMeasure("\u304B".repeat(5), "\u304B\u3099".repeat(5));
        assertSameMeasure("\u0E01".repeat(5), "\u0E01\u0E34".repeat(5));
    }

    /** The added characters change neither the width nor where either kind of layout ends. */
    private static void assertSameMeasure(String plain, String added) {
        assertEquals(TextMeasurer.width(plain, 14), TextMeasurer.width(added, 14), added);
        double[] starts = TextMeasurer.glyphStarts(added, 14);
        assertEquals(TextMeasurer.width(plain, 14), starts[starts.length - 1], added);
        double[] expected = TextMeasurer.fractionalGlyphStarts(plain, 14);
        double[] actual = TextMeasurer.fractionalGlyphStarts(added, 14);
        assertEquals(expected[expected.length - 1], actual[actual.length - 1], 0.0001, added);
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

    @Test
    void breaksAfterHyphens() {
        assertEquals(List.of("customer-", "notification-", "service"),
                TextMeasurer.lines("customer-notification-service", 120, 14));
    }

    @Test
    void keepsMinusSignWithItsNumber() {
        assertEquals(List.of("offset", "-12345678"), TextMeasurer.lines("offset -12345678", 80, 14));
        assertEquals(List.of("(-1)"), TextMeasurer.pieces("(-1)"));
        assertEquals(List.of("2024-", "01-", "02"), TextMeasurer.pieces("2024-01-02"));
        assertEquals(List.of("a-", "-", "(b)c-", "_d"), TextMeasurer.pieces("a--(b)c-_d"));
    }

    @Test
    void breaksAfterQuestionMarkAndDashes() {
        assertEquals(List.of("why?", "because"), TextMeasurer.pieces("why?because"));
        assertEquals(List.of("a\u2013", "b\u2014", "c?", "d"), TextMeasurer.pieces("a\u2013b\u2014c?d"));
        assertEquals(List.of("why?"), TextMeasurer.pieces("why?"));
    }

    @Test
    void doesNotBreakAtSlashOrDot() {
        for (String word : new String[] {"a/b.c,d!e%f\\g\u2011h", "a-/b", "a-.b", "a-\"b", "end-"}) {
            assertEquals(List.of(word), TextMeasurer.pieces(word));
        }
    }
}
