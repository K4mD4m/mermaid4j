// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.render.BucketGeometry;
import io.github.k4md4m.mermaid4j.internal.render.PersonGeometry;
import io.github.k4md4m.mermaid4j.internal.text.ClassicTextMetrics;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Node sizes for the classic look. Rectangles, circles, triangles, cylinders and the other simple shapes follow
 * the classic rules; every other shape, among them double circles, documents and the lined cylinder, keeps the
 * neo size of {@link NodeSizing}, including its font.
 */
final class ClassicNodeSizing {

    private static final double FONT_SIZE = 16;
    private static final double WRAP_WIDTH = 120;
    private static final double MIN_LABEL_WIDTH = 120;
    private static final double PADDING = 15;
    /** How far the frame lines of a subroutine stand out from its body. */
    private static final double FRAME_WIDTH = 8;
    /** Side of the cut corner of a notched rectangle. */
    private static final double NOTCH_SIZE = 12;
    /** How far the back pane of a window reaches past the front one. */
    private static final double PANE_OFFSET = 10;
    /** Points Mermaid samples on each end cap of a stadium. */
    private static final int ARC_POINTS = 50;
    private static final Set<NodeShape> CLASSIC = EnumSet.of(NodeShape.RECT, NodeShape.CYLINDER, NodeShape.ROUND,
            NodeShape.DIAMOND, NodeShape.STADIUM, NodeShape.ASYMMETRIC, NodeShape.HEXAGON, NodeShape.SUBROUTINE,
            NodeShape.PARALLELOGRAM, NodeShape.PARALLELOGRAM_ALT, NodeShape.TRAPEZOID, NodeShape.INV_TRAPEZOID,
            NodeShape.NOTCHED_RECT, NodeShape.TEXT, NodeShape.TRIANGLE, NodeShape.FLIPPED_TRIANGLE,
            NodeShape.SLOPED_RECT, NodeShape.WINDOW_PANE, NodeShape.LINED_RECT, NodeShape.DIVIDED_RECT,
            NodeShape.DATA_STORE, NodeShape.CIRCLE, NodeShape.PERSON,
            NodeShape.BUCKET, NodeShape.DELAY, NodeShape.CURVED_TRAPEZOID, NodeShape.BOW_RECT,
            NodeShape.H_CYLINDER, NodeShape.TAGGED_RECT);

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
        return measure(shape, label, metadata, LabelType.TEXT);
    }

    /**
     * Measures a node whose label was written as {@code labelType}; Markdown markers take no room.
     *
     * @param shape the node shape
     * @param label the label source text
     * @param metadata the node metadata, used by icon and image nodes
     * @param labelType how the label was written
     * @return {width, height, labelWidth, labelHeight}
     */
    static double[] measure(NodeShape shape, String label, Map<String, String> metadata, LabelType labelType) {
        if (!CLASSIC.contains(shape)) {
            return NodeSizing.measure(shape, label, metadata, true, labelType);
        }
        String text = NodeSizing.displayText(label, labelType);
        List<String> lines = ClassicTextMetrics.lines(text, WRAP_WIDTH, FONT_SIZE);
        boolean blank = NodeSizing.isBlankLabel(text);
        double lw = blank ? 0 : labelWidth(shape, text, lines);
        double lh = blank ? 0 : lines.size() * ClassicTextMetrics.lineHeight(FONT_SIZE);
        double[] box = box(shape, lw, lh);
        return new double[] {box[0], box[1], lw, lh};
    }

    private static double labelWidth(NodeShape shape, String text, List<String> lines) {
        // A circle grows in both directions with its label, so Mermaid gives it no minimum width.
        double lw = shape != NodeShape.CIRCLE || isWrapped(text, lines) ? MIN_LABEL_WIDTH : 0;
        for (String line : lines) {
            // Only a single word wider than the wrapping width can widen a wrapped label.
            lw = Math.max(lw, ClassicTextMetrics.width(line, FONT_SIZE));
        }
        return lw;
    }

    private static boolean isWrapped(String text, List<String> lines) {
        return lines.size() > ClassicTextMetrics.lines(text, Double.MAX_VALUE, FONT_SIZE).size();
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
            case NOTCHED_RECT -> new double[] {w + NOTCH_SIZE, h};
            case TEXT -> new double[] {w, h};
            case TRIANGLE, FLIPPED_TRIANGLE -> new double[] {w + lh, w + lh};
            // The slope adds half the padded height on top.
            case SLOPED_RECT -> new double[] {lw + 2 * PADDING, 1.5 * (lh + 2 * PADDING)};
            case WINDOW_PANE -> new double[] {lw + 2 * PADDING + PANE_OFFSET, lh + 2 * PADDING + PANE_OFFSET};
            case LINED_RECT -> new double[] {lw + 2 * PADDING + 2 * FRAME_WIDTH, lh + 2 * PADDING};
            // The strip above the dividing line adds a fifth of the padded height.
            case DIVIDED_RECT -> new double[] {w, 1.2 * h};
            case DATA_STORE -> new double[] {lw + 4 * PADDING, lh + 2 * PADDING};
            // The radius is half the diagonal of the label box plus half the padding.
            case CIRCLE -> {
                double d = Math.hypot(lw, lh) + PADDING;
                yield new double[] {d, d};
            }
            case PERSON -> PersonGeometry.boxOfLabel(lw, lh);
            case BUCKET -> BucketGeometry.boxOfLabel(lw, lh);
            // The cylinder box is the body plus both caps, three vertical radii in all.
            case CYLINDER -> new double[] {w, h + 3 * NodeSizing.capRadius(w)};
            case DELAY -> {
                double height = lh + 2 * PADDING;
                yield new double[] {lw + 2 * PADDING + 2 * NodeSizing.capClearance(height, lh), height};
            }
            // Display: at least a quarter wider than the padded label.
            case CURVED_TRAPEZOID -> {
                double height = lh + 2 * PADDING;
                double side = Math.max(height / 4, NodeSizing.capClearance(height, lh));
                double padded = lw + 2 * PADDING;
                yield new double[] {Math.max(padded + 2 * side, 1.25 * padded), height};
            }
            // Stored data: the concave arcs add one horizontal radius.
            case BOW_RECT -> new double[] {lw + 2 * PADDING + NodeSizing.capRadius(h), h};
            // The caps are on the sides, so they add three horizontal radii to the width.
            case H_CYLINDER -> {
                double height = lh + PADDING / 2;
                yield new double[] {lw + PADDING / 2 + 3 * NodeSizing.capRadius(height), height};
            }
            // The tag widens the box by a fifth of its height.
            case TAGGED_RECT -> new double[] {lw + 2 * PADDING + 0.2 * (lh + 2 * PADDING), lh + 2 * PADDING};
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
