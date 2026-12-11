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
}
