// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.model.Direction;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DagreCoordinatesTest {

    private static final double CYLINDER_HEIGHT = 77.9423;

    private final DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();

    @Test
    void endsEdgesOnTheNodeBorderTowardsTheNearestInteriorPoint() {
        node("UI", 123, 156.9423, 180, 54);
        node("API", 378, 404.9423, 180, 54);
        EdgeData edge = edge("UI", "API", new Point(238, 187.94), new Point(263, 187.94));

        DagreCoordinates.assignNodeIntersects(graph);

        assertEquals(4, edge.points.size());
        assertPoint(213, 181.20, edge.points.get(0));
        assertPoint(363.69, 377.94, edge.points.get(3));
    }

    @Test
    void endsEdgesOnTheSidesOfTheNodeBoxes() {
        node("UI", 123, 156.9423, 180, 54);
        node("Cache", 378, 81.9712, 135, CYLINDER_HEIGHT);
        EdgeData edge = edge("UI", "Cache", new Point(238, 81.97), new Point(263, 81.97));

        DagreCoordinates.assignNodeIntersects(graph);

        assertPoint(164.42, 129.94, edge.points.get(0));
        assertPoint(310.5, 81.97, edge.points.get(3));
    }

    @Test
    void aimsAtTheOtherNodeWithoutInteriorPoints() {
        node("A", 0, 0, 10, 10);
        node("B", 100, 0, 20, 10);
        EdgeData edge = edge("A", "B");

        DagreCoordinates.assignNodeIntersects(graph);

        assertEquals(List.of(new Point(5, 0), new Point(90, 0)), edge.points);
    }

    @Test
    void adjustThenUndoRestoresSizesInEveryDirection() {
        NodeData node = node("A", 0, 0, 180, 54);
        node("B", 0, 0, 10, 10);
        EdgeData edge = edge("A", "B");
        edge.labelWidth = 39;
        edge.labelHeight = 24;

        for (Direction direction : Direction.values()) {
            DagreCoordinates.adjust(graph, direction);
            boolean swapped = direction == Direction.LR || direction == Direction.RL;
            assertEquals(swapped ? 54 : 180, node.width);
            assertEquals(swapped ? 24 : 39, edge.labelWidth);

            DagreCoordinates.undo(graph, direction);
            assertEquals(180, node.width);
            assertEquals(54, node.height);
            assertEquals(39, edge.labelWidth);
            assertEquals(24, edge.labelHeight);
        }
    }

    @Test
    void undoKeepsTopToBottomCoordinates() {
        assertUndo(Direction.TB, new Point(1, 2), new Point(3, 5), new Point(7, 11));
    }

    @Test
    void undoMirrorsBottomToTopCoordinates() {
        assertUndo(Direction.BT, new Point(1, -2), new Point(3, -5), new Point(7, -11));
    }

    @Test
    void undoSwapsLeftToRightCoordinates() {
        assertUndo(Direction.LR, new Point(2, 1), new Point(5, 3), new Point(11, 7));
    }

    @Test
    void undoMirrorsAndSwapsRightToLeftCoordinates() {
        assertUndo(Direction.RL, new Point(-2, 1), new Point(-5, 3), new Point(-11, 7));
    }

    @Test
    void movesTheDrawingToTheMarginAndReturnsItsSize() {
        NodeData a = node("A", -50, -20, 20, 10);
        NodeData b = node("B", 40, 30, 20, 10);
        EdgeData edge = edge("A", "B", new Point(-10, 0));
        edge.labelWidth = 6;
        edge.labelHeight = 4;
        edge.labelPosition = Optional.of(new Point(-70, 0));

        DagreCoordinates.Size size = DagreCoordinates.translateGraph(graph, 8, 8);

        assertEquals(new DagreCoordinates.Size(139, 76), size);
        assertPoint(31, 13, new Point(a.x, a.y));
        assertPoint(121, 63, new Point(b.x, b.y));
        assertEquals(List.of(new Point(71, 33)), edge.points);
        assertEquals(Optional.of(new Point(11, 33)), edge.labelPosition);
    }

    private void assertUndo(Direction direction, Point center, Point point, Point label) {
        NodeData node = node("A", 1, 2, 30, 10);
        node("B", 0, 0, 10, 10);
        EdgeData edge = edge("A", "B", new Point(3, 5));
        edge.labelPosition = Optional.of(new Point(7, 11));

        DagreCoordinates.undo(graph, direction);

        assertEquals(center, new Point(node.x, node.y));
        assertEquals(List.of(point), edge.points);
        assertEquals(Optional.of(label), edge.labelPosition);
    }

    private NodeData node(String id, double x, double y, double width, double height) {
        NodeData data = new NodeData();
        data.x = x;
        data.y = y;
        data.width = width;
        data.height = height;
        graph.setNode(id, data);
        return data;
    }

    private EdgeData edge(String v, String w, Point... points) {
        EdgeData data = new EdgeData();
        data.points.addAll(List.of(points));
        graph.setEdge(v, w, "L_" + v + "_" + w + "_0", data);
        return data;
    }

    private static void assertPoint(double x, double y, Point actual) {
        assertEquals(x, actual.x(), 0.01);
        assertEquals(y, actual.y(), 0.01);
    }
}
