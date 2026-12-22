// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.text.ClassicTextMetrics;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import java.util.List;
import java.util.Map;

/**
 * Node sizes for the classic look. Only {@link NodeShape#RECT} and {@link NodeShape#CYLINDER} follow the
 * classic rules so far; every other shape keeps the neo size of {@link NodeSizing}, including its font.
 */
final class ClassicNodeSizing {

    private static final double FONT_SIZE = 16;
    private static final double WRAP_WIDTH = 120;
    private static final double MIN_LABEL_WIDTH = 120;
    private static final double PADDING = 15;

    private ClassicNodeSizing() {
    }

    /**
     * Measures a node.
     *
     * @param shape the node shape
     * @param label the label source text
     * @param metadata the node metadata, used by icon and image nodes
     * @return {width, height, labelWidth, labelHeight}
     */
    static double[] measure(NodeShape shape, String label, Map<String, String> metadata) {
        if (shape != NodeShape.RECT && shape != NodeShape.CYLINDER) {
            return NodeSizing.measure(shape, label, metadata);
        }
        List<String> lines = ClassicTextMetrics.lines(LabelText.parse(label).displayText(), WRAP_WIDTH, FONT_SIZE);
        double lw = MIN_LABEL_WIDTH;
        for (String line : lines) {
            // Only a single word wider than the wrapping width can widen the label.
            lw = Math.max(lw, ClassicTextMetrics.width(line, FONT_SIZE));
        }
        double lh = lines.size() * ClassicTextMetrics.lineHeight(FONT_SIZE);
        if (shape == NodeShape.RECT) {
            return new double[] {lw + 4 * PADDING, lh + 2 * PADDING, lw, lh};
        }
        // The box is the drawn outline: the body plus both caps, three vertical radii in all.
        double w = lw + PADDING;
        double ry = w / 2 / (2.5 + w / 50);
        return new double[] {w, lh + PADDING + 3 * ry, lw, lh};
    }
}
