// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DagreOrderTest {

    private final DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();

    @Test
    void countsWeightedCrossings() {
        List.of("a", "b", "c").forEach(id -> node(id, 0));
        List.of("x", "y").forEach(id -> node(id, 1));
        edge("a", "y", "first", 2);
        edge("a", "y", "second", 3);
        edge("b", "x", "", 5);
        edge("c", "y", "", 7);

        long crossings = DagreOrder.crossings(
                graph, List.of(List.of("a", "b", "c"), List.of("x", "y")));

        assertEquals(2 * 5 + 3 * 5, crossings);
    }

    @Test
    void keepsSubgraphNodesBetweenTheirBorders() {
        subgraph("A", 0, 2);
        subgraph("B", 0, 2);
        subgraph("C", 1, 2);
        graph.setParent("C", "A");
        Map.of("a1", 0, "b1", 0, "a2", 1, "b2", 1, "c1", 1, "c2", 2, "a3", 2, "b3", 2)
                .forEach(this::node);
        List.of("a1", "a2", "a3").forEach(id -> graph.setParent(id, "A"));
        List.of("b1", "b2", "b3").forEach(id -> graph.setParent(id, "B"));
        List.of("c1", "c2").forEach(id -> graph.setParent(id, "C"));
        for (String pair : "a1:b2 b1:a2 a1:c1 b1:b2 a2:b3 b2:c2 c1:a3 b2:a3".split(" ")) {
            String[] ends = pair.split(":");
            edge(ends[0], ends[1], "", 1);
        }
        Map<String, DagreNormalize.Borders> borders = DagreNormalize.addBorderSegments(graph);

        DagreOrder.run(graph, borders);

        for (int rank = 0; rank <= 2; rank++) {
            List<String> layer = layer(graph, rank);
            for (String id : borders.keySet()) {
                int side = rank - graph.nodeAttributes(id).minRank;
                if (side < 0) {
                    continue;
                }
                int left = layer.indexOf(borders.get(id).left().get(side));
                int right = layer.indexOf(borders.get(id).right().get(side));
                for (int i = 0; i < layer.size(); i++) {
                    assertEquals(i >= left && i <= right, isWithin(layer.get(i), id),
                            id + " in rank " + rank + ": " + layer);
                }
            }
        }
    }

    @Test
    void keepsEveryNodeWhenConstraintsFormACycle() {
        List.of("a", "b", "c").forEach(id -> subgraph(id, 1, 3));
        // The top rank is not sorted on the way down, so the subgraphs start below it.
        node("top", 0);
        node("x", 1);
        node("y", 1);
        node("u", 2);
        node("v", 2);
        List.of("y", "u").forEach(id -> graph.setParent(id, "a"));
        graph.setParent("v", "c");
        edge("x", "u", "", 1);
        edge("y", "v", "", 3);
        Map<String, DagreNormalize.Borders> borders = DagreNormalize.addBorderSegments(graph);

        DagreOrder.run(graph, borders);

        for (int rank = 0; rank <= 3; rank++) {
            List<Integer> orders = layer(graph, rank).stream()
                    .map(id -> graph.nodeAttributes(id).order)
                    .toList();
            assertEquals(IntStream.range(0, orders.size()).boxed().toList(), orders);
        }
    }

    @Test
    void ordersTheLayersOfDocs008() {
        DagreGraph<NodeData, EdgeData> flowchart = DagreNestingTest.flowchart();
        List<DagreNormalize.Chain> chains = DagreNormalize.run(
                flowchart, DagreNormalizeTest.rankFlowchart(flowchart));
        DagreNormalize.parentDummyChains(flowchart, chains);
        Map<String, DagreNormalize.Borders> borders =
                DagreNormalize.addBorderSegments(flowchart);

        DagreOrder.run(flowchart, borders);

        Map<String, String> names = new HashMap<>();
        for (DagreNormalize.Chain chain : chains) {
            String name = chain.edge().v() + "-" + chain.edge().w();
            chain.dummies().forEach(id -> names.put(
                    id,
                    flowchart.nodeAttributes(id).dummy == Dummy.EDGE_LABEL ? "token" : name));
        }
        borders.values().forEach(sides -> {
            sides.left().forEach(id -> names.put(id, "bl"));
            sides.right().forEach(id -> names.put(id, "br"));
        });
        Map<Integer, String> expected = Map.of(
                1, "bl UI br",
                2, "bl UI-Cache UI-Auth UI-API br",
                4, "bl Cache token br bl API br",
                6, "bl UI-Auth API-Auth API-Orders br",
                7, "bl Auth Orders br");
        List<List<String>> layers = new ArrayList<>();
        for (int rank = 0; rank <= 12; rank++) {
            layers.add(layer(flowchart, rank));
        }
        expected.forEach((rank, order) -> assertEquals(
                order,
                String.join(" ", layers.get(rank).stream()
                        .map(id -> names.getOrDefault(id, id))
                        .toList()),
                "rank " + rank));
        assertEquals(3, DagreOrder.crossings(flowchart, layers));
    }

    @Test
    void ordersALongChain() {
        int length = 10_000;
        for (int i = 0; i < length; i++) {
            node("n" + i, i);
            if (i > 0) {
                edge("n" + (i - 1), "n" + i, "", 1);
            }
        }

        DagreOrder.run(graph, Map.of());

        graph.nodeIds().forEach(id -> assertEquals(0, graph.nodeAttributes(id).order, id));
    }

    @Test
    void startsFromTheKeyOrderOfNumericIds() {
        List.of("b", "10", "2").forEach(id -> node(id, 0));

        DagreOrder.run(graph, Map.of());

        assertEquals(List.of("2", "10", "b"), layer(graph, 0));
    }

    @Test
    void leavesAnEmptyGraphAlone() {
        DagreOrder.run(graph, Map.of());

        assertEquals(List.of(), graph.nodeIds());
    }

    private void node(String id, int rank) {
        NodeData data = new NodeData();
        data.rank = rank;
        graph.setNode(id, data);
    }

    private void subgraph(String id, int minRank, int maxRank) {
        NodeData data = new NodeData();
        data.borderTop = Optional.of(id + "-top");
        data.minRank = minRank;
        data.maxRank = maxRank;
        graph.setNode(id, data);
    }

    private void edge(String v, String w, String name, int weight) {
        EdgeData data = new EdgeData();
        data.weight = weight;
        graph.setEdge(v, w, name, data);
    }

    private boolean isWithin(String id, String subgraph) {
        Optional<String> parent = graph.parent(id);
        while (parent.isPresent() && !parent.get().equals(subgraph)) {
            parent = graph.parent(parent.get());
        }
        return parent.isPresent();
    }

    /** Returns the nodes of a rank that are not subgraphs, in their order. */
    private static List<String> layer(DagreGraph<NodeData, EdgeData> graph, int rank) {
        return graph.nodeIds().stream()
                .filter(id -> graph.nodeAttributes(id).borderTop.isEmpty())
                .filter(id -> graph.nodeAttributes(id).rank == rank)
                .sorted(Comparator.comparingInt(id -> graph.nodeAttributes(id).order))
                .toList();
    }
}
