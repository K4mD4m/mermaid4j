// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.text.ClassicTextMetrics;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Node sizes for the classic look. Rectangles, cylinders and the simple outline shapes follow the classic
 * rules; every other shape keeps the neo size of {@link NodeSizing}, including its font.
 */
final class ClassicNodeSizing {

    private static final double FONT_SIZE = 16;
    private static final double WRAP_WIDTH = 120;
    private static final double MIN_LABEL_WIDTH = 120;
    private static final double PADDING = 15;
    /** How far the frame lines of a subroutine stand out from its body. */
    private static final double FRAME_WIDTH = 8;
    /** Points Mermaid samples on each end cap of a stadium. */
    private static final int ARC_POINTS = 50;
    private static final Set<NodeShape> CLASSIC = EnumSet.of(NodeShape.RECT, NodeShape.CYLINDER, NodeShape.ROUND,
            NodeShape.DIAMOND, NodeShape.STADIUM, NodeShape.ASYMMETRIC, NodeShape.HEXAGON, NodeShape.SUBROUTINE,
            NodeShape.PARALLELOGRAM, NodeShape.PARALLELOGRAM_ALT, NodeShape.TRAPEZOID, NodeShape.INV_TRAPEZOID);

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
        if (!CLASSIC.contains(shape)) {
            return NodeSizing.measure(shape, label, metadata);
        }
        List<String> lines = ClassicTextMetrics.lines(LabelText.parse(label).displayText(), WRAP_WIDTH, FONT_SIZE);
        double lw = MIN_LABEL_WIDTH;
        for (String line : lines) {
            // Only a single word wider than the wrapping width can widen the label.
            lw = Math.max(lw, ClassicTextMetrics.width(line, FONT_SIZE));
        }
        double lh = lines.size() * ClassicTextMetrics.lineHeight(FONT_SIZE);
        double[] box = box(shape, lw, lh);
        return new double[] {box[0], box[1], lw, lh};
    }

    /** Returns {width, height} of the drawn outline around a label of the given size. */
    private static double[] box(NodeShape shape, double lw, double lh) {
        double w = lw + PADDING;
        double h = lh + PADDING;
        return switch (shape) {
            case RECT -> new double[] {lw + 4 * PADDING, lh + 2 * PADDING};
            case ROUND -> new double[] {lw + 2 * PADDING, lh + 2 * PADDING};
            case DIAMOND -> new double[] {w + h, w + h};
            case STADIUM -> new double[] {stadiumWidth(lw, lh, h), h};
            case ASYMMETRIC -> new double[] {w + h / 4, h};
            case HEXAGON -> new double[] {w + h / 2, h};
            case SUBROUTINE -> new double[] {w + 2 * FRAME_WIDTH, h};
            case PARALLELOGRAM, PARALLELOGRAM_ALT, TRAPEZOID -> new double[] {w + h, h};
            // Unlike its mirror image, this one pads the label on every side.
            case INV_TRAPEZOID -> new double[] {w + PADDING + h + PADDING, h + PADDING};
            // The cylinder box is the body plus both caps, three vertical radii in all.
            case CYLINDER -> new double[] {w, h + 3 * (w / 2 / (2.5 + w / 50))};
            default -> throw new IllegalStateException("No classic size for " + shape);
        };
    }

    private static double stadiumWidth(double lw, double lh, double h) {
        // The sampled caps sit just inside their circles; the label has to clear the inscribed one.
        double diameter = h * Math.cos(Math.PI / (2 * (ARC_POINTS - 1)));
        double capWidthAtLabel = Math.sqrt(Math.max(0, diameter * diameter - lh * lh));
        double aroundLabel = Math.max(lw + PADDING + h / 4, lw + PADDING + h - capWidthAtLabel);
        return Math.max(aroundLabel, 1.5 * h + (h - diameter));
    }
}
