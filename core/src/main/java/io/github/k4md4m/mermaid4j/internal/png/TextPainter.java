// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.MarkdownRows;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.LineMetrics;
import java.awt.geom.AffineTransform;
import java.util.List;

/**
 * Draws label text with {@code java.awt}. Every glyph is placed at the x that {@link TextMeasurer} gives it,
 * so the ink lies where the layout expects it whatever the platform's own text layout would do.
 */
final class TextPainter {

    /** The text colour of the reference stylesheet's neo look. */
    static final Color INK = Color.decode("#28253D");
    /** Horizontal shear of the fake italic: the top of a glyph moves right by this fraction of its height. */
    private static final double ITALIC_SHEAR = -0.2;

    private TextPainter() {
    }

    /**
     * How the rows of a text block are stacked.
     *
     * @param firstLine the height of the box of the first row
     * @param pitch the distance between two baselines
     */
    record Rows(double firstLine, double pitch) {

        /** HTML labels: every row is a line box of 1.5 times the font size. */
        static Rows html(double fontPx) {
            return new Rows(1.5 * fontPx, 1.5 * fontPx);
        }

        /** SVG text labels: rows 1.1em apart, the first in the 17px glyph box of 14px text. */
        static Rows svg(double fontPx) {
            return new Rows(fontPx * 17 / 14, 1.1 * fontPx);
        }

        double height(int rows) {
            return firstLine + (Math.max(rows, 1) - 1) * pitch;
        }
    }

    /**
     * Draws a wrapped label centred on a point.
     *
     * @param g the graphics to paint on, in diagram coordinates
     * @param source the label as written in the diagram
     * @param markdown whether {@code *} and {@code _} mark bold and italic words
     * @param wrap the width at which rows wrap
     * @param fontPx the font size in pixels
     * @param rows how rows are stacked
     * @param cx the horizontal centre of the block
     * @param cy the vertical centre of the block
     */
    static void paintBlock(Graphics2D g, String source, boolean markdown, double wrap, double fontPx, Rows rows,
            double cx, double cy) {
        String text = LabelText.parse(source).plainText();
        List<List<MarkdownRows.Word>> split = MarkdownRows.split(text, markdown, wrap, fontPx);
        double top = cy - rows.height(split.size()) / 2;
        for (int i = 0; i < split.size(); i++) {
            double lineTop = top + (i == 0 ? 0 : rows.firstLine() + (i - 1) * rows.pitch());
            double lineHeight = i == 0 ? rows.firstLine() : rows.pitch();
            double baseline = lineTop + (lineHeight - contentHeight(g, fontPx)) / 2 + ascent(g, fontPx);
            paintRow(g, split.get(i), cx, baseline, fontPx);
        }
    }

    /**
     * Draws one line of plain text centred on a point.
     *
     * @param g the graphics to paint on, in diagram coordinates
     * @param source the text as written in the diagram
     * @param fontPx the font size in pixels
     * @param cx the horizontal centre
     * @param baseline the y of the baseline
     */
    static void paintLine(Graphics2D g, String source, double fontPx, double cx, double baseline) {
        String text = LabelText.parse(source).plainText();
        paintRow(g, List.of(new MarkdownRows.Word(text, false, false)), cx, baseline, fontPx);
    }

    private static void paintRow(Graphics2D g, List<MarkdownRows.Word> row, double cx, double baseline,
            double fontPx) {
        StringBuilder sb = new StringBuilder();
        for (MarkdownRows.Word w : row) {
            sb.append(w.text());
        }
        String text = sb.toString();
        double[] starts = TextMeasurer.glyphStarts(text, fontPx);
        double left = cx - starts[starts.length - 1] / 2;
        Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
        Object fm = g.getRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        g.setColor(INK);
        int glyph = 0;
        for (MarkdownRows.Word w : row) {
            for (int i = 0; i < w.text().length(); ) {
                int cp = w.text().codePointAt(i);
                i += Character.charCount(cp);
                if (!Character.isWhitespace(cp)) {
                    drawGlyph(g, cp, w.bold(), w.italic(), fontPx, left + starts[glyph], baseline);
                }
                glyph++;
            }
        }
        restore(g, RenderingHints.KEY_TEXT_ANTIALIASING, aa);
        restore(g, RenderingHints.KEY_FRACTIONALMETRICS, fm);
    }

    private static void restore(Graphics2D g, RenderingHints.Key key, Object value) {
        if (value != null) {
            g.setRenderingHint(key, value);
        }
    }

    private static void drawGlyph(Graphics2D g, int cp, boolean bold, boolean italic, double fontPx, double x,
            double baseline) {
        Font font = font(cp, bold, fontPx);
        AffineTransform saved = g.getTransform();
        g.translate(x, baseline);
        if (italic) {
            g.shear(ITALIC_SHEAR, 0);
        }
        g.setFont(font);
        g.drawString(new String(Character.toChars(cp)), 0f, 0f);
        g.setTransform(saved);
    }

    /** The bundled font, or the platform's sans-serif for a glyph the bundled font lacks. */
    private static Font font(int cp, boolean bold, double fontPx) {
        Font font = bold ? PngFont.bold((float) fontPx) : PngFont.regular((float) fontPx);
        if (font.canDisplay(cp)) {
            return font;
        }
        return new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, 1).deriveFont((float) fontPx);
    }

    // The browser rounds ascent and descent of the font to whole pixels before it centres the glyphs in a line.
    private static double ascent(Graphics2D g, double fontPx) {
        return Math.round(metrics(g, fontPx).getAscent());
    }

    private static double contentHeight(Graphics2D g, double fontPx) {
        LineMetrics m = metrics(g, fontPx);
        return Math.round(m.getAscent()) + Math.round(m.getDescent());
    }

    private static LineMetrics metrics(Graphics2D g, double fontPx) {
        return PngFont.regular((float) fontPx).getLineMetrics("Ag", g.getFontRenderContext());
    }
}
