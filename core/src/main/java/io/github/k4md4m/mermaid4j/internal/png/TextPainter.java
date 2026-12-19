// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.MarkdownRows;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.font.LineMetrics;
import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws label text with {@code java.awt}. Every glyph is placed at the x that {@link TextMeasurer} gives it,
 * so the ink lies where the layout expects it whatever the platform's own text layout would do.
 *
 * <p>Only the bundled font is used, so the output does not depend on the fonts installed on the machine. A
 * character the bundled font cannot show is drawn as a hollow box as wide as its advance.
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
     * @param html whether the rows are HTML line boxes, whose baselines the browser snaps to whole pixels
     */
    record Rows(double firstLine, double pitch, boolean html) {

        /** HTML labels: every row is a line box of 1.5 times the font size. */
        static Rows html(double fontPx) {
            return new Rows(1.5 * fontPx, 1.5 * fontPx, true);
        }

        /** SVG text labels: rows 1.1em apart, the first in the 17px glyph box of 14px text. */
        static Rows svg(double fontPx) {
            return new Rows(fontPx * 17 / 14, 1.1 * fontPx, false);
        }

        double height(int rows) {
            return firstLine + (Math.max(rows, 1) - 1) * pitch;
        }
    }

    /**
     * Rows of a node, collapsed-group or plain label, split like the layout sizes them: at line breaks and at
     * the wrapping width, with markers and tags kept as text.
     *
     * @param source the label as written in the diagram
     * @param wrap the width at which rows wrap
     * @param fontPx the font size in pixels
     * @return the rows, each a single regular word
     */
    static List<List<MarkdownRows.Word>> plainRows(String source, double wrap, double fontPx) {
        List<List<MarkdownRows.Word>> rows = new ArrayList<>();
        for (String line : TextMeasurer.lines(LabelText.parse(source).displayText(), wrap, fontPx)) {
            rows.add(List.of(new MarkdownRows.Word(line, false, false)));
        }
        return rows;
    }

    /**
     * Rows of an edge label, split like {@code NaiveLayout} sizes them: a Markdown label by
     * {@link MarkdownRows#split}, any other by {@link #plainRows}.
     *
     * @param source the label as written in the diagram
     * @param markdown whether the label is Markdown
     * @param wrap the width at which rows wrap
     * @param fontPx the font size in pixels
     * @return the rows
     */
    static List<List<MarkdownRows.Word>> edgeRows(String source, boolean markdown, double wrap, double fontPx) {
        return markdown ? MarkdownRows.split(source, true, wrap, fontPx) : plainRows(source, wrap, fontPx);
    }

    /**
     * The single row of a subgraph title; the layout measures a title as one line.
     *
     * @param source the title as written in the diagram
     * @return one row with the decoded text
     */
    static List<List<MarkdownRows.Word>> titleRow(String source) {
        return List.of(List.of(new MarkdownRows.Word(LabelText.parse(source).displayText(), false, false)));
    }

    /** The two weights of the bundled font at one size, with the vertical metrics of a line. */
    private record Fonts(Font regular, Font bold, double ascent, double content) {
        static Fonts of(Graphics2D g, double fontPx) {
            Font regular = PngFont.regular((float) fontPx);
            LineMetrics m = regular.getLineMetrics("Ag", g.getFontRenderContext());
            // The browser rounds ascent and descent to whole pixels before it centres the glyphs in a line.
            return new Fonts(regular, PngFont.bold((float) fontPx), Math.round(m.getAscent()),
                    Math.round(m.getAscent()) + Math.round(m.getDescent()));
        }
    }

    /**
     * Draws rows of words centred on a point.
     *
     * @param g the graphics to paint on, in diagram coordinates; its state is the same after the call
     * @param rows the rows, from {@link #plainRows}, {@link #edgeRows} or {@link #titleRow}
     * @param fontPx the font size in pixels
     * @param stack how rows are stacked
     * @param cx the horizontal centre of the block
     * @param cy the vertical centre of the block
     */
    static void paintBlock(Graphics2D g, List<List<MarkdownRows.Word>> rows, double fontPx, Rows stack, double cx,
            double cy) {
        paintBlock(g, rows, fontPx, stack, cx, cy, PngStyle.NONE);
    }

    /**
     * Draws rows of words centred on a point, in the text colour of a style.
     *
     * @param g the graphics to paint on, in diagram coordinates; its state is the same after the call
     * @param rows the rows
     * @param fontPx the font size in pixels
     * @param stack how rows are stacked
     * @param cx the horizontal centre of the block
     * @param cy the vertical centre of the block
     * @param style the style of the element; its {@code color} replaces the theme ink
     */
    static void paintBlock(Graphics2D g, List<List<MarkdownRows.Word>> rows, double fontPx, Rows stack, double cx,
            double cy, PngStyle style) {
        Color ink = style.color().orElse(INK);
        Fonts fonts = Fonts.of(g, fontPx);
        double top = cy - stack.height(rows.size()) / 2;
        State saved = State.save(g);
        try {
            // Baselines are one pitch apart; the first sits in the box of the first row.
            // The browser floors the half-leading of an HTML line box.
            double leading = (stack.firstLine() - fonts.content()) / 2;
            double first = top + (stack.html() ? Math.floor(leading) : leading) + fonts.ascent();
            for (int i = 0; i < rows.size(); i++) {
                double baseline = first + i * stack.pitch();
                if (stack.html()) {
                    baseline = snapToPixel(saved.transform(), baseline);
                }
                paintRow(g, rows.get(i), cx, baseline, fonts, ink);
            }
        } finally {
            saved.restore(g);
        }
    }

    /**
     * Rounds a baseline to a whole device pixel, halves up, and returns it in diagram coordinates. The browser
     * snaps in page coordinates, where the view box origin is the page origin; the transform's translation
     * carries the view box offset, so the device y is {@code s * (y - viewBoxY)}, that is
     * {@code s * (top + 15)} measured from the view box top.
     */
    static double snapToPixel(AffineTransform t, double y) {
        double device = t.getScaleY() * y + t.getTranslateY();
        return (Math.floor(device + 0.5) - t.getTranslateY()) / t.getScaleY();
    }

    /**
     * Draws one line of text centred on a point, as written (the diagram title is not decoded).
     *
     * @param g the graphics to paint on, in diagram coordinates; its state is the same after the call
     * @param text the text
     * @param fontPx the font size in pixels
     * @param cx the horizontal centre
     * @param baseline the y of the baseline
     */
    static void paintLine(Graphics2D g, String text, double fontPx, double cx, double baseline) {
        Fonts fonts = Fonts.of(g, fontPx);
        State saved = State.save(g);
        try {
            paintRow(g, List.of(new MarkdownRows.Word(text, false, false)), cx, baseline, fonts, INK);
        } finally {
            saved.restore(g);
        }
    }

    /** The parts of the graphics state that painting text changes. */
    private record State(Color color, Font font, Stroke stroke, AffineTransform transform, Object antialiasing,
            Object fractional, Object shapes) {
        static State save(Graphics2D g) {
            return new State(g.getColor(), g.getFont(), g.getStroke(), g.getTransform(),
                    g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING),
                    g.getRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS),
                    g.getRenderingHint(RenderingHints.KEY_ANTIALIASING));
        }

        void restore(Graphics2D g) {
            g.setColor(color);
            g.setFont(font);
            g.setStroke(stroke);
            g.setTransform(transform);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, antialiasing);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, fractional);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, shapes);
        }
    }

    private static void paintRow(Graphics2D g, List<MarkdownRows.Word> row, double cx, double baseline,
            Fonts fonts, Color ink) {
        StringBuilder sb = new StringBuilder();
        for (MarkdownRows.Word w : row) {
            sb.append(w.text());
        }
        double fontPx = fonts.regular().getSize2D();
        double[] starts = TextMeasurer.glyphStarts(sb.toString(), fontPx);
        double left = cx - starts[starts.length - 1] / 2;
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(ink);
        int glyph = 0;
        for (MarkdownRows.Word w : row) {
            Font font = w.bold() ? fonts.bold() : fonts.regular();
            for (int i = 0; i < w.text().length(); ) {
                int cp = w.text().codePointAt(i);
                i += Character.charCount(cp);
                if (!Character.isWhitespace(cp)) {
                    drawGlyph(g, cp, font, w.italic(), left + starts[glyph], starts[glyph + 1] - starts[glyph],
                            baseline);
                }
                glyph++;
            }
        }
    }

    private static final int HEAVY_HEART = 0x2764;

    /** The heart of the fallback font: about 10 px wide and 8 px tall at 14 px, sitting on the baseline. */
    private static Shape heart() {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(6, -0.3);
        p.curveTo(3.5, -2.3, 0.8, -4.2, 0.8, -6.2);
        p.curveTo(0.8, -7.8, 2, -8.6, 3.2, -8.6);
        p.curveTo(4.4, -8.6, 5.4, -8, 6, -7);
        p.curveTo(6.6, -8, 7.6, -8.6, 8.8, -8.6);
        p.curveTo(10, -8.6, 11.2, -7.8, 11.2, -6.2);
        p.curveTo(11.2, -4.2, 8.5, -2.3, 6, -0.3);
        p.closePath();
        return p;
    }

    /** A box with a cross, drawn in the middle of an icon slot of the given width. */
    private static void drawMissingIcon(Graphics2D g, double slot) {
        double left = (slot - BOX_W) / 2;
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new Rectangle2D.Double(left, -BOX_H + 1, BOX_W, BOX_H));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Line2D.Double(left, -BOX_H + 1, left + BOX_W, 1));
        g.draw(new Line2D.Double(left + BOX_W, -BOX_H + 1, left, 1));
    }

    private static final double BOX_W = 9;
    private static final double BOX_H = 12;

    private static void drawGlyph(Graphics2D g, int cp, Font font, boolean italic, double x, double advance,
            double baseline) {
        AffineTransform saved = g.getTransform();
        g.translate(x, baseline);
        if (italic) {
            g.shear(ITALIC_SHEAR, 0);
        }
        if (cp == LabelText.ICON_MISSING) {
            drawMissingIcon(g, advance);
        } else if (cp == LabelText.ICON_EMPTY) {
            // The icon font has no glyph here: the slot stays blank.
        } else if (cp == HEAVY_HEART) {
            g.fill(heart());
        } else if (font.canDisplay(cp)) {
            // Filling the outline avoids the platform's glyph hinting and its rounding of the glyph origin.
            Shape outline = font.createGlyphVector(g.getFontRenderContext(), Character.toChars(cp)).getOutline();
            g.fill(outline);
        } else {
            double size = font.getSize2D();
            g.setStroke(new BasicStroke(1f));
            g.draw(new Rectangle2D.Double(0.5, -0.7 * size, Math.max(1, advance - 1), 0.7 * size));
        }
        g.setTransform(saved);
    }
}
