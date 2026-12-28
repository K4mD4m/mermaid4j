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
 * character the bundled font cannot show is drawn as a hollow box as wide as its advance; default-ignorable
 * characters, and combining marks the font cannot show, are not drawn.
 */
final class TextPainter {

    /** The text colour of the reference stylesheet's neo look. */
    static final Color INK = Color.decode("#28253D");
    /** Horizontal shear of the fake italic: the top of a glyph moves right by this fraction of its height. */
    private static final double ITALIC_SHEAR = -0.2;

    /** Measured against the reference PNGs of titled diagrams, in pixels. */
    private static final double SVG_INK_SHIFT = 0.25;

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
     * the wrapping width, with markers and tags other than {@code <br>} kept as text. An HTML row that ended at
     * a wrap keeps the space it was broken at, as in the browser, so it is centred with that space.
     *
     * @param source the label as written in the diagram
     * @param wrap the width at which rows wrap
     * @param fontPx the font size in pixels
     * @param html whether the label is an HTML label, not SVG text
     * @return the rows, each a single regular word
     */
    static List<List<MarkdownRows.Word>> plainRows(String source, double wrap, double fontPx, boolean html) {
        List<List<MarkdownRows.Word>> rows = new ArrayList<>();
        for (TextMeasurer.Line line
                : TextMeasurer.wrappedLines(LabelText.parse(source).displayText(), wrap, fontPx)) {
            String text = html && line.wrappedAtSpace() ? line.text() + " " : line.text();
            rows.add(List.of(new MarkdownRows.Word(text, false, false)));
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
     * @param html whether the label is an HTML label, not SVG text
     * @return the rows
     */
    static List<List<MarkdownRows.Word>> edgeRows(String source, boolean markdown, double wrap, double fontPx,
            boolean html) {
        return markdown
                ? html
                        ? MarkdownRows.splitKeepingWrapSpaces(LabelText.parse(source).displayText(), true, wrap,
                                fontPx)
                        : MarkdownRows.split(LabelText.parse(source).displayText(), true, wrap, fontPx)
                : plainRows(source, wrap, fontPx, html);
    }

    /**
     * The single row of a subgraph title; the layout measures a title as one line, so a line break
     * shows as a space.
     *
     * @param source the title as written in the diagram
     * @return one row with the decoded text
     */
    static List<List<MarkdownRows.Word>> titleRow(String source) {
        return List.of(List.of(new MarkdownRows.Word(
                LabelText.parse(source).plainText().replaceAll("\\R", " "), false, false)));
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
     * @param style the style of the element; its {@code color} replaces the theme ink. Its font weight, font style
     *        and decoration apply to HTML rows only: SVG text sets weight and style itself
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
                List<MarkdownRows.Word> row = stack.html() ? styled(rows.get(i), style) : rows.get(i);
                double width = paintRow(g, row, cx, baseline, fonts, ink);
                if (stack.html()) {
                    decorate(g, style, fonts.regular(), cx - width / 2, width, baseline);
                }
            }
        } finally {
            saved.restore(g);
        }
    }

    /** The words of a row with the font weight and style of the element added to their own. */
    private static List<MarkdownRows.Word> styled(List<MarkdownRows.Word> row, PngStyle style) {
        if (!style.bold() && !style.italic()) {
            return row;
        }
        List<MarkdownRows.Word> out = new ArrayList<>(row.size());
        for (MarkdownRows.Word w : row) {
            out.add(new MarkdownRows.Word(w.text(), w.bold() || style.bold(), w.italic() || style.italic()));
        }
        return out;
    }

