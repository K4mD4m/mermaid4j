// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DagreExtentsTest {

    private static final double[] HEIGHTS = {0, 180, 0, 0, 180, 0, 0, 180, 0, 0, 0, 135, 0};
    private static final double[] CENTERS = {
        0, 115, 230, 255, 370, 485, 510, 625, 740, 765, 790, 882.5, 975
    };

    private final DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
    private final Map<String, DagreNormalize.Borders> borders = new LinkedHashMap<>();

    @Test
    void centersEveryLayerAsHighAsItsHighestNode() {
        for (int rank = 0; rank < HEIGHTS.length; rank++) {
            node("n" + rank, rank, HEIGHTS[rank]);
            node("low" + rank, rank, 0);
        }

        DagreExtents.positionY(graph, 25);

        for (int rank = 0; rank < CENTERS.length; rank++) {
            assertEquals(CENTERS[rank], graph.nodeAttributes("n" + rank).y);
            assertEquals(CENTERS[rank], graph.nodeAttributes("low" + rank).y);
        }
    }

    @Test
    void keepsALayerForARankWithoutNodes() {
        NodeData first = node("A", 0, 10);
        NodeData last = node("B", 2, 10);

        DagreExtents.positionY(graph, 25);

        assertEquals(5, first.y);
        assertEquals(65, last.y);
    }

    @Test
    void leavesSubgraphsWithChildrenOutOfTheLayers() {
        NodeData subgraph = node("group", 0, 500);
        node("A", 0, 10);
        node("B", 1, 10);
        graph.setParent("A", "group");

        DagreExtents.positionY(graph, 25);

        assertEquals(0, subgraph.y);
        assertEquals(5, graph.nodeAttributes("A").y);
        assertEquals(40, graph.nodeAttributes("B").y);
    }

    @Test
    void boxesSubgraphsBetweenTheirBorderNodes() {
        for (int rank = 0; rank < HEIGHTS.length; rank++) {
            node("n" + rank, rank, HEIGHTS[rank]);
        }
        NodeData client = subgraph("Client", 0, 5);
        NodeData services = subgraph("Services", 3, 8);
        NodeData storage = subgraph("Storage", 10, 12);

        DagreExtents.positionY(graph, 25);
        DagreExtents.removeBorderNodes(graph, borders);

        assertBox(client, 242.5, 485);
        assertBox(services, 497.5, 485);
        assertBox(storage, 882.5, 185);
    }

    @Test
    void removesOnlyTheBorderNodesAndTheirEdges() {
        NodeData first = node("A", 0, 10);
        node("B", 1, 10);
        EdgeData edge = new EdgeData();
        graph.setEdge("A", "B", "", edge);
        subgraph("group", 0, 1);
        graph.setParent("A", "group");
        String left = borders.get("group").left().get(1);
        graph.setEdge(borders.get("group").left().get(0), left, "", new EdgeData());

        DagreExtents.removeBorderNodes(graph, borders);

        assertEquals(List.of("A", "B", "group"), graph.nodeIds());
        assertEquals(List.of(new Edge("A", "B", "")), graph.edges());
        assertEquals(edge, graph.edgeAttributes(new Edge("A", "B", "")));
        assertEquals(List.of("A"), graph.children("group"));
        assertEquals(10, first.height);
    }

    private NodeData node(String id, int rank, double height) {
        NodeData node = new NodeData();
        node.rank = rank;
        node.height = height;
        graph.setNode(id, node);
        return node;
    }

    /** Adds a subgraph with its border nodes; only the last left and right ones have their x. */
    private NodeData subgraph(String id, int minRank, int maxRank) {
        NodeData subgraph = node(id, 0, 0);
        subgraph.borderTop = Optional.of(border(id, "bt", minRank, 0));
        subgraph.borderBottom = Optional.of(border(id, "bb", maxRank, 0));
        List<String> left = new ArrayList<>();
        List<String> right = new ArrayList<>();
        for (int rank = minRank; rank <= maxRank; rank++) {
            boolean last = rank == maxRank;
            left.add(border(id, "bl", rank, last ? 0 : -50));
            right.add(border(id, "br", rank, last ? 210.9423 : 500));
        }
        borders.put(id, new DagreNormalize.Borders(left, right));
        return subgraph;
    }

    private String border(String subgraph, String side, int rank, double x) {
        String id = subgraph + side + rank;
        NodeData border = node(id, rank, 0);
        border.dummy = Dummy.BORDER;
        border.x = x;
        graph.setParent(id, subgraph);
        return id;
    }

    private static void assertBox(NodeData subgraph, double y, double height) {
        assertEquals(y, subgraph.y);
        assertEquals(height, subgraph.height);
        assertEquals(210.9423, subgraph.width);
        assertEquals(105.4712, subgraph.x, 1e-4);
    }
}
