// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline.Segment;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.PathIterator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ShapePainterTest {

    @Test
    void relativeSegmentsStartAtTheCurrentPoint() {
        Path2D.Double p = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(10, 20),
                Segment.lineBy(5, 0), Segment.lineBy(0, 7))));
        assertEquals(new Rectangle2D.Double(10, 20, 5, 7), p.getBounds2D());
        assertEquals(15, p.getCurrentPoint().getX(), 1e-9);
        assertEquals(27, p.getCurrentPoint().getY(), 1e-9);
    }

    @Test
    void arcEndsAtItsEndPointAndBulgesOnTheSweepSide() {
        // From (-50, 0) to (50, 0): sweep on turns clockwise on screen, over the top; sweep off goes below.
        Path2D.Double up = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(-50, 0),
                Segment.arcBy(50, 10, true, 100, 0))));
        assertEquals(50, up.getCurrentPoint().getX(), 1e-9);
        assertEquals(0, up.getCurrentPoint().getY(), 1e-9);
        assertEquals(-10, up.getBounds2D().getMinY(), 1e-6);
        assertEquals(0, up.getBounds2D().getMaxY(), 1e-9);
        Path2D.Double down = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(-50, 0),
                Segment.arcBy(50, 10, false, 100, 0))));
        assertEquals(10, down.getBounds2D().getMaxY(), 1e-6);
    }

    @Test
    void radiiTooSmallForTheChordAreScaledUp() {
        Path2D.Double p = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(0, 0),
                Segment.arcBy(1, 1, false, 20, 0))));
        assertEquals(10, p.getBounds2D().getMaxY(), 1e-6);
        assertEquals(20, p.getCurrentPoint().getX(), 1e-9);
    }

    @Test
    void cylinderCapsStayInsideTheLayoutBox() {
        Path2D.Double p = ShapePainter.toPath((ShapeOutline.Path) ShapeOutline.of(NodeShape.CYLINDER, 100, 40)
                .parts().get(0));
        assertEquals(-20, p.getBounds2D().getMinY(), 1e-6);
        assertEquals(20, p.getBounds2D().getMaxY(), 1e-6);
        assertEquals(-50, p.getBounds2D().getMinX(), 1e-6);
        assertEquals(50, p.getBounds2D().getMaxX(), 1e-6);
    }

    @Test
    void curvesAndCloseConvert() {
        Path2D.Double p = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(0, 0),
                Segment.quad(5, 5, 10, 0), Segment.cubic(10, 5, 5, 10, 0, 10), Segment.close())));
        assertTrue(p.contains(5, 4));
    }

    @Test
    void roundedRectangleStartsOnTheTopEdge() {
        Shape rect = ShapePainter.toShape(new ShapeOutline.Rect(-20, -10, 40, 20, 4));
        double[] c = new double[6];
        assertEquals(PathIterator.SEG_MOVETO, rect.getPathIterator(null).currentSegment(c));
        assertEquals(-16, c[0], 1e-9);
        assertEquals(-10, c[1], 1e-9);
        assertEquals(new Rectangle2D.Double(-20, -10, 40, 20), rect.getBounds2D());
    }

    @Test
    void partsBecomeAwtShapes() {
        Shape rect = ShapePainter.toShape(new ShapeOutline.Rect(-5, -5, 10, 10, 0));
        assertInstanceOf(Rectangle2D.class, rect);
        assertInstanceOf(Path2D.class, ShapePainter.toShape(new ShapeOutline.Rect(-5, -5, 10, 10, 3)));
        Shape circle = ShapePainter.toShape(new ShapeOutline.Circle(4));
        assertInstanceOf(Ellipse2D.class, circle);
        assertEquals(new Rectangle2D.Double(-4, -4, 8, 8), circle.getBounds2D());
    }

    @Test
    void filledCircleIsFilledWithTheInk() {
        BufferedImage img = paintShape(NodeShape.FILLED_CIRCLE, 14, 14);
        assertEquals(0xFF28253D, img.getRGB(40, 25));
    }

    @Test
    void dataStoreStrokesOnlyTopAndBottom() {
        BufferedImage img = paintShape(NodeShape.DATA_STORE, 60, 30);
        assertEquals(0xFF28253D, img.getRGB(40, 25 - 15));
        assertEquals(0xFF28253D, img.getRGB(40, 25 + 14));
        assertEquals(0xFFFFFFFF, img.getRGB(40 - 30, 25));
        assertEquals(0xFFFFFFFF, img.getRGB(40 + 29, 25));
    }

    @Test
    void shadowKindFollowsTheReferenceRules() {
        assertEquals(ShapePainter.Shadow.NORMAL, ShapePainter.Shadow.of(NodeShape.RECT));
        assertEquals(ShapePainter.Shadow.SMALL, ShapePainter.Shadow.of(NodeShape.SMALL_CIRCLE));
        assertEquals(ShapePainter.Shadow.SMALL, ShapePainter.Shadow.of(NodeShape.FRAMED_CIRCLE));
        assertEquals(ShapePainter.Shadow.NONE, ShapePainter.Shadow.of(NodeShape.FLAG));
    }

    @Test
    void bottomEdgeCoverageMatchesTopEdge() {
        // 20 by 20 box, stroke 2, normal shadow (4): the stroke fills rows 19..21 of the box and the shadow,
        // cast by the stroked silhouette, reaches 4 rows below the stroke, like it does on the right side.
        BufferedImage img = new BufferedImage(60, 60, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 60, 60);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.translate(30, 30);
        ShapePainter.paint(g, new ShapeOutline(List.of(new ShapeOutline.Rect(-10, -10, 20, 20, 0))), PngStyle.NONE,
                Color.WHITE, Color.BLACK, 2, ShapePainter.Shadow.NORMAL, false, new DashBudget());
        g.dispose();
        assertEquals(0xFF000000, img.getRGB(30, 20 - 1), "top stroke row");
        assertEquals(0xFF000000, img.getRGB(30, 40), "bottom stroke row");
        assertTrue((img.getRGB(30, 44) & 0xFF) < 0xFF, "shadow below the bottom stroke");
        assertTrue((img.getRGB(44, 30) & 0xFF) < 0xFF, "shadow right of the right stroke");
        assertEquals(0xFFFFFFFF, img.getRGB(30, 45), "no shadow past the offset");
    }

    @Test
    void shadowIsMovedByItsKindOffset() {
        int normal = shadowPixel(ShapePainter.Shadow.NORMAL);
        int small = shadowPixel(ShapePainter.Shadow.SMALL);
        assertEquals(0xFFFFFFFF, shadowPixel(ShapePainter.Shadow.NONE));
        assertTrue((normal & 0xFF) < 0xFF, "pixel 3 right of the box edge is shadowed by the normal shadow");
        assertEquals(0xFFFFFFFF, small, "the small shadow reaches only 2 pixels");
    }

    @Test
    void transparentFillCastsOnlyTheStrokeShadow() {
        BufferedImage img = paintColoured(new Color(0, true), Color.RED);
        assertEquals(0xFFFFFFFF, img.getRGB(30, 30), "middle");
        assertEquals(0xFFF0F0F0, img.getRGB(43, 30), "right of the right stroke");
        assertEquals(0xFFF0F0F0, img.getRGB(30, 43), "below the bottom stroke");
    }

    @Test
    void invisibleShapeCastsNoShadow() {
        BufferedImage img = paintColoured(new Color(0, true), new Color(0, true));
        for (int y = 0; y < 60; y++) {
            for (int x = 0; x < 60; x++) {
                assertEquals(0xFFFFFFFF, img.getRGB(x, y), x + "," + y);
            }
        }
    }

    @Test
    void halfTransparentFillCastsHalfTheShadow() {
        BufferedImage img = paintColoured(new Color(255, 0, 0, 128), new Color(0, true));
        assertEquals(0xFFF7F7F7, img.getRGB(30, 42), "shadow strip below the fill");
    }

    @Test
    void opacityFadesFillStrokeAndShadowTogether() {
        BufferedImage img = paintStyled("opacity:0.3", Color.RED, Color.RED);
        // Stroke outside the fill, stroke over the fill and the bare fill: one even tone, no darker band.
        for (int x : new int[] {19, 20, 30, 39, 40}) {
            assertColour(0xFFB3B3, img.getRGB(x, 30), "column " + x);
        }
        assertColour(0xFBFBFB, img.getRGB(43, 30), "shadow right of the box");
    }

    @Test
    void strokeOpacityFadesOnlyTheStroke() {
        BufferedImage img = paintStyled("stroke-opacity:0.5", Color.RED, Color.BLUE);
        assertColour(0xFF0000, img.getRGB(30, 30), "fill");
        assertColour(0x7F0080, img.getRGB(20, 30), "stroke over the fill");
        assertColour(0x7F7FFF, img.getRGB(19, 30), "stroke outside the fill");
    }

    @Test
    void fillOpacityFadesTheFill() {
        assertSamePixels(paintStyled("fill:#ff0000,fill-opacity:0.2", Color.WHITE, Color.BLUE),
                paintStyled("fill:#ff000033", Color.WHITE, Color.BLUE));
        // The default fill fades too.
        assertSamePixels(paintStyled("fill-opacity:0.2", Color.RED, Color.BLUE),
                paintStyled("fill:#ff000033", Color.WHITE, Color.BLUE));
        BufferedImage img = paintStyled("fill-opacity:0", Color.RED, Color.BLUE);
        assertColour(0x0000FF, img.getRGB(19, 30), "stroke");
    }

    private static void assertSamePixels(BufferedImage expected, BufferedImage actual) {
        assertArrayEquals(expected.getRGB(0, 0, 60, 60, null, 0, 60), actual.getRGB(0, 0, 60, 60, null, 0, 60));
    }

    @Test
    void opacityOneChangesNothing() {
        BufferedImage plain = paintStyled("", Color.RED, Color.BLUE);
        BufferedImage one = paintStyled("opacity:1,stroke-opacity:1", Color.RED, Color.BLUE);
        for (int y = 0; y < 60; y++) {
            for (int x = 0; x < 60; x++) {
                assertEquals(plain.getRGB(x, y), one.getRGB(x, y), x + "," + y);
            }
        }
    }

    @Test
    void fadedShapeFarLargerThanTheCanvasIsPainted() {
        BufferedImage img = new BufferedImage(60, 60, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setClip(0, 0, 60, 60);
        ShapePainter.paint(g, new ShapeOutline(List.of(new ShapeOutline.Rect(-1e7, -1e7, 2e7, 2e7, 0))),
                style("opacity:0.5"), Color.RED, Color.RED, 2, ShapePainter.Shadow.NORMAL, false, new DashBudget());
        g.dispose();
        assertEquals(0x80FF0000, img.getRGB(30, 30));
    }

    @Test
    void zeroStrokeWidthDrawsNoOutline() {
        BufferedImage fillOnly = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = smoothCanvas(fillOnly, 20.25);
        g.setColor(Color.RED);
        g.fill(new Rectangle2D.Double(-10, -10, 20, 20));
        g.dispose();
        for (boolean twice : new boolean[] {false, true}) {
            BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
            g = smoothCanvas(image, 20.25);
            DashBudget budget = new DashBudget();
            ShapePainter.paint(g, new ShapeOutline(List.of(new ShapeOutline.Rect(-10, -10, 20, 20, 0))),
                    style("stroke-width:0,stroke-dasharray:1"), Color.RED, Color.BLACK, 1, ShapePainter.Shadow.NONE,
                    twice, budget);
            g.dispose();
            assertArrayEquals(fillOnly.getRGB(0, 0, 40, 40, null, 0, 40), image.getRGB(0, 0, 40, 40, null, 0, 40),
                    "twice " + twice);
            for (int i = 0; i < DashBudget.MAX_TOTAL / DashBudget.MAX_PER_LINE; i++) {
                assertTrue(budget.take(DashBudget.MAX_PER_LINE, new float[] {1, 0}), "no dashes taken");
            }
        }
    }

    @Test
    void zeroStrokeWidthKeepsFillAndShadow() {
        BufferedImage img = paintStyled("stroke-width:0", Color.RED, Color.BLUE);
        assertColour(0xFF0000, img.getRGB(30, 30), "fill");
        assertColour(0xFFFFFF, img.getRGB(19, 30), "no outline");
        assertColour(0xF0F0F0, img.getRGB(42, 42), "shadow");
    }

    private static Graphics2D smoothCanvas(BufferedImage image, double centerY) {
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.translate(20, centerY);
        return g;
    }

    private static PngStyle style(String declarations) {
        return PngStyle.resolveNode(Map.of(), List.of(), List.of(declarations.split(",")));
    }

    private static void assertColour(int expected, int actual, String what) {
        for (int shift = 0; shift <= 16; shift += 8) {
            assertEquals((expected >> shift) & 0xFF, (actual >> shift) & 0xFF, 1, what);
        }
    }

    private static BufferedImage paintStyled(String declarations, Color fill, Color stroke) {
        return paintBox(style(declarations), fill, stroke);
    }

    /** Paints a 20 by 20 box with a stroke of width 2 and the normal shadow on white. */
    private static BufferedImage paintColoured(Color fill, Color stroke) {
        return paintBox(PngStyle.NONE, fill, stroke);
    }

    private static BufferedImage paintBox(PngStyle style, Color fill, Color stroke) {
        BufferedImage img = new BufferedImage(60, 60, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 60, 60);
        g.translate(30, 30);
        ShapePainter.paint(g, new ShapeOutline(List.of(new ShapeOutline.Rect(-10, -10, 20, 20, 0))), style,
                fill, stroke, 2, ShapePainter.Shadow.NORMAL, false, new DashBudget());
        g.dispose();
        return img;
    }

    /** Returns the pixel 3 pixels right of and below the top right corner of a 20 by 20 box with no stroke width. */
    private static int shadowPixel(ShapePainter.Shadow shadow) {
        BufferedImage img = new BufferedImage(60, 60, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 60, 60);
        g.translate(30, 30);
        ShapePainter.paint(g, new ShapeOutline(List.of(new ShapeOutline.Rect(-10, -10, 20, 20, 0))), PngStyle.NONE,
                Color.WHITE, Color.WHITE, 0, shadow, false, new DashBudget());
        g.dispose();
        return img.getRGB(43, 43);
    }

    private static BufferedImage paintShape(NodeShape shape, double w, double h) {
        BufferedImage img = new BufferedImage(80, 50, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 80, 50);
        g.translate(40, 25);
        ShapePainter.paint(g, ShapeOutline.drawn(shape, w, h), PngStyle.NONE, Color.WHITE,
                Color.decode("#28253D"), 2, ShapePainter.Shadow.NONE, false, new DashBudget());
        g.dispose();
        return img;
    }

    @Test
    void strokingTwiceDarkensTheAntialiasedEdge() {
        int once = edgePixel(false);
        int twice = edgePixel(true);
        assertTrue((twice & 0xFF) < (once & 0xFF), "a second stroke composites over the first");
    }

    @Test
    void doubleStrokedHorizontalEdgeCoversOnlyQuarterRows() {
        // The top stroke starts at 9.85: rounded to 9.75 it covers a quarter of row 9, twice.
        BufferedImage image = paintBox(20.35, true);
        assertEquals(1 - 0.75 * 0.75, coverage(image, 9), 0.01);
        assertEquals(1 - 0.25 * 0.25, coverage(image, 10), 0.01, "9.75 to 10.75 fills three quarters of row 10, twice");
    }

    @Test
    void singleStrokedEdgeKeepsExactCoverage() {
        BufferedImage image = paintBox(20.35, false);
        assertEquals(0.15, coverage(image, 9), 0.02);
        assertEquals(0.85, coverage(image, 10), 0.02);
    }

    /** Returns how much black is on the top edge of a box painted by {@link #paintBox}. */
    private static double coverage(BufferedImage image, int row) {
        return 1 - (image.getRGB(20, row) & 0xFF) / 255.0;
    }

    /** Paints a stroked box with a half-covered top edge and returns the pixel on that edge. */
    private static int edgePixel(boolean twice) {
        return paintBox(20.25, twice).getRGB(20, 9);
    }

    /** Paints a 20 by 20 box with a black stroke of width 1, centred at x 20 and the given y. */
    private static BufferedImage paintBox(double centerY, boolean twice) {
        BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = smoothCanvas(image, centerY);
        ShapePainter.paint(g, new ShapeOutline(List.of(new ShapeOutline.Rect(-10, -10, 20, 20, 0))), PngStyle.NONE,
                Color.WHITE, Color.BLACK, 1, ShapePainter.Shadow.NONE, twice, new DashBudget());
        g.dispose();
        return image;
    }
}
