// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.List;

/** Computes the size of a node box and of its label from the label text, following Mermaid's padding. */
final class NodeSizing {

    private static final double FONT_SIZE = 14;
    private static final double WRAP_WIDTH = 120;
    private static final double MIN_LABEL_WIDTH = 120;

    private NodeSizing() {
    }

    /**
     * Measures a node.
     *
     * @param shape the node shape
     * @param label the label source text
     * @return {width, height, labelWidth, labelHeight}; the label size is 0 for shapes without text
     */
    static double[] measure(NodeShape shape, String label) {
        double[] fixed = fixedSize(shape);
        if (fixed != null) {
            return fixed;
        }
        List<String> lines = TextMeasurer.lines(LabelText.parse(label).plainText(), WRAP_WIDTH, FONT_SIZE);
        double natural = 0;
        for (String line : lines) {
            natural = Math.max(natural, TextMeasurer.width(line, FONT_SIZE));
        }
        double lh = lines.size() * TextMeasurer.lineHeight(FONT_SIZE);
        double lw = Math.max(natural, MIN_LABEL_WIDTH);
        return switch (shape) {
            case ROUND -> new double[] {lw + 30, lh + 30, lw, lh};
            case DIAMOND -> new double[] {lw + lh + 30, lw + lh + 30, lw, lh};
            case PARALLELOGRAM, PARALLELOGRAM_ALT, TRAPEZOID -> leaning(lw, lh, 30, 15);
            case INV_TRAPEZOID -> leaning(lw, lh, 60, 30);
            case HEXAGON -> hexagon(lw, lh);
            case SUBROUTINE -> new double[] {lw + 44, lh + 12, lw, lh};
            case NOTCHED_RECT -> new double[] {lw + 56, lh + 48, lw, lh};
            case TEXT -> new double[] {lw + 15, lh + 15, lw, lh};
            case ASYMMETRIC -> new double[] {lw + 42 + (lh + 24) / 4, lh + 24, lw, lh};
            case WINDOW_PANE -> new double[] {lw + 42, lh + 34, lw, lh};
            case SLOPED_RECT -> new double[] {lw + 32, (lh + 24) * 1.5, lw, lh};
            case TRIANGLE, FLIPPED_TRIANGLE -> triangle(lw, lh);
            case CIRCLE -> circle(natural, lh, 30);
            case DOUBLE_CIRCLE -> circle(natural, lh, 40);
            default -> new double[] {lw + 32, lh + 24, lw, lh};
        };
    }

    /** Parallelogram and trapezoids: the slanted sides add the box height to the width of the bounding box. */
    private static double[] leaning(double lw, double lh, double padX, double padY) {
        double h = lh + padY;
        return new double[] {lw + padX + h, h, lw, lh};
    }

    /** Hexagon: the points sit a 3.5th of the height inside the box on both sides. */
    private static double[] hexagon(double lw, double lh) {
        double h = lh + 70;
        return new double[] {lw + 32 + 2 * h / 3.5, h, lw, lh};
    }

    /** Triangles are as tall as they are wide: the label width plus 30, plus the label height. */
    private static double[] triangle(double lw, double lh) {
        double s = lw + 30 + lh;
        return new double[] {s, s, lw, lh};
    }

    private static double[] circle(double natural, double lh, double padding) {
        double d = Math.max(natural, lh) + padding;
        return new double[] {d, d, natural, lh};
    }

    /** Shapes that ignore their label: {width, height, 0, 0}, or {@code null} for the others. */
    private static double[] fixedSize(NodeShape shape) {
        return switch (shape) {
            case SMALL_CIRCLE, FRAMED_CIRCLE, FILLED_CIRCLE -> new double[] {14, 14, 0, 0};
            case FORK -> new double[] {70, 10, 0, 0};
            case BOLT -> new double[] {35, 70, 0, 0};
            case CROSSED_CIRCLE -> new double[] {60, 60, 0, 0};
            case HOURGLASS -> new double[] {30, 30, 0, 0};
            default -> null;
        };
    }
}
