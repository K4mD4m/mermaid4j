// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.text.MarkdownRows;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class TextPainterTest {

    private static final int SIZE = 160;

    private static BufferedImage canvas() {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, SIZE, SIZE);
        g.dispose();
        return image;
    }

    private static boolean ink(int rgb) {
        return (rgb & 0xFF) < 0xB0 && ((rgb >> 8) & 0xFF) < 0xB0 && ((rgb >> 16) & 0xFF) < 0xB0;
    }

    /** First and last row, then first and last column that hold ink, or null. */
    private static int[] bounds(BufferedImage image) {
        int[] b = {Integer.MAX_VALUE, -1, Integer.MAX_VALUE, -1};
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (ink(image.getRGB(x, y))) {
                    b[0] = Math.min(b[0], y);
                    b[1] = Math.max(b[1], y);
                    b[2] = Math.min(b[2], x);
                    b[3] = Math.max(b[3], x);
                }
            }
        }
        return b[1] < 0 ? null : b;
    }

    private static long inkPixels(BufferedImage image) {
        long n = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                n += ink(image.getRGB(x, y)) ? 1 : 0;
            }
        }
        return n;
    }

    private static BufferedImage paint(List<List<MarkdownRows.Word>> rows, TextPainter.Rows stack) {
        BufferedImage image = canvas();
        Graphics2D g = image.createGraphics();
        TextPainter.paintBlock(g, rows, 14, stack, SIZE / 2.0, SIZE / 2.0);
        g.dispose();
        return image;
    }

    private static List<MarkdownRows.Word> row(String text, boolean bold, boolean italic) {
        return List.of(new MarkdownRows.Word(text, bold, italic));
    }

    @Test
    void drawsNothingForInvisibleCharacters() {
        int[] expected = pixels("ab");
        assertArrayEquals(expected, pixels("a\uFE0Fb"));
        assertArrayEquals(expected, pixels("a\u00ADb"));
    }

    private static int[] pixels(String text) {
        BufferedImage image = paint(List.of(row(text, false, false)), TextPainter.Rows.html(14));
        return image.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
    }

    @Test
    void paintsInkInTheTextColour() {
        BufferedImage image = paint(TextPainter.plainRows("Hello", 120, 14, true), TextPainter.Rows.html(14));
        assertTrue(bounds(image) != null, "text is drawn");
        int darkest = 255;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                darkest = Math.min(darkest, image.getRGB(x, y) & 0xFF);
            }
        }
        assertTrue(darkest < 0x70, "darkest blue channel " + darkest);
    }

    @Test
    void nodeRowsWrapAtTheLayoutWidthAndKeepMarkersAsText() {
        String source = "one two three four five six seven eight **nine** <x> ten";
        List<List<MarkdownRows.Word>> rows = TextPainter.plainRows(source, 120, 14, true);
        assertEquals(TextMeasurer.lines(source, 120, 14).size(), rows.size());
        assertTrue(rows.size() > 2, "wrapped into several rows");
        StringBuilder all = new StringBuilder();
        for (List<MarkdownRows.Word> r : rows) {
            assertEquals(1, r.size());
            assertTrue(TextMeasurer.width(r.get(0).text(), 14) <= 120, r.get(0).text());
            assertFalse(r.get(0).bold());
            all.append(r.get(0).text()).append(' ');
        }
        assertTrue(all.toString().contains("**nine**"), "markers stay text");
        assertTrue(all.toString().contains("<x>"), "other tags stay text");
    }

    @Test
    void edgeRowsWrapAt200() {
        String source = "alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron";
        List<List<MarkdownRows.Word>> rows = TextPainter.edgeRows(source, false, 200, 14, true);
        assertTrue(rows.size() > 1);
        for (List<MarkdownRows.Word> r : rows) {
            assertTrue(TextMeasurer.width(r.get(0).text(), 14) <= 200, r.get(0).text());
        }
        assertEquals(TextMeasurer.lines(source, 200, 14).size(), rows.size());
    }

    @Test
    void wrappedMarkdownRowKeepsTheWrapSpaceInHtmlOnly() {
        String source = "alpha beta gamma delta epsilon zeta eta theta iota kappa";
        List<List<MarkdownRows.Word>> html = TextPainter.edgeRows(source, true, 120, 14, true);
        List<List<MarkdownRows.Word>> svg = TextPainter.edgeRows(source, true, 120, 14, false);
        assertTrue(html.size() > 1, "wrapped");
        assertEquals(svg.size(), html.size());
        for (int i = 0; i < html.size(); i++) {
            String text = text(html.get(i));
            assertEquals(i < html.size() - 1, text.endsWith(" "), text);
            assertEquals(text(svg.get(i)) + (i < html.size() - 1 ? " " : ""), text);
        }
    }

    @Test
    void markdownRowSplitByBrTagHasNoTrailingSpace() {
        List<List<MarkdownRows.Word>> rows = TextPainter.edgeRows("one<br>two", true, 200, 14, true);
        assertEquals(2, rows.size());
        assertEquals("one", text(rows.get(0)));
    }

    private static String text(List<MarkdownRows.Word> row) {
        StringBuilder sb = new StringBuilder();
        for (MarkdownRows.Word w : row) {
            sb.append(w.text());
        }
        return sb.toString();
    }

    @Test
    void markdownEdgeRowsCarryBoldAndItalic() {
        List<List<MarkdownRows.Word>> rows =
                TextPainter.edgeRows("plain **strong** _slanted_", true, 200, 14, true);
        assertEquals(1, rows.size());
        List<MarkdownRows.Word> words = rows.get(0);
        assertEquals(3, words.size());
        assertFalse(words.get(0).bold());
        assertTrue(words.get(1).bold());
        assertTrue(words.get(2).italic());
    }

    @Test
    void boldDrawsMoreInkThanRegular() {
        long regular = inkPixels(paint(List.of(row("Hello", false, false)), TextPainter.Rows.html(14)));
        long bold = inkPixels(paint(List.of(row("Hello", true, false)), TextPainter.Rows.html(14)));
        assertTrue(bold > regular, "bold " + bold + " vs regular " + regular);
    }

    @Test
    void glyphsAreFilledOutlinesWithPartialCoverage() {
        BufferedImage image = paint(List.of(row("Hill", false, false)), TextPainter.Rows.html(14));
        boolean partial = false;
        for (int y = 0; y < image.getHeight() && !partial; y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int v = image.getRGB(x, y) & 0xFF;
                partial |= v > 0x40 && v < 0xF0;
            }
        }
        assertTrue(partial, "edges are anti-aliased");
    }

    @Test
    void italicLeansRight() {
        int[] upright = bounds(paint(List.of(row("Hill", false, false)), TextPainter.Rows.html(14)));
        int[] slanted = bounds(paint(List.of(row("Hill", false, true)), TextPainter.Rows.html(14)));
        assertTrue(slanted[3] > upright[3], "right edge moves right");
        assertEquals(upright[0], slanted[0], 0, "same top");
        assertEquals(upright[1], slanted[1], 0, "same bottom");
    }

    @Test
    void htmlRowsAre21Apart() {
        assertEquals(21, rowGap(TextPainter.Rows.html(14)), 1);
    }

    @Test
    void htmlRowsAreFlaggedAndSvgRowsAreNot() {
        assertTrue(TextPainter.Rows.html(14).html());
        assertFalse(TextPainter.Rows.svg(14).html());
    }

    @Test
    void snapsHtmlBaselineToWholeDevicePixels() {
        // s = 0.5, translate -3: device y of baseline 15 is 4.5, which rounds half up to 5.
        AffineTransform t = new AffineTransform(0.5, 0, 0, 0.5, 0, -3);
        assertEquals(16, TextPainter.snapToPixel(t, 15), 1e-9);
        // 14.9 -> device 4.45 -> 4, back in diagram coordinates 14.
        assertEquals(14, TextPainter.snapToPixel(t, 14.9), 1e-9);
        assertEquals(14, TextPainter.snapToPixel(t, 14), 1e-9);
    }

    @Test
    void htmlRowIsPaintedOnTheSnappedBaseline() {
        // Scale 0.5 puts baseline 15 + top on a half pixel; the ink must end on the rounded row.
        BufferedImage snapped = paintScaled(TextPainter.Rows.html(14), 0.5, 20.4);
        BufferedImage same = paintScaled(TextPainter.Rows.html(14), 0.5, 20.0);
        assertEquals(bounds(same)[1], bounds(snapped)[1], "baseline snapped to the same pixel");
    }

    @Test
    void rowsAreSnappedOnlyWhenTheyAreHtml() {
        // Same geometry with and without the flag: whole-pixel leading, so only the snapping can differ.
        boolean differs = false;
        for (double cy = 20; cy < 22; cy += 0.1) {
            BufferedImage snapped = paintScaled(new TextPainter.Rows(21, 21, true), 0.5, cy);
            BufferedImage raw = paintScaled(new TextPainter.Rows(21, 21, false), 0.5, cy);
            differs |= !sameImage(snapped, raw);
        }
        assertTrue(differs, "unflagged rows keep their fractional baseline");
        assertTrue(sameImage(paintScaled(TextPainter.Rows.html(14), 0.5, 20.0),
                paintScaled(TextPainter.Rows.html(14), 0.5, 20.4)));
    }

    private static boolean sameImage(BufferedImage a, BufferedImage b) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static BufferedImage paintScaled(TextPainter.Rows stack, double scale, double cy) {
        BufferedImage image = canvas();
        Graphics2D g = image.createGraphics();
        g.scale(scale, scale);
        TextPainter.paintBlock(g, List.of(row("H", false, false)), 14, stack, 20, cy);
        g.dispose();
        return image;
    }

    @Test
    void svgRowsAreOnePointOneEmApart() {
        assertEquals(15.4, rowGap(TextPainter.Rows.svg(14)), 1);
    }

    /** The distance between the tops of the ink of two rows of capital H. */
    private static double rowGap(TextPainter.Rows stack) {
        BufferedImage image = paint(List.of(row("H", false, false), row("H", false, false)), stack);
        int first = -1;
        int second = -1;
        boolean previous = false;
        for (int y = 0; y < SIZE; y++) {
            boolean has = false;
            for (int x = 0; x < SIZE; x++) {
                has |= ink(image.getRGB(x, y));
            }
            if (has && !previous) {
                if (first < 0) {
                    first = y;
                } else {
                    second = y;
                }
            }
            previous = has;
        }
        assertTrue(second > first, "two separate rows of ink");
        return second - first;
    }

    @Test
    void missingGlyphIsDrawnAsABoxNotFromAPlatformFont() {
        // U+2603 is not in the bundled font; the placeholder is a hollow box inside the glyph's advance.
        String text = "\u2603";
        assertFalse(PngFont.regular(14).canDisplay(text.codePointAt(0)));
        BufferedImage image = paint(List.of(row(text, false, false)), TextPainter.Rows.html(14));
        int[] b = bounds(image);
        assertTrue(b != null, "a placeholder is drawn");
        double advance = TextMeasurer.width(text, 14);
        assertTrue(b[3] - b[2] + 1 <= advance, "box width " + (b[3] - b[2] + 1) + " within advance " + advance);
        assertTrue(b[1] - b[0] > 5, "box has height");
    }

    @Test
    void restoresGraphicsState() {
        BufferedImage image = canvas();
        Graphics2D g = image.createGraphics();
        Font font = new Font(Font.MONOSPACED, Font.BOLD, 11);
        g.setFont(font);
        g.setColor(Color.RED);
        g.setStroke(new BasicStroke(3));
        g.translate(5, 7);
        AffineTransform transform = g.getTransform();
        Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
        TextPainter.paintBlock(g, List.of(row("Hi \u2603", false, true)), 14, TextPainter.Rows.html(14), 50, 50);
        TextPainter.paintLine(g, "Title", 18, 50, 100);
        assertEquals(font, g.getFont());
        assertEquals(Color.RED, g.getColor());
        assertEquals(3f, ((BasicStroke) g.getStroke()).getLineWidth());
        assertEquals(transform, g.getTransform());
        assertEquals(aa, g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING));
        g.dispose();
    }

    @Test
    void titleGlyphsUseFractionalAdvances() {
        String text = "Diagram title";
        double[] fractional = TextMeasurer.fractionalGlyphStarts(text, 18);
        double rounded = TextMeasurer.width(text, 18);
        double width = fractional[fractional.length - 1];
        assertTrue(Math.abs(width - rounded) > 0.25, "advances are not whole pixels: " + width + " vs " + rounded);
        BufferedImage image = canvas();
        Graphics2D g = image.createGraphics();
        TextPainter.paintLine(g, text, 18, 80, 100);
        g.dispose();
        int[] b = bounds(image);
        assertTrue(b != null, "title is drawn");
        double left = 80 - width / 2;
        assertTrue(Math.abs(b[2] - left) <= 2, "ink starts near " + left + " but at " + b[2]);
        assertTrue(Math.abs(b[3] + 1 - (80 + width / 2)) <= 2, "ink ends near " + (80 + width / 2) + " but at " + b[3]);
    }

    @Test
    void lineBreakTagsSplitNodeAndEdgeLabelsIntoTwoRows() {
        assertEquals(2, TextPainter.plainRows("a<br>b", 200, 14, true).size());
        assertEquals(2, TextPainter.edgeRows("a<br>b", false, 200, 14, true).size());
    }

    @Test
    void htmlRowEndedByAWrapIsCentredWithItsTrailingSpace() {
        List<List<MarkdownRows.Word>> rows = TextPainter.plainRows("Hello world", 50, 14, true);
        assertEquals(List.of("Hello ", "world"), texts(rows));
        assertEquals(List.of("Hello ", "world"),
                texts(TextPainter.edgeRows("Hello world", false, 50, 14, true)));
        TextPainter.Rows html = TextPainter.Rows.html(14);
        int bare = bounds(paint(List.of(row("Hello", false, false)), html))[2];
        int wrapped = bounds(paint(List.of(rows.get(0)), html))[2];
        double space = TextMeasurer.width("Hello ", 14) - TextMeasurer.width("Hello", 14);
        assertEquals(bare - space / 2, wrapped, 0.5);
    }

    @Test
    void rowsNotEndedByAWrapAtASpaceGetNoTrailingSpace() {
        assertEquals(List.of("Hello", "world"), texts(TextPainter.plainRows("Hello<br>world", 200, 14, true)));
        assertEquals(List.of("Hello-", "world"), texts(TextPainter.plainRows("Hello-world", 50, 14, true)));
        assertEquals(List.of("Hello", "world"), texts(TextPainter.plainRows("Hello world", 50, 14, false)));
    }

    private static List<String> texts(List<List<MarkdownRows.Word>> rows) {
        return rows.stream().map(r -> r.get(0).text()).toList();
    }

    @Test
    void titleRowShowsALineBreakAsASpace() {
        for (String source : new String[] {"a<br>b", "a\\nb", "a\nb"}) {
            assertEquals(List.of(row("a b", false, false)), TextPainter.titleRow(source), source);
        }
    }

    @Test
    void markdownEdgeRowsDecodeEntityCodes() {
        List<List<MarkdownRows.Word>> rows = TextPainter.edgeRows("x #35;#35;#35; y", true, 200, 14, true);
        assertEquals(List.of("x", "###", "y"), rows.get(0).stream().map(w -> w.text().strip()).toList());
    }

    private static BufferedImage paintStyled(String declaration, TextPainter.Rows stack) {
        BufferedImage image = canvas();
        Graphics2D g = image.createGraphics();
        TextPainter.paintBlock(g, List.of(row("a b", false, false)), 14, stack, SIZE / 2.0, SIZE / 2.0,
                PngStyle.parse(List.of(declaration)));
        g.dispose();
        return image;
    }

    @Test
    void styleMakesRowsBold() {
        TextPainter.Rows html = TextPainter.Rows.html(14);
        long regular = inkPixels(paintStyled("font-weight:normal", html));
        assertTrue(inkPixels(paintStyled("font-weight:bold", html)) > regular);
        TextPainter.Rows svg = TextPainter.Rows.svg(14);
        assertEquals(inkPixels(paintStyled("font-weight:normal", svg)),
                inkPixels(paintStyled("font-weight:bold", svg)));
    }

    @Test
    void styleUnderlinesRows() {
        TextPainter.Rows html = TextPainter.Rows.html(14);
        int[] plain = bounds(paintStyled("text-decoration:none", html));
        BufferedImage underlined = paintStyled("text-decoration:underline", html);
        assertTrue(bounds(underlined)[1] > plain[1], "line lies below the letters");
        BufferedImage struck = paintStyled("text-decoration:line-through", html);
        int middle = SIZE / 2;
        // The space between the letters has ink only if a line crosses it.
        assertTrue(!hasInkInColumn(paintStyled("text-decoration:none", html), middle));
        assertTrue(hasInkInColumn(underlined, middle));
        assertTrue(hasInkInColumn(struck, middle));
    }

    private static boolean hasInkInColumn(BufferedImage image, int x) {
        for (int y = 0; y < image.getHeight(); y++) {
            if (ink(image.getRGB(x, y))) {
                return true;
            }
        }
        return false;
    }
}
