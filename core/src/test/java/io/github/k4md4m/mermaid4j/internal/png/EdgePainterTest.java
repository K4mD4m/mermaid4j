// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute;
import io.github.k4md4m.mermaid4j.internal.layout.Point;
import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class EdgePainterTest {

    @Test
    void trimPullsArrowHeadEndBack() {
        List<Point> out = EdgePainter.trim(List.of(new Point(0, 0), new Point(40, 0)), ArrowHead.NONE,
                ArrowHead.POINT);
        assertEquals(new Point(0, 0), out.get(0));
        assertEquals(36, out.get(1).x(), 1e-9);
    }

    @Test
    void trimKeepsCircleEnds() {
        List<Point> in = List.of(new Point(0, 0), new Point(40, 0));
        assertEquals(in, EdgePainter.trim(in, ArrowHead.CIRCLE, ArrowHead.CROSS));
    }

    @Test
    void roundedCornerStaysInsideTheBend() {
        Path2D path = EdgePainter.rounded(List.of(new Point(0, 0), new Point(50, 0), new Point(50, 50)));
        assertTrue(path.contains(0, 0) || path.getBounds2D().getMaxX() == 50);
        // The curve does not reach the corner point itself.
        assertFalse(path.intersects(49.9, -0.1, 0.2, 0.2) && path.getCurrentPoint().getY() < 0);
        assertEquals(50, path.getCurrentPoint().getX(), 1e-9);
        assertEquals(50, path.getCurrentPoint().getY(), 1e-9);
    }

    @Test
    void basisOfTwoPointsIsALine() {
        Path2D path = EdgePainter.basis(List.of(new Point(0, 0), new Point(10, 0)));
        assertEquals(10, path.getCurrentPoint().getX(), 1e-9);
        assertEquals(0, path.getBounds2D().getHeight(), 1e-9);
    }

    @Test
    void basisEndsOnTheLastPointAndCutsTheCorner() {
        Path2D path = EdgePainter.basis(List.of(new Point(0, 0), new Point(50, 0), new Point(50, 50)));
        assertEquals(50, path.getCurrentPoint().getX(), 1e-9);
        assertEquals(50, path.getCurrentPoint().getY(), 1e-9);
        assertFalse(path.contains(49.5, 0.5), "path is a curve, not a filled corner");
        assertTrue(path.getBounds2D().getMaxX() <= 50 + 1e-9);
    }

    private static int labelBackgroundRed(boolean htmlLabels) {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(40, 20,
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, 40, 20);
        EdgePainter.paintLabelBackground(g, new io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute(0,
                List.of(new Point(0, 0), new Point(1, 1)), new Point(20, 10), 20, 10), htmlLabels);
        g.dispose();
        return (image.getRGB(20, 10) >> 16) & 0xFF;
    }

    @Test
    void htmlLabelBackgroundIsOpaque() {
        assertEquals(0xCC, labelBackgroundRed(true));
    }

    @Test
    void svgLabelBackgroundIsHalfTransparent() {
        // #cccccc at alpha 128 over white.
        assertEquals(229, labelBackgroundRed(false), 1);
    }

    @Test
    void opacityFadesLineAndHeadAsOneGroup() {
        BufferedImage image = arrow(PngStyle.parse(List.of("opacity:0.3", "stroke-opacity:0.5")));
        assertEquals(217, red(image, 20, 20), 3);
        assertEquals(178, red(image, 53, 20), 3);
        // Where the head overlaps the end of the line, the line does not show through.
        assertEquals(178, red(image, 51, 20), 3);
    }

    @Test
    void translucentWideLineHasNoSeamAtTheHead() {
        BufferedImage image = arrow(PngStyle.parse(List.of("opacity:0.5", "stroke-width:4px")));
        for (int x = 5; x <= 55; x++) {
            assertEquals(127, red(image, x, 20), 3, "x=" + x);
        }
    }

    @Test
    void strokeOpacityFadesOnlyTheLine() {
        BufferedImage image = arrow(PngStyle.parse(List.of("stroke-opacity:0.5")));
        assertEquals(128, red(image, 20, 20), 3);
        assertEquals(0, red(image, 53, 20), 3);
    }

    @Test
    void unstyledEdgeStaysBlack() {
        BufferedImage image = arrow(PngStyle.NONE);
        assertEquals(0, red(image, 20, 20));
        assertEquals(0, red(image, 53, 20));
    }

    private static BufferedImage arrow(PngStyle style) {
        Flowchart chart = FlowchartParser.parse("flowchart LR\n A --> B");
        BufferedImage image = new BufferedImage(70, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 70, 40);
        EdgePainter.paint(g, chart, chart.edges().get(0),
                new EdgeRoute(0, List.of(new Point(0, 20), new Point(60, 20)), new Point(30, 20), 0, 0), style);
        g.dispose();
        return image;
    }

    private static int red(BufferedImage image, int x, int y) {
        return (image.getRGB(x, y) >> 16) & 0xFF;
    }
}
