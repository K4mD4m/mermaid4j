// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;

/**
 * Moves the end of a dagre route from the node box to the outline of the node, as Mermaid's
 * {@code insertEdge} does with the {@code intersect} function of each shape. Only diamonds, hexagons,
 * circles, cylinders, parallelograms, trapezoids and the flag shape are handled; the other shapes keep the
 * box point.
 */
final class DagreEnds {

    private static final double EPS = 1e-6;

    private DagreEnds() {
    }

    /**
     * Returns where an edge meets its node.
     *
     * @param shape the node shape
     * @param node the placed box of the node
     * @param boxEnd the point where the line to {@code neighbour} crosses the box
     * @param neighbour the route point next to the end
     * @param classic whether the chart has the classic look
     * @return the point on the outline, or {@code boxEnd} when the shape is not handled or nothing is hit
     */
    static Point onOutline(NodeShape shape, NodeBox node, Point boxEnd, Point neighbour, boolean classic) {
        double w = node.width() / 2;
        double h = node.height() / 2;
        return switch (shape) {
            case DIAMOND -> polygon(node, boxEnd, neighbour, 0, -h, w, 0, 0, h, -w, 0);
            case HEXAGON -> {
                // the depth of the pointed sides follows the look
                double m = node.height() / (classic ? 4 : 3.5);
                yield polygon(node, boxEnd, neighbour, -w, 0, m - w, -h, w - m, -h, w, 0, w - m, h, m - w, h);
            }
            // a slanted side is as wide as the box is high, the notch of the flag a quarter of the height deep
            case PARALLELOGRAM -> polygon(node, boxEnd, neighbour, h - w, -h, w, -h, w - h, h, -w, h);
            case PARALLELOGRAM_ALT -> polygon(node, boxEnd, neighbour, -w, -h, w - h, -h, w, h, h - w, h);
            case TRAPEZOID -> polygon(node, boxEnd, neighbour, h - w, -h, w - h, -h, w, h, -w, h);
            case INV_TRAPEZOID -> polygon(node, boxEnd, neighbour, -w, -h, w, -h, w - h, h, h - w, h);
            case ASYMMETRIC -> polygon(node, boxEnd, neighbour, -w, -h, h / 2 - w, 0, -w, h, w, h, w, -h);
            case CIRCLE, DOUBLE_CIRCLE -> circle(node, boxEnd, neighbour);
            case CYLINDER -> cylinder(node, boxEnd, neighbour);
            default -> boxEnd;
        };
    }

    /**
     * The crossing of the line from the node centre to the neighbour with the polygon that is nearest to the
     * neighbour. The corners are x, y pairs relative to the centre.
     */
    private static Point polygon(NodeBox node, Point boxEnd, Point neighbour, double... corners) {
        double dx = neighbour.x() - node.cx();
        double dy = neighbour.y() - node.cy();
        double farthest = -1;
        for (int i = 0; i < corners.length; i += 2) {
            int j = (i + 2) % corners.length;
            double sx = corners[j] - corners[i];
            double sy = corners[j + 1] - corners[i + 1];
            double cross = dx * sy - dy * sx;
            if (cross == 0) {
                continue;
            }
            // positions of the crossing along the line from the centre and along the side
            double along = (corners[i] * sy - corners[i + 1] * sx) / cross;
            double side = (corners[i] * dy - corners[i + 1] * dx) / cross;
            if (along >= 0 && along <= 1 && side >= -EPS && side <= 1 + EPS) {
                farthest = Math.max(farthest, along);
            }
        }
        return farthest < 0 ? boxEnd : new Point(node.cx() + farthest * dx, node.cy() + farthest * dy);
    }

    private static Point circle(NodeBox node, Point boxEnd, Point neighbour) {
        double dx = neighbour.x() - node.cx();
        double dy = neighbour.y() - node.cy();
        double length = Math.hypot(dx, dy);
        if (length == 0) {
            return boxEnd;
        }
        double scale = node.width() / 2 / length;
        return new Point(node.cx() + scale * dx, node.cy() + scale * dy);
    }

    /** The box point moved onto the elliptic cap when it lies above or below the straight sides. */
    private static Point cylinder(NodeBox node, Point boxEnd, Point neighbour) {
        double rx = node.width() / 2;
        double ry = rx / (2.5 + node.width() / 50);
        double x = boxEnd.x() - node.cx();
        boolean onSide = Math.abs(x) > rx - EPS;
        if (onSide && Math.abs(boxEnd.y() - node.cy()) <= node.height() / 2 - ry) {
            return boxEnd;
        }
        double drop = ry - ry * Math.sqrt(Math.max(0, 1 - x * x / (rx * rx)));
        return new Point(boxEnd.x(), boxEnd.y() + (neighbour.y() > node.cy() ? -drop : drop));
    }
}
