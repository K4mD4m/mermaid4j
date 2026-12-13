// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static io.github.k4md4m.mermaid4j.internal.render.SvgWriter.num;

import io.github.k4md4m.mermaid4j.internal.layout.MediaBox;
import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;

/**
 * Draws the outline of a node shape around the origin of the node group. The element type follows
 * Mermaid: {@code rect}, {@code circle}, {@code polygon} (with the same number of points), a single
 * {@code path} for cylinders and a {@code g} for every other shape. The outlines of the {@code g}
 * shapes are simplified to boxes.
 */
final class NodeShapeSvg {

    private static final String CONTAINER = "basic label-container";
    private static final String OUTER_PATH = "basic label-container outer-path";
    private static final double ROUND_RADIUS = 12;
    private static final double NOTCH = 12;
    private static final double SUBROUTINE_BAR = 8;
    private static final double SMALL_RADIUS = 7;
    private static final double PANE_BAR = 10;

    private NodeShapeSvg() {
    }

    /**
     * Writes the shape element.
     *
     * @param w the writer, positioned inside the node group
     * @param shape the node shape
     * @param width the box width
     * @param height the box height
     */
    static void write(SvgWriter w, NodeShape shape, double width, double height) {
        switch (shape) {
            case RECT, DATA_STORE, TEXT -> rect(w, width, height, 0);
            case ROUND -> rect(w, width, height, ROUND_RADIUS);
            case DIAMOND, PARALLELOGRAM, PARALLELOGRAM_ALT, TRAPEZOID, INV_TRAPEZOID, HEXAGON, NOTCHED_RECT,
                    SUBROUTINE -> w.empty("polygon", "class", "label-container", "points", points(shape, width, height));
            case CYLINDER -> w.empty("path", "class", OUTER_PATH, "d", cylinder(width, height, false));
            case LINED_CYLINDER -> w.empty("path", "class", OUTER_PATH, "d", cylinder(width, height, true));
            case H_CYLINDER -> w.empty("path", "class", OUTER_PATH, "d", tiltedCylinder(width, height));
            case CIRCLE -> w.empty("circle", "class", CONTAINER, "r", num(width / 2));
            case SMALL_CIRCLE -> w.empty("circle", "class", "state-start", "r", num(SMALL_RADIUS));
            case DOUBLE_CIRCLE -> doubleCircle(w, width);
            case STADIUM -> group(w, rounded(width, height, height / 2));
            case ASYMMETRIC -> group(w, asymmetric(width, height));
            case WINDOW_PANE -> group(w, windowPane(width, height));
            case SLOPED_RECT -> group(w, slopedRect(width, height));
            case TRIANGLE -> group(w, triangle(width, height, 1));
            case FLIPPED_TRIANGLE -> group(w, triangle(width, height, -1));
            case DOCUMENT, LINED_DOCUMENT, TAGGED_DOCUMENT, STACKED_DOCUMENT -> {
                w.start("g", "class", OUTER_PATH);
                for (String d : WaveShapes.paths(shape, width, height)) {
                    w.empty("path", "d", d);
                }
                w.end();
            }
            default -> group(w, box(width, height));
        }
    }

    /**
     * Writes an icon or image node: the picture box, shifted away from the label, and for an image with an
     * {@code http} or {@code https} address the image element. Icon glyphs are not drawn.
     *
     * @param w the writer, positioned inside the node group
     * @param node the icon or image node
     * @param box the placed node
     * @param labelTop whether the label is above the picture
     */
    static void writeMedia(SvgWriter w, FlowNode node, NodeBox box, boolean labelTop) {
        double[] size = MediaBox.size(node.shape(), node.metadata());
        double shift = (box.labelHeight() + MediaBox.LABEL_GAP) / 2 * (labelTop ? 1 : -1);
        w.start("g", "class", OUTER_PATH, "transform", "translate(0," + num(shift) + ")");
        w.empty("path", "d", box(size[0], size[1]));
        w.end();
        String img = node.metadata().getOrDefault("img", "");
        if (node.shape() == NodeShape.IMAGE_SQUARE && (img.startsWith("https://") || img.startsWith("http://"))
                && img.chars().allMatch(c -> c > ' ' && c != 0x7f)) {
            w.empty("image", "href", img, "width", num(size[0]), "height", num(size[1]), "preserveAspectRatio", "none",
                    "transform", "translate(" + num(-size[0] / 2) + "," + num(shift - size[1] / 2) + ")");
        }
    }

    /**
     * Returns whether the shape shows its text; Mermaid draws no label for these shapes.
     *
     * @param shape the node shape
     * @return {@code false} for the small, framed, filled and crossed circles, the fork and the bolt
     */
    static boolean hasLabel(NodeShape shape) {
        return switch (shape) {
            case SMALL_CIRCLE, FRAMED_CIRCLE, FILLED_CIRCLE, FORK, BOLT, CROSSED_CIRCLE -> false;
            default -> true;
        };
    }

    /**
     * Returns the text shown in the label of a shape.
     *
     * @param shape the node shape
     * @param text the label text
     * @return the text, empty for the hourglass
     */
    static String labelText(NodeShape shape, String text) {
        return shape == NodeShape.HOURGLASS ? "" : text;
    }

    private static void rect(SvgWriter w, double width, double height, double radius) {
        if (radius > 0) {
            w.empty("rect", "class", CONTAINER, "rx", num(radius), "ry", num(radius), "x", num(-width / 2),
                    "y", num(-height / 2), "width", num(width), "height", num(height));
        } else {
            w.empty("rect", "class", CONTAINER, "x", num(-width / 2), "y", num(-height / 2), "width", num(width),
                    "height", num(height));
        }
    }

