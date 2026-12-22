// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import io.github.k4md4m.mermaid4j.internal.model.Direction;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * The coordinate passes of the dagre layout, following {@code dagre/coordinate-system.js} and
 * {@code dagre/layout.js} of dagre-d3-es 7.0.14. The layout itself always runs from top to bottom;
 * {@link #adjust} and {@link #undo} map the other directions to it and back.
 */
final class DagreCoordinates {

    /** The size of a drawing, margins included. */
    record Size(double width, double height) {}

    private DagreCoordinates() {}

    /** Prepares node and label sizes for the layout of the given direction. */
    static void adjust(DagreGraph<NodeData, EdgeData> graph, Direction direction) {
        if (isHorizontal(direction)) {
            swapWidthHeight(graph);
        }
    }

    /** Turns the result of the top to bottom layout into the given direction. */
    static void undo(DagreGraph<NodeData, EdgeData> graph, Direction direction) {
        if (direction == Direction.BT || direction == Direction.RL) {
            mapPositions(graph, point -> new Point(point.x(), -point.y()));
        }
        if (isHorizontal(direction)) {
            mapPositions(graph, point -> new Point(point.y(), point.x()));
            swapWidthHeight(graph);
        }
    }

    /**
     * Moves nodes, edge points and labels so that the nodes and labels start at the margins. Like
     * dagre, it measures the far side of the drawing from no less than zero.
     *
     * @return the size of the drawing with the margin on both sides
     */
    static Size translateGraph(
            DagreGraph<NodeData, EdgeData> graph, double marginX, double marginY) {
        Extremes extremes = new Extremes();
        for (String id : graph.nodeIds()) {
            NodeData node = graph.nodeAttributes(id);
            extremes.add(node.x, node.y, node.width, node.height);
        }
        for (Edge edge : graph.edges()) {
            EdgeData data = graph.edgeAttributes(edge);
            data.labelPosition.ifPresent(label ->
                    extremes.add(label.x(), label.y(), data.labelWidth, data.labelHeight));
        }
        double left = extremes.minX - marginX;
        double top = extremes.minY - marginY;
        mapPositions(graph, point -> new Point(point.x() - left, point.y() - top));
        return new Size(extremes.maxX - left + marginX, extremes.maxY - top + marginY);
    }

    /**
     * Completes the route of every edge with the points where the boxes of its two nodes meet the
     * line to the nearest interior point, or to the other node if there is none.
     */
    static void assignNodeIntersects(DagreGraph<NodeData, EdgeData> graph) {
        for (Edge edge : graph.edges()) {
            List<Point> points = graph.edgeAttributes(edge).points;
            NodeData tail = graph.nodeAttributes(edge.v());
            NodeData head = graph.nodeAttributes(edge.w());
            Point first = points.isEmpty() ? new Point(head.x, head.y) : points.get(0);
            Point last =
                    points.isEmpty() ? new Point(tail.x, tail.y) : points.get(points.size() - 1);
            points.add(0, intersectRect(tail, first));
            points.add(intersectRect(head, last));
        }
    }

    /** Returns where the border of the node box crosses the line from its center to the point. */
    private static Point intersectRect(NodeData node, Point point) {
        double dx = point.x() - node.x;
        double dy = point.y() - node.y;
        if (dx == 0 && dy == 0) {
            throw new IllegalStateException("no border point towards the center of a node");
        }
        double halfWidth = node.width / 2;
        double halfHeight = node.height / 2;
        if (Math.abs(dy) * halfWidth > Math.abs(dx) * halfHeight) {
            // Top or bottom side.
            double sy = dy < 0 ? -halfHeight : halfHeight;
            return new Point(node.x + sy * dx / dy, node.y + sy);
        }
        // Left or right side.
        double sx = dx < 0 ? -halfWidth : halfWidth;
        return new Point(node.x + sx, node.y + sx * dy / dx);
    }

    private static boolean isHorizontal(Direction direction) {
        return direction == Direction.LR || direction == Direction.RL;
    }

    private static void swapWidthHeight(DagreGraph<NodeData, EdgeData> graph) {
        for (String id : graph.nodeIds()) {
            NodeData node = graph.nodeAttributes(id);
            double width = node.width;
            node.width = node.height;
            node.height = width;
        }
        for (Edge edge : graph.edges()) {
            EdgeData data = graph.edgeAttributes(edge);
            double width = data.labelWidth;
            data.labelWidth = data.labelHeight;
            data.labelHeight = width;
        }
    }

    /** Applies the mapping to node centers, edge points and label positions. */
    private static void mapPositions(
            DagreGraph<NodeData, EdgeData> graph, UnaryOperator<Point> mapping) {
        for (String id : graph.nodeIds()) {
            NodeData node = graph.nodeAttributes(id);
            Point center = mapping.apply(new Point(node.x, node.y));
            node.x = center.x();
            node.y = center.y();
        }
        for (Edge edge : graph.edges()) {
            EdgeData data = graph.edgeAttributes(edge);
            data.points.replaceAll(mapping);
            data.labelPosition = data.labelPosition.map(mapping);
        }
    }

    /** The bounding box of the boxes added so far. */
    private static final class Extremes {
        private double minX = Double.POSITIVE_INFINITY;
        private double minY = Double.POSITIVE_INFINITY;
        private double maxX;
        private double maxY;

        void add(double x, double y, double width, double height) {
            minX = Math.min(minX, x - width / 2);
            maxX = Math.max(maxX, x + width / 2);
            minY = Math.min(minY, y - height / 2);
            maxY = Math.max(maxY, y + height / 2);
        }
    }
}