    /** Draws the underline or the line through a row, on whole device pixels. */
    private static void decorate(Graphics2D g, PngStyle style, Font font, double left, double width,
            double baseline) {
        if (width <= 0 || !style.underline() && !style.lineThrough()) {
            return;
        }
        LineMetrics m = font.getLineMetrics("Ag", g.getFontRenderContext());
        double offset = style.underline() ? m.getUnderlineOffset() : m.getStrikethroughOffset();
        double thickness = style.underline() ? m.getUnderlineThickness() : m.getStrikethroughThickness();
        AffineTransform t = g.getTransform();
        double height = Math.max(1, Math.round(thickness * t.getScaleY())) / t.getScaleY();
        g.fill(new Rectangle2D.Double(left, snapToPixel(t, baseline + offset - height / 2), width, height));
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
     * Draws one line of SVG text centred on a point, as written (the diagram title is not decoded), with
     * unrounded advances and kerning.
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
            paintRow(g, List.of(new MarkdownRows.Word(text, false, false)), cx, baseline, fonts, INK, true);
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

    private static double paintRow(Graphics2D g, List<MarkdownRows.Word> row, double cx, double baseline,
            Fonts fonts, Color ink) {
        return paintRow(g, row, cx, baseline, fonts, ink, false);
    }

    /** {@code fractional}: SVG text, whose advances and kerning the browser does not round. Returns the width. */
    private static double paintRow(Graphics2D g, List<MarkdownRows.Word> row, double cx, double baseline,
            Fonts fonts, Color ink, boolean fractional) {
        StringBuilder sb = new StringBuilder();
        for (MarkdownRows.Word w : row) {
            sb.append(w.text());
        }
        double fontPx = fonts.regular().getSize2D();
        double[] starts = fractional ? TextMeasurer.fractionalGlyphStarts(sb.toString(), fontPx)
                : TextMeasurer.glyphStarts(sb.toString(), fontPx);
        // SVG text: Chrome's glyph ink sits about a quarter pixel left of the outline at the exact origin.
        double left = cx - starts[starts.length - 1] / 2 - (fractional ? SVG_INK_SHIFT : 0);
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
                if (!Character.isWhitespace(cp) && !invisible(cp, font)) {
                    drawGlyph(g, cp, font, w.italic(), left + starts[glyph], starts[glyph + 1] - starts[glyph],
                            baseline);
                }
                glyph++;
            }
        }
        return starts[starts.length - 1];
    }

    private static boolean invisible(int cp, Font font) {
        return TextMeasurer.isDefaultIgnorable(cp) || TextMeasurer.isCombiningMark(cp) && !font.canDisplay(cp);
    }

    private static final int HEART = 0x2764;

    /** The box with an X that the icon font draws for a glyph it lacks: 0.75 em wide, 1 em high. */
    private static void drawMissingGlyph(Graphics2D g, double size) {
        double left = 0.25 * size;
        double w = 0.75 * size;
        double top = -0.875 * size;
        double h = size;
        g.setStroke(new BasicStroke((float) (size / 14 * 1.1)));
        g.draw(new Rectangle2D.Double(left + 0.55, top + 0.55, w - 1.1, h - 1.1));
        g.draw(new Line2D.Double(left + 0.55, top + 0.55, left + w - 0.55, top + h - 0.55));
        g.draw(new Line2D.Double(left + w - 0.55, top + 0.55, left + 0.55, top + h - 0.55));
    }

    /** A heart for the fallback glyph U+2764, 11 px wide and 7 px high at the baseline, in an advance. */
    private static Shape heart(double advance) {
        double cx = advance / 2;
        Path2D.Double p = new Path2D.Double();
        p.moveTo(cx, -1.2);
        p.curveTo(cx - 2.2, -2.8, cx - 5.5, -4.4, cx - 5.5, -6.2);
        p.curveTo(cx - 5.5, -7.7, cx - 4.4, -8.6, cx - 3.1, -8.6);
        p.curveTo(cx - 1.9, -8.6, cx - 0.6, -7.9, cx, -6.8);
        p.curveTo(cx + 0.6, -7.9, cx + 1.9, -8.6, cx + 3.1, -8.6);
        p.curveTo(cx + 4.4, -8.6, cx + 5.5, -7.7, cx + 5.5, -6.2);
        p.curveTo(cx + 5.5, -4.4, cx + 2.2, -2.8, cx, -1.2);
        p.closePath();
        return p;
    }

    private static void drawGlyph(Graphics2D g, int cp, Font font, boolean italic, double x, double advance,
            double baseline) {
        AffineTransform saved = g.getTransform();
        g.translate(x, baseline);
        if (italic) {
            g.shear(ITALIC_SHEAR, 0);
        }
        if (cp == LabelText.MISSING_ICON) {
            drawMissingGlyph(g, font.getSize2D());
        } else if (cp == LabelText.EMPTY_ICON) {
            // The icon font is not bundled: the box keeps its width and stays empty.
        } else if (cp == HEART) {
            g.fill(heart(advance));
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
