// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import java.util.List;
import org.junit.jupiter.api.Test;

class DagreAcyclicTest {

    private static final Edge AUTH_TO_UI = new Edge("Auth", "UI", "L_Auth_UI_0");

    @Test
    void reversesOnlyTheBackEdgeOfFlowchartWithSubgraphs() {
        DagreGraph<NodeData, EdgeData> graph = flowchartWithBackEdge();
        EdgeData token = graph.edgeAttributes(AUTH_TO_UI);

        double ranksep = DagreAcyclic.makeSpaceForEdgeLabels(graph, 50);
        DagreAcyclic.run(graph);

        assertEquals(25, ranksep);
        assertEquals(6, graph.edges().size());
        for (Edge edge : graph.edges()) {
            assertEquals(2, graph.edgeAttributes(edge).minlen);
        }
        List<Edge> reversed = graph.edges().stream()
                .filter(edge -> graph.edgeAttributes(edge).reversed)
                .toList();
        assertEquals(1, reversed.size());
        Edge edge = reversed.get(0);
        assertEquals("UI", edge.v());
        assertEquals("Auth", edge.w());
        assertSame(token, graph.edgeAttributes(edge));
        assertEquals(39.140625, token.labelWidth);
        assertEquals(24, token.labelHeight);
    }

    @Test
    void undoRestoresTheReversedEdgeWithItsPointsReversed() {
        DagreGraph<NodeData, EdgeData> graph = flowchartWithBackEdge();
        EdgeData token = graph.edgeAttributes(AUTH_TO_UI);
        DagreAcyclic.run(graph);
        token.points.addAll(List.of(new Point(1, 2), new Point(3, 4), new Point(5, 6)));

        DagreAcyclic.undo(graph);

        assertEquals(6, graph.edges().size());
        assertSame(token, graph.edgeAttributes(AUTH_TO_UI));
        assertFalse(token.reversed);
        assertEquals(List.of(new Point(5, 6), new Point(3, 4), new Point(1, 2)), token.points);
    }

    @Test
    void keepsReversedEdgeApartFromParallelEdge() {
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        node(graph, "a", 0, 0);
        node(graph, "b", 0, 0);
        EdgeData forward = edge(graph, "a", "b", "forward");
        EdgeData back = edge(graph, "b", "a", "back");

        DagreAcyclic.run(graph);

        assertEquals(2, graph.outEdges("a").size());
        assertTrue(graph.outEdges("b").isEmpty());
        assertTrue(back.reversed);
        assertFalse(forward.reversed);

        DagreAcyclic.undo(graph);

        assertSame(forward, graph.edgeAttributes(new Edge("a", "b", "forward")));
        assertSame(back, graph.edgeAttributes(new Edge("b", "a", "back")));
        assertEquals(2, graph.edges().size());
    }

    @Test
    void keepsEdgeNamedLikeAReversedEdge() {
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        node(graph, "a", 0, 0);
        node(graph, "b", 0, 0);
        EdgeData forward = edge(graph, "a", "b", "rev1");
        EdgeData back = edge(graph, "b", "a", "x");

        DagreAcyclic.run(graph);

        assertEquals(2, graph.edges().size());
        assertSame(forward, graph.edgeAttributes(new Edge("a", "b", "rev1")));
        assertSame(back, graph.edgeAttributes(new Edge("a", "b", "rev2")));

        DagreAcyclic.undo(graph);

        assertEquals(2, graph.edges().size());
        assertSame(forward, graph.edgeAttributes(new Edge("a", "b", "rev1")));
        assertSame(back, graph.edgeAttributes(new Edge("b", "a", "x")));
    }

    @Test
    void reversesLongCycleWithoutStackOverflow() {
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        int size = 20_000;
        for (int i = 0; i < size; i++) {
            node(graph, "n" + i, 0, 0);
        }
        for (int i = 0; i < size; i++) {
            edge(graph, "n" + i, "n" + (i + 1) % size, "e");
        }

        DagreAcyclic.run(graph);

        assertEquals(2, graph.outEdges("n0").size());
        assertTrue(graph.outEdges("n" + (size - 1)).isEmpty());
    }

    /** Three subgraphs and six edges, of which only the labeled one from Auth closes a cycle. */
    private static DagreGraph<NodeData, EdgeData> flowchartWithBackEdge() {
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        for (String subgraph : List.of("Storage", "Services", "Client")) {
            node(graph, subgraph, 0, 0);
        }
        double cylinder = 77.9423076923077;
        child(graph, "UI", "Client", 180, 54);
        child(graph, "Cache", "Client", 135, cylinder);
        child(graph, "API", "Services", 180, 54);
        child(graph, "Auth", "Services", 180, 54);
        child(graph, "Orders", "Services", 180, 54);
        child(graph, "DB", "Storage", 135, cylinder);
        edge(graph, "UI", "API", "L_UI_API_0");
        edge(graph, "UI", "Cache", "L_UI_Cache_0");
        edge(graph, "API", "Auth", "L_API_Auth_0");
        edge(graph, "API", "Orders", "L_API_Orders_0");
        edge(graph, "Orders", "DB", "L_Orders_DB_0");
        EdgeData token = edge(graph, "Auth", "UI", "L_Auth_UI_0");
        token.labelWidth = 39.140625;
        token.labelHeight = 24;
        return graph;
    }

    private static void node(
            DagreGraph<NodeData, EdgeData> graph, String id, double width, double height) {
        NodeData data = new NodeData();
        data.width = width;
        data.height = height;
        graph.setNode(id, data);
    }

    private static void child(
            DagreGraph<NodeData, EdgeData> graph,
            String id,
            String parent,
            double width,
            double height) {
        node(graph, id, width, height);
        graph.setParent(id, parent);
    }

    private static EdgeData edge(
            DagreGraph<NodeData, EdgeData> graph, String v, String w, String name) {
        EdgeData data = new EdgeData();
        graph.setEdge(v, w, name, data);
        return data;
    }
}
