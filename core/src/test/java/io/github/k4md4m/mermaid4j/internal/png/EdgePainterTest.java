// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute;
import io.github.k4md4m.mermaid4j.internal.layout.Point;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import io.github.k4md4m.mermaid4j.internal.render.FlowchartTheme;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class EdgePainterTest {

    private static int labelBackgroundRed(boolean htmlLabels) {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(40, 20,
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, 40, 20);
        FlowchartTheme theme = FlowchartTheme.of("redux-color");
        EdgePainter.paintLabelBackground(g, new io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute(0,
                List.of(new Point(0, 0), new Point(1, 1)), new Point(20, 10), 20, 10),
                htmlLabels ? theme.labelBackground().color() : theme.svgLabelBackground());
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

    @Test
    void zeroWidthLineIsNotDrawn() {
        BufferedImage image = arrow(PngStyle.parse(List.of("stroke-width:0")));
        assertEquals(255, red(image, 20, 20));
        assertEquals(0, red(image, 53, 20), 3);
    }

    @Test
    void zeroWidthLineWithOpacityOrDashesIsNotDrawn() {
        BufferedImage faded = arrow(PngStyle.parse(List.of("stroke-width:0px", "opacity:0.5")));
        assertEquals(255, red(faded, 20, 20));
        assertEquals(127, red(faded, 53, 20), 3);
        BufferedImage dashed = arrow(PngStyle.parse(List.of("stroke-width:0", "stroke-dasharray:4 2")));
        for (int x = 5; x <= 40; x++) {
            assertEquals(255, red(dashed, x, 20), "x=" + x);
        }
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