    private static void group(SvgWriter w, String path) {
        w.start("g", "class", OUTER_PATH);
        w.empty("path", "d", path);
        w.end();
    }

    private static void doubleCircle(SvgWriter w, double width) {
        w.start("g", "class", CONTAINER);
        w.empty("circle", "class", "outer-circle", "r", num(width / 2));
        w.empty("circle", "class", "inner-circle", "r", num(width / 2 - 12));
        w.end();
    }

    private static String points(NodeShape shape, double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        double k = shape == NodeShape.HEXAGON ? height / 3.5 : height / 2;
        double[] p = switch (shape) {
            case DIAMOND -> new double[] {0, t, r, 0, 0, b, l, 0};
            case PARALLELOGRAM -> new double[] {l + k, t, r, t, r - k, b, l, b};
            case PARALLELOGRAM_ALT -> new double[] {l, t, r - k, t, r, b, l + k, b};
            case TRAPEZOID -> new double[] {l + k, t, r - k, t, r, b, l, b};
            case INV_TRAPEZOID -> new double[] {l, t, r, t, r - k, b, l + k, b};
            case HEXAGON -> new double[] {l, 0, l + k, t, r - k, t, r, 0, r - k, b, l + k, b};
            case NOTCHED_RECT -> new double[] {l + NOTCH, t, r, t, r, b, l, b, l, t + NOTCH, l + NOTCH, t};
            default -> new double[] {l, t, r, t, r, b, l, b, l, t, l + SUBROUTINE_BAR, t, l + SUBROUTINE_BAR, b,
                r - SUBROUTINE_BAR, b, r - SUBROUTINE_BAR, t, r, t};
        };
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < p.length; i += 2) {
            sb.append(i == 0 ? "" : " ").append(num(p[i])).append(',').append(num(p[i + 1]));
        }
        return sb.toString();
    }

    /** Upright cylinder; the caps are drawn above and below the layout box, the lined variant adds a second rim. */
    private static String cylinder(double width, double height, boolean lined) {
        double rx = width / 2;
        double ry = rx / (2.5 + width / 50);
        String arc = " a " + num(rx) + "," + num(ry) + " 0 0 0 ";
        String d = "M " + num(-rx) + "," + num(-height / 2)
                + arc + num(width) + ",0"
                + arc + num(-width) + ",0"
                + " l 0," + num(height)
                + arc + num(width) + ",0"
                + " l 0," + num(-height);
        if (lined) {
            d += " M " + num(-rx) + "," + num(-height / 2 + height * 0.1) + arc + num(width) + ",0";
        }
        return d;
    }

    /** Horizontal cylinder; the caps are drawn left and right of the layout box. */
    private static String tiltedCylinder(double width, double height) {
        double ry = height / 2;
        double rx = ry / (2.5 + height / 50);
        String arc = " a " + num(rx) + "," + num(ry) + " 0 0 ";
        return "M " + num(-width / 2) + "," + num(height / 2)
                + arc + "1 0," + num(-height)
                + " l " + num(width) + ",0"
                + arc + "1 0," + num(height)
                + " M " + num(width / 2) + "," + num(-height / 2)
                + arc + "0 0," + num(height)
                + " l " + num(-width) + ",0";
    }

    /** Rectangle with a notch cut into the left side; the notch depth is a quarter of the label box height. */
    private static String asymmetric(double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        return "M " + num(l) + "," + num(t) + " L " + num(l + height / 4) + ",0 L " + num(l) + "," + num(b)
                + " L " + num(r) + "," + num(b) + " L " + num(r) + "," + num(t) + " Z";
    }

    /** Rectangle with a 10px bar along the top and the left side. */
    private static String windowPane(double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        return "M " + num(l) + "," + num(t) + " L " + num(r) + "," + num(t) + " L " + num(r) + "," + num(b)
                + " L " + num(l) + "," + num(b) + " L " + num(l) + "," + num(t)
                + " M " + num(l) + "," + num(t + PANE_BAR) + " L " + num(r) + "," + num(t + PANE_BAR)
                + " M " + num(l + PANE_BAR) + "," + num(t) + " L " + num(l + PANE_BAR) + "," + num(b);
    }

    /** Rectangle whose top edge slopes up to the right; the box is a third taller than the rectangle. */
    private static String slopedRect(double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double h = height / 1.5;
        return "M " + num(l) + "," + num(-h / 4) + " L " + num(l) + "," + num(3 * h / 4)
                + " L " + num(r) + "," + num(3 * h / 4) + " L " + num(r) + "," + num(-3 * h / 4) + " Z";
    }

    /** Triangle with the apex up ({@code dir} 1) or down ({@code dir} -1). */
    private static String triangle(double width, double height, int dir) {
        double base = dir * height / 2;
        return "M " + num(-width / 2) + "," + num(base) + " L " + num(width / 2) + "," + num(base)
                + " L 0," + num(-base) + " Z";
    }

    private static String box(double width, double height) {
        return "M " + num(-width / 2) + "," + num(-height / 2) + " L " + num(width / 2) + "," + num(-height / 2)
                + " L " + num(width / 2) + "," + num(height / 2) + " L " + num(-width / 2) + "," + num(height / 2)
                + " Z";
    }

    private static String rounded(double width, double height, double radius) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        return "M " + num(l + radius) + "," + num(t) + " L " + num(r - radius) + "," + num(t)
                + " Q " + num(r) + "," + num(t) + " " + num(r) + ",0"
                + " Q " + num(r) + "," + num(b) + " " + num(r - radius) + "," + num(b)
                + " L " + num(l + radius) + "," + num(b)
                + " Q " + num(l) + "," + num(b) + " " + num(l) + ",0"
                + " Q " + num(l) + "," + num(t) + " " + num(l + radius) + "," + num(t) + " Z";
    }
}
