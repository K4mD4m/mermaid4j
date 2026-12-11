// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import org.junit.jupiter.api.Test;

class NodeSizingTest {

    private static final String LABEL = "This is the text in the box";

    @Test
    void parallelogramWidthIncludesTheSlantedSides() {
        double[] m = NodeSizing.measure(NodeShape.PARALLELOGRAM, LABEL);
        assertEquals(207, m[0], 0.01);
        assertEquals(57, m[1], 0.01);
    }

    @Test
    void hexagonUsesTheNeoPaddings() {
        double[] m = NodeSizing.measure(NodeShape.HEXAGON, LABEL);
        assertEquals(216, m[0], 0.01);
        assertEquals(112, m[1], 0.01);
    }

    @Test
    void subroutineAddsTheFrameBars() {
        double[] m = NodeSizing.measure(NodeShape.SUBROUTINE, LABEL);
        assertEquals(164, m[0], 0.01);
        assertEquals(54, m[1], 0.01);
    }

    @Test
    void notchedRectangleGrowsByTheCardPadding() {
        double[] m = NodeSizing.measure(NodeShape.NOTCHED_RECT, LABEL);
        assertEquals(176, m[0], 0.01);
        assertEquals(90, m[1], 0.01);
    }

    @Test
    void straightPathShapesFollowMermaidPaddings() {
        assertSize(NodeShape.TEXT, 135, 57);
        assertSize(NodeShape.ASYMMETRIC, 178.5, 66);
        assertSize(NodeShape.WINDOW_PANE, 162, 76);
        assertSize(NodeShape.SLOPED_RECT, 152, 99);
        assertSize(NodeShape.TRIANGLE, 192, 192);
        assertSize(NodeShape.FLIPPED_TRIANGLE, 192, 192);
    }

    private static void assertSize(NodeShape shape, double width, double height) {
        double[] m = NodeSizing.measure(shape, LABEL);
        assertEquals(width, m[0], 0.01, shape.name());
        assertEquals(height, m[1], 0.01, shape.name());
    }
}
