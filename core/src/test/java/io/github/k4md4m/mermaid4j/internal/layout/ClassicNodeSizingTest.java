// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ClassicNodeSizingTest {

    @Test
    void rectanglePadsTheMinimumLabelWidth() {
        assertArrayEquals(new double[] {180, 54, 120, 24}, measure(NodeShape.RECT, "Web app"), 0.001);
    }

    @Test
    void cylinderBoxIncludesBothCaps() {
        assertArrayEquals(new double[] {135, 77.9423, 120, 24}, measure(NodeShape.CYLINDER, "Local cache"), 0.001);
    }

    @Test
    void wrappedLabelAddsALine() {
        assertArrayEquals(new double[] {180, 78, 120, 48},
                measure(NodeShape.RECT, "Authentication service"), 0.001);
    }

    @Test
    void longWordWidensTheLabel() {
        // Twenty "m" of 1706/2048 em at 16 px.
        assertArrayEquals(new double[] {326.5625, 54, 266.5625, 24},
                measure(NodeShape.RECT, "m".repeat(20)), 0.001);
    }

    @Test
    void otherShapesKeepTheNeoSize() {
        assertArrayEquals(NodeSizing.measure(NodeShape.DIAMOND, "Web app"),
                measure(NodeShape.DIAMOND, "Web app"), 0.001);
    }

    private static double[] measure(NodeShape shape, String label) {
        return ClassicNodeSizing.measure(shape, label, Map.of());
    }
}
