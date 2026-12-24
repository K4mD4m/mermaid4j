// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DagreCompactionTest {

    private static final double CYLINDER = 77.9423;

    @Test
    void placesTheNodesOfDocs008() {
        DagreGraph<NodeData, EdgeData> graph = DagreNestingTest.flowchart();
        List<DagreNormalize.Chain> chains =
                DagreNormalize.run(graph, DagreNormalizeTest.rankFlowchart(graph));
        DagreNormalize.parentDummyChains(graph, chains);
        Map<String, DagreNormalize.Borders> borders = DagreNormalize.addBorderSegments(graph);
        DagreOrder.run(graph, borders);
        Map<String, String> names = names(chains);
        for (String id : List.of("UI", "API", "Auth", "Orders")) {
            graph.nodeAttributes(id).width = 54;
        }
        graph.nodeAttributes("Cache").width = CYLINDER;
        graph.nodeAttributes("DB").width = CYLINDER;
        names.forEach((name, id) -> graph.nodeAttributes(id).width = name.equals("d23") ? 24 : 0);

        DagreCompaction.positionX(graph, borders, 50);

        assertX(graph, 137.942, "UI");
        assertX(graph, 62.971, "Cache", names.get("d12"), names.get("d13"));
        assertX(graph, 385.942, "API", "Orders", "DB");
        assertX(graph, 281.942, "Auth");
        assertX(graph, 168.942, names.get("d10"), names.get("d11"));
        for (int i = 21; i <= 24; i++) {
            assertX(graph, 148.942, names.get("d" + i));
        }
        assertX(graph, 260.942, names.get("d25"));
        assertX(graph, 323.942, names.get("d14"), names.get("d15"));
        for (int i = 16; i <= 20; i++) {
            assertX(graph, 385.942, names.get("d" + i));
        }
        assertSides(graph, borders.get("Client"), -11, 199.942);
        assertSides(graph, borders.get("Services"), 219.942, 447.942);
        assertSides(graph, borders.get("Storage"), 311.971, 459.913);
        assertEnds(graph, "Client", 88.971, 68.971);
        assertEnds(graph, "Services", 333.942, 302.942);
        assertEnds(graph, "Storage", 348.957, 385.942);
    }

    @Test
    void keepsNeighborsApartAroundTwoSubgraphs() {
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        for (String id : List.of("A", "B")) {
            NodeData subgraph = new NodeData();
            subgraph.borderTop = Optional.of(id);
            subgraph.maxRank = 2;
            graph.setNode(id, subgraph);
        }
        Map<String, Integer> ranks = new LinkedHashMap<>();
        for (String id : "a1 b1 x a2 b2 a3 b3 y".split(" ")) {
            NodeData node = new NodeData();
            node.rank = id.endsWith("1") || id.equals("x") ? 0 : id.endsWith("2") ? 1 : 2;
            node.width = 30 + 10 * ranks.size();
            node.dummy = id.equals("b2") ? Dummy.EDGE : Dummy.NONE;
            graph.setNode(id, node);
            ranks.put(id, node.rank);
            if (id.startsWith("a") || id.startsWith("b")) {
                graph.setParent(id, id.startsWith("a") ? "A" : "B");
            }
        }
        for (String pair : "a1:a2 a1:b2 x:b2 b1:a2 a2:a3 b2:b3 b2:y a2:y".split(" ")) {
            String[] ends = pair.split(":");
            graph.setEdge(ends[0], ends[1], "", new EdgeData());
        }
        Map<String, DagreNormalize.Borders> borders = DagreNormalize.addBorderSegments(graph);
        DagreOrder.run(graph, borders);

        DagreCompaction.positionX(graph, borders, 50);

        for (int rank = 0; rank <= 2; rank++) {
            int current = rank;
            List<NodeData> layer = graph.nodeIds().stream()
                    .filter(id -> graph.children(id).isEmpty())
                    .map(graph::nodeAttributes)
                    .filter(node -> node.rank == current)
                    .sorted(Comparator.comparingInt(node -> node.order))
                    .toList();
            for (int i = 1; i < layer.size(); i++) {
                NodeData left = layer.get(i - 1);
                NodeData right = layer.get(i);
                double least = (left.width + right.width) / 2
                        + (left.dummy == Dummy.NONE ? 25 : 10)
                        + (right.dummy == Dummy.NONE ? 25 : 10);
                assertTrue(right.x - left.x >= least - 1e-9, "rank " + rank + " position " + i);
            }
        }
    }

    /** Returns the ids of the dummies of docs-008, keyed by the names d10 to d25. */
    private static Map<String, String> names(List<DagreNormalize.Chain> chains) {
        Map<String, Integer> first = Map.of(
                "UI-API", 10, "UI-Cache", 12, "API-Auth", 14,
                "API-Orders", 16, "Orders-DB", 18, "UI-Auth", 21);
        Map<String, String> names = new LinkedHashMap<>();
        for (DagreNormalize.Chain chain : chains) {
            int number = first.get(chain.edge().v() + "-" + chain.edge().w());
            for (String id : chain.dummies()) {
                names.put("d" + number++, id);
            }
        }
        return names;
    }

    private static void assertX(
            DagreGraph<NodeData, EdgeData> graph, double expected, String... ids) {
        for (String id : ids) {
            assertEquals(expected, graph.nodeAttributes(id).x, 0.01, id);
        }
    }

    private static void assertSides(
            DagreGraph<NodeData, EdgeData> graph,
            DagreNormalize.Borders sides,
            double left,
            double right) {
        assertX(graph, left, sides.left().toArray(String[]::new));
        assertX(graph, right, sides.right().toArray(String[]::new));
    }

    private static void assertEnds(
            DagreGraph<NodeData, EdgeData> graph, String subgraph, double top, double bottom) {
        NodeData data = graph.nodeAttributes(subgraph);
        assertX(graph, top, data.borderTop.orElseThrow());
        assertX(graph, bottom, data.borderBottom.orElseThrow());
    }
}
