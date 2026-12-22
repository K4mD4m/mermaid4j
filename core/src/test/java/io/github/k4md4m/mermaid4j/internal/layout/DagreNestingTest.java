// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DagreNestingTest {

    @Test
    void ranksFlowchartWithSubgraphs() {
        DagreGraph<NodeData, EdgeData> graph = flowchart();
        DagreAcyclic.makeSpaceForEdgeLabels(graph, 50);
        DagreAcyclic.run(graph);

        int maxRank = layer(graph);

        assertEquals(12, maxRank);
        Map<String, Integer> expected =
                Map.of("UI", 1, "Cache", 4, "API", 4, "Auth", 7, "Orders", 7, "DB", 11);
        expected.forEach((id, rank) -> assertEquals(rank, graph.nodeAttributes(id).rank, id));
        assertSubgraph(graph, "Client", 0, 5);
        assertSubgraph(graph, "Services", 3, 8);
        assertSubgraph(graph, "Storage", 10, 12);
        assertEquals(6, graph.edges().size());
        assertFalse(graph.nodeIds().stream()
                .anyMatch(id -> graph.nodeAttributes(id).dummy == Dummy.ROOT));
    }

    @Test
    void multipliesMinlenAndWeighsBorderEdges() {
        DagreGraph<NodeData, EdgeData> graph = flowchart();

        DagreNesting.Nesting nesting = DagreNesting.run(graph);

        assertEquals(3, nesting.nodeRankFactor());
        assertEquals(3, graph.edgeAttributes(new Edge("UI", "API", "L_UI_API_0")).minlen);
        String top = graph.nodeAttributes("Client").borderTop.orElseThrow();
        EdgeData border = graph.edgeAttributes(new Edge(top, "UI", ""));
        assertEquals(14, border.weight);
        assertEquals(1, border.minlen);
        for (Edge edge : graph.outEdges(nesting.root())) {
            assertEquals(0, graph.edgeAttributes(edge).weight);
        }
        assertEquals(9, graph.outEdges(nesting.root()).size());
    }

    @Test
    void keepsNestedSubgraphInsideItsParent() {
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        List.of("outer", "inner", "a", "b").forEach(id -> graph.setNode(id, new NodeData()));
        graph.setParent("inner", "outer");
        graph.setParent("a", "inner");
        graph.setParent("b", "outer");
        graph.setEdge("a", "b", "", new EdgeData());

        layer(graph);

        NodeData outer = graph.nodeAttributes("outer");
        NodeData inner = graph.nodeAttributes("inner");
        assertEquals(0, outer.minRank);
        assertTrue(inner.minRank > outer.minRank && inner.maxRank < outer.maxRank);
        int a = graph.nodeAttributes("a").rank;
        assertTrue(a > inner.minRank && a < inner.maxRank);
    }

    @Test
    void handlesDeeplyNestedSubgraphsWithoutStackOverflow() {
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        for (int i = 0; i < 2000; i++) {
            graph.setNode("n" + i, new NodeData());
            if (i > 0) {
                graph.setParent("n" + i, "n" + (i - 1));
            }
        }

        DagreNesting.Nesting nesting = DagreNesting.run(graph);

        assertEquals(3999, nesting.nodeRankFactor());
    }

    @Test
    void removesEmptyRanksExceptMultiplesOfTheFactor() {
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        for (int rank : new int[] {-2, 2, 9}) {
            NodeData node = new NodeData();
            node.rank = rank;
            graph.setNode("r" + rank, node);
        }

        DagreNesting.removeEmptyRanks(graph, new DagreNesting.Nesting("", 3));

        // Of the ranks between the nodes only those 3, 6 and 9 above the first one remain.
        assertEquals(-2, graph.nodeAttributes("r-2").rank);
        assertEquals(0, graph.nodeAttributes("r2").rank);
        assertEquals(3, graph.nodeAttributes("r9").rank);
    }

    private static int layer(DagreGraph<NodeData, EdgeData> graph) {
        DagreNesting.Nesting nesting = DagreNesting.run(graph);
        DagreNetworkSimplex.rank(
                        graph,
                        edge -> graph.edgeAttributes(edge).minlen,
                        edge -> graph.edgeAttributes(edge).weight)
                .forEach((id, rank) -> graph.nodeAttributes(id).rank = rank);
        DagreNesting.removeEmptyRanks(graph, nesting);
        DagreNesting.cleanup(graph, nesting);
        DagreNesting.normalizeRanks(graph);
        return DagreNesting.assignRankMinMax(graph);
    }

    private static void assertSubgraph(
            DagreGraph<NodeData, EdgeData> graph, String id, int minRank, int maxRank) {
        NodeData subgraph = graph.nodeAttributes(id);
        assertEquals(minRank, subgraph.minRank, id);
        assertEquals(maxRank, subgraph.maxRank, id);
    }

    /** The graph of the corpus flowchart with three subgraphs, as Mermaid builds it. */
    private static DagreGraph<NodeData, EdgeData> flowchart() {
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        for (String id :
                "Storage Services Client UI Cache API Auth Orders DB".split(" ")) {
            graph.setNode(id, new NodeData());
        }
        for (String pair :
                "UI:Client Cache:Client API:Services Auth:Services Orders:Services DB:Storage"
                        .split(" ")) {
            String[] parts = pair.split(":");
            graph.setParent(parts[0], parts[1]);
        }
        for (String edge : "UI-API UI-Cache API-Auth API-Orders Orders-DB Auth-UI".split(" ")) {
            String[] ends = edge.split("-");
            EdgeData data = new EdgeData();
            if (edge.equals("Auth-UI")) {
                data.labelWidth = 39.140625;
                data.labelHeight = 24;
            }
            graph.setEdge(ends[0], ends[1], "L_" + ends[0] + "_" + ends[1] + "_0", data);
        }
        return graph;
    }
}
