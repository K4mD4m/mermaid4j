// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

class NodeShapeSvgTest {

    private static Element shape(NodeShape shape) throws Exception {
        SvgWriter w = new SvgWriter().start("g");
        NodeShapeSvg.write(w, shape, 100, 40, new InlineStyle(java.util.Map.of()), "#123456");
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

    @Test
    void personIsABodyRectUnderAHeadCircle() throws Exception {
        SvgWriter w = new SvgWriter().start("g");
        NodeShapeSvg.write(w, NodeShape.PERSON, 150, 110.685,
                new InlineStyle(Map.of("fill", "#f00")), "#123456");
        Element g = (Element) DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(w.end().finish().getBytes(StandardCharsets.UTF_8)))
                .getDocumentElement().getFirstChild();
        assertEquals("g", g.getTagName());
        assertEquals("basic label-container", g.getAttribute("class"));
        Element body = (Element) g.getFirstChild();
        assertEquals("rect", body.getTagName());
        assertNumbers(body, Map.of("x", -75.0, "y", 4.3425, "width", 150.0, "height", 51.0, "rx", 22.95,
                "ry", 22.95));
        Element head = (Element) body.getNextSibling();
        assertEquals("circle", head.getTagName());
        assertNumbers(head, Map.of("cx", 0.0, "cy", -20.8425, "r", 34.5));
        assertTrue(body.getAttribute("style").contains("#f00"));
        assertEquals(body.getAttribute("style"), head.getAttribute("style"));
    }

    @Test
    void bucketIsABodyPathWithARimEllipse() throws Exception {
        List<Element> parts = window(NodeShape.BUCKET, 75, new InlineStyle(Map.of("stroke", "red")));
        assertEquals(2, parts.size());
        assertAttributes(parts.get(0), "path", "d",
                "M -75,-19.5 L -54,31.5 a 54,12 0 0 0 108,0 L 75,-19.5 a 75,12 0 0 0 -150,0 Z");
        assertTrue(parts.get(0).getAttribute("style").contains("red"));
        assertAttributes(parts.get(1), "ellipse", "cx", "0", "cy", "-19.5", "rx", "75", "ry", "12",
                "style", "fill:none;stroke:#123456;stroke-width:1px");
    }

    private static void assertNumbers(Element e, Map<String, Double> expected) {
        expected.forEach((name, value) ->
                assertEquals(value, Double.parseDouble(e.getAttribute(name)), 0.01, name));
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

    private static List<Element> window(NodeShape shape, double height, InlineStyle user) throws Exception {
        SvgWriter w = new SvgWriter().start("g");
        NodeShapeSvg.write(w, shape, 150, height, user, "#123456");
        String xml = w.end().finish();
        Element g = (Element) DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).getDocumentElement()
                .getFirstChild();
        assertEquals("g", g.getTagName());
        assertEquals("basic label-container", g.getAttribute("class"));
        List<Element> children = new ArrayList<>();
        for (org.w3c.dom.Node n = g.getFirstChild(); n != null; n = n.getNextSibling()) {
            children.add((Element) n);
        }
        return children;
    }

    private static void assertAttributes(Element e, String tag, String... pairs) {
        assertEquals(tag, e.getTagName());
        for (int i = 0; i < pairs.length; i += 2) {
            assertEquals(pairs[i + 1], e.getAttribute(pairs[i]), pairs[i]);
        }
    }

    @Test
    void drawsBrowserAndConsoleWindows() throws Exception {
        InlineStyle user = new InlineStyle(Map.of("stroke", "red"));
        List<Element> browser = window(NodeShape.BROWSER, 69, user);
        assertEquals(6, browser.size());
        assertAttributes(browser.get(0), "rect", "x", "-75", "y", "-34.5", "width", "150", "height", "69",
                "rx", "12", "style", "stroke:red !important");
        assertAttributes(browser.get(1), "line", "x1", "-75", "y1", "-16.5", "x2", "75", "y2", "-16.5",
                "style", "stroke:#123456;stroke-width:1px");
        for (int i = 0; i < 3; i++) {
            assertAttributes(browser.get(2 + i), "circle", "cx", String.valueOf(-63 + 9 * i), "cy", "-25.5",
                    "r", "2.5", "style", "fill:#123456;stroke:none");
        }
        assertAttributes(browser.get(5), "rect", "x", "-31", "y", "-30.5", "width", "94", "height", "10", "rx", "3",
                "style", "fill:none;stroke:#123456;stroke-width:1px;opacity:0.6");

        List<Element> console = window(NodeShape.CONSOLE, 71, user);
        assertEquals(2, console.size());
        assertAttributes(console.get(0), "rect", "y", "-35.5", "height", "71", "style", "stroke:red !important");
        assertAttributes(console.get(1), "text", "x", "-63", "y", "-19.5",
                "style", "font-family:monospace;font-weight:bold;font-size:14px;fill:#123456");
        assertEquals(">_", console.get(1).getTextContent());
    }
}
