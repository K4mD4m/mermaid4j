// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

class NodeShapeSvgTest {

    private static Element shape(NodeShape shape) throws Exception {
        SvgWriter w = new SvgWriter().start("g");
        NodeShapeSvg.write(w, shape, 100, 40, new InlineStyle(java.util.Map.of()));
        String xml = w.end().finish();
        Element g = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).getDocumentElement();
        return (Element) g.getFirstChild();
    }

    private static int pointCount(Element polygon) {
        return polygon.getAttribute("points").split(" ").length;
    }

    @Test
    void rectShapesUseRectWithLabelContainer() throws Exception {
        for (NodeShape s : new NodeShape[] {NodeShape.RECT, NodeShape.DATA_STORE, NodeShape.TEXT}) {
            Element e = shape(s);
            assertEquals("rect", e.getTagName());
            assertEquals("basic label-container", e.getAttribute("class"));
            assertEquals("-50", e.getAttribute("x"));
            assertEquals("100", e.getAttribute("width"));
        }
    }

    @Test
    void roundedRectHasRadiusTwelve() throws Exception {
        Element e = shape(NodeShape.ROUND);
        assertEquals("rect", e.getTagName());
        assertEquals("12", e.getAttribute("rx"));
        assertEquals("12", e.getAttribute("ry"));
    }

    @Test
    void polygonsHaveMermaidPointCounts() throws Exception {
        for (NodeShape s : new NodeShape[] {NodeShape.DIAMOND, NodeShape.PARALLELOGRAM, NodeShape.PARALLELOGRAM_ALT,
            NodeShape.TRAPEZOID, NodeShape.INV_TRAPEZOID}) {
            assertEquals(4, pointCount(shape(s)), s.name());
        }
        assertEquals(6, pointCount(shape(NodeShape.HEXAGON)));
        assertEquals(6, pointCount(shape(NodeShape.NOTCHED_RECT)));
        assertEquals(10, pointCount(shape(NodeShape.SUBROUTINE)));
        assertEquals("polygon", shape(NodeShape.DIAMOND).getTagName());
    }

    @Test
    void cylindersUseOnePath() throws Exception {
        for (NodeShape s : new NodeShape[] {NodeShape.CYLINDER, NodeShape.LINED_CYLINDER, NodeShape.H_CYLINDER}) {
            Element e = shape(s);
            assertEquals("path", e.getTagName());
            assertTrue(e.getAttribute("class").contains("outer-path"));
        }
    }

    @Test
    void circlesUseCircleElements() throws Exception {
        Element circle = shape(NodeShape.CIRCLE);
        assertEquals("circle", circle.getTagName());
        assertEquals("50", circle.getAttribute("r"));
        assertEquals("7", shape(NodeShape.SMALL_CIRCLE).getAttribute("r"));
        assertEquals("g", shape(NodeShape.DOUBLE_CIRCLE).getTagName());
        assertEquals(2, shape(NodeShape.DOUBLE_CIRCLE).getElementsByTagName("circle").getLength());
    }

    @Test
    void otherShapesUseGroupWithOnePath() throws Exception {
        for (NodeShape s : new NodeShape[] {NodeShape.STADIUM, NodeShape.ASYMMETRIC,
            NodeShape.DOCUMENT, NodeShape.FORK, NodeShape.HOURGLASS, NodeShape.BOLT}) {
            Element e = shape(s);
            assertEquals("g", e.getTagName(), s.name());
            assertTrue(e.getAttribute("class").contains("outer-path"));
            assertEquals(1, e.getElementsByTagName("path").getLength());
        }
    }

    @Test
    void stackedAndTaggedRectsUseGroupWithTwoPaths() throws Exception {
        for (NodeShape s : new NodeShape[] {NodeShape.STACKED_RECT, NodeShape.TAGGED_RECT}) {
            Element e = shape(s);
            assertEquals("g", e.getTagName(), s.name());
            assertTrue(e.getAttribute("class").contains("outer-path"));
            assertEquals(2, e.getElementsByTagName("path").getLength());
        }
    }

    @Test
    void everyShapeProducesAnElement() throws Exception {
        for (NodeShape s : NodeShape.values()) {
            assertTrue(shape(s) != null, s.name());
        }
    }

    @Test
    void someShapesShowNoLabel() {
        for (NodeShape s : new NodeShape[] {NodeShape.SMALL_CIRCLE, NodeShape.FRAMED_CIRCLE,
            NodeShape.FILLED_CIRCLE, NodeShape.FORK, NodeShape.BOLT, NodeShape.CROSSED_CIRCLE}) {
            assertFalse(NodeShapeSvg.hasLabel(s), s.name());
        }
        assertTrue(NodeShapeSvg.hasLabel(NodeShape.RECT));
        assertTrue(NodeShapeSvg.hasLabel(NodeShape.HOURGLASS));
    }

    @Test
    void hourglassHasEmptyLabelText() {
        assertEquals("", NodeShapeSvg.labelText(NodeShape.HOURGLASS, "text"));
        assertEquals("text", NodeShapeSvg.labelText(NodeShape.RECT, "text"));
    }

    @Test
    void parallelogramSlantIsHalfTheHeight() throws Exception {
        assertEquals("-30,-20 50,-20 30,20 -50,20", shape(NodeShape.PARALLELOGRAM).getAttribute("points"));
        assertEquals("-50,-20 30,-20 50,20 -30,20", shape(NodeShape.PARALLELOGRAM_ALT).getAttribute("points"));
        assertEquals("-30,-20 30,-20 50,20 -50,20", shape(NodeShape.TRAPEZOID).getAttribute("points"));
        assertEquals("-50,-20 50,-20 30,20 -30,20", shape(NodeShape.INV_TRAPEZOID).getAttribute("points"));
    }

    @Test
    void hexagonInsetIsHeightOverThreePointFive() throws Exception {
        String first = shape(NodeShape.HEXAGON).getAttribute("points").split(" ")[1];
        assertEquals("-38.571", first.split(",")[0].substring(0, 7));
    }

    @Test
    void straightPathShapesFillTheirBox() throws Exception {
        NodeShape[] shapes = {NodeShape.ASYMMETRIC, NodeShape.WINDOW_PANE, NodeShape.SLOPED_RECT,
            NodeShape.TRIANGLE, NodeShape.FLIPPED_TRIANGLE};
        for (NodeShape s : shapes) {
            double[] box = pathBox(shape(s).getElementsByTagName("path").item(0).getAttributes()
                    .getNamedItem("d").getNodeValue());
            assertEquals(-50, box[0], 0.001, s.name());
            assertEquals(50, box[2], 0.001, s.name());
            assertEquals(-20, box[1], 0.001, s.name());
            assertEquals(20, box[3], 0.001, s.name());
        }
    }

    @Test
    void bangAndFolderAreOneBarePath() throws Exception {
        for (NodeShape s : new NodeShape[] {NodeShape.BANG, NodeShape.FOLDER}) {
            Element e = shape(s);
            assertEquals("path", e.getTagName(), s.name());
            assertEquals("basic label-container", e.getAttribute("class"), s.name());
            assertTrue(e.getAttribute("d").endsWith("Z"), s.name());
        }
    }

    @Test
    void cloudIsOneBarePath() throws Exception {
        Element e = shape(NodeShape.CLOUD);
        assertEquals("path", e.getTagName());
        assertEquals("basic label-container", e.getAttribute("class"));
        assertTrue(e.getAttribute("d").endsWith("Z"));
    }

    /** Bounding box {minX, minY, maxX, maxY} of the absolute points of a path made of M and L commands. */
    private static double[] pathBox(String d) {
        double[] box = {1e9, 1e9, -1e9, -1e9};
        for (String pair : d.replaceAll("[MLZ]", " ").trim().split("\\s+")) {
            String[] xy = pair.split(",");
            double x = Double.parseDouble(xy[0]);
            double y = Double.parseDouble(xy[1]);
            box[0] = Math.min(box[0], x);
            box[1] = Math.min(box[1], y);
            box[2] = Math.max(box[2], x);
            box[3] = Math.max(box[3], y);
        }
        return box;
    }
}
