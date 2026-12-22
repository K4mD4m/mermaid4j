// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import io.github.k4md4m.mermaid4j.internal.model.Direction;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class DagreNormalizeTest {

    private final DagreGraph<NodeData, EdgeData> graph = DagreNestingTest.flowchart();

    @Test
    void putsTheLabelRankInTheMiddleOfTheEdge() {
        Map<Edge, Integer> labelRanks = rankFlowchart(graph);

        Map<String, Integer> ranks =
                Map.of("UI", 1, "Cache", 4, "API", 4, "Auth", 7, "Orders", 7, "DB", 11);
        ranks.forEach((id, rank) -> assertEquals(rank, graph.nodeAttributes(id).rank, id));
        assertEquals(List.of(4), List.copyOf(labelRanks.values()));
        Edge labelled = labelRanks.keySet().iterator().next();
        assertEquals("UI", labelled.v());
        assertEquals("Auth", labelled.w());
        assertTrue(graph.nodeIds().stream()
                .noneMatch(id -> graph.nodeAttributes(id).dummy == Dummy.EDGE_PROXY));
    }

    @Test
    void splitsEdgesIntoOneDummyPerRank() {
        List<DagreNormalize.Chain> chains = DagreNormalize.run(graph, rankFlowchart(graph));

        DagreNormalize.parentDummyChains(graph, chains);

        Map<String, String> expected = Map.of(
                "UI-API", "2:Client 3:Client",
                "UI-Cache", "2:Client 3:Client",
                "API-Auth", "5:Services 6:Services",
                "API-Orders", "5:Services 6:Services",
                "Orders-DB", "8:Services 9:none 10:Storage",
                "UI-Auth", "2:Client 3:Client 4:Client 5:Client 6:Services");
        assertEquals(expected, describe(chains));
        assertEquals(31, graph.nodeIds().size());
        assertEquals(22, graph.edges().size());
        assertEveryEdgeSpansOneRank();
    }

    @Test
    void givesTheLabelDummyTheSizeOfTheLabel() {
        List<DagreNormalize.Chain> chains = DagreNormalize.run(graph, rankFlowchart(graph));

        List<NodeData> labels = graph.nodeIds().stream()
                .map(graph::nodeAttributes)
                .filter(node -> node.dummy == Dummy.EDGE_LABEL)
                .toList();

        assertEquals(1, labels.size());
        assertEquals(4, labels.get(0).rank);
        assertEquals(39.140625, labels.get(0).width);
        assertEquals(24, labels.get(0).height);
        for (DagreNormalize.Chain chain : chains) {
            Edge first = graph.inEdges(chain.dummies().get(0)).get(0);
            assertEquals(chain.edge().name(), first.name());
            assertEquals(chain.data().weight, graph.edgeAttributes(first).weight);
        }
    }

    @Test
    void addsBorderNodesInEveryRankOfASubgraph() {
        List<DagreNormalize.Chain> chains = DagreNormalize.run(graph, rankFlowchart(graph));
        DagreNormalize.parentDummyChains(graph, chains);

        Map<String, DagreNormalize.Borders> borders = DagreNormalize.addBorderSegments(graph);

        assertEquals(3, borders.size());
        assertBorders(borders, "Client", 0, 6);
        assertBorders(borders, "Services", 3, 6);
        assertBorders(borders, "Storage", 10, 3);
        assertEquals(61, graph.nodeIds().size());
        assertEquals(46, graph.edges().size());
        assertEveryEdgeSpansOneRank();
    }

    @Test
    void undoRestoresEdgesWithAPointPerDummy() {
        Map<Edge, Integer> labelRanks = rankFlowchart(graph);
        Map<Edge, EdgeData> original = new LinkedHashMap<>();
        graph.edges().forEach(edge -> original.put(edge, graph.edgeAttributes(edge)));
        List<DagreNormalize.Chain> chains = DagreNormalize.run(graph, labelRanks);
        Map<Edge, List<Point>> centers = placeDummies(chains);
        NodeData label = labelDummy();
        Point labelCenter = new Point(label.x, label.y);

        DagreNormalize.undo(graph, chains);

        assertEquals(original.keySet(), Set.copyOf(graph.edges()));
        original.forEach((edge, data) -> {
            assertSame(data, graph.edgeAttributes(edge));
            assertEquals(centers.get(edge), data.points);
        });
        Map<String, Integer> counts = original.entrySet().stream().collect(Collectors.toMap(
                entry -> entry.getKey().v() + "-" + entry.getKey().w(),
                entry -> entry.getValue().points.size()));
        assertEquals(
                Map.of("UI-API", 2, "UI-Cache", 2, "API-Auth", 2, "API-Orders", 2,
                        "Orders-DB", 3, "UI-Auth", 5),
                counts);
        assertEquals(Optional.of(labelCenter), tokenEdge().labelPosition);
        assertTrue(graph.nodeIds().stream()
                .map(id -> graph.nodeAttributes(id).dummy)
                .noneMatch(dummy -> dummy == Dummy.EDGE || dummy == Dummy.EDGE_LABEL));
    }

    @Test
    void undoKeepsTheLabelSizeOfAHorizontalLayout() {
        List<DagreNormalize.Chain> chains = DagreNormalize.run(graph, rankFlowchart(graph));
        DagreCoordinates.adjust(graph, Direction.LR);

        DagreNormalize.undo(graph, chains);
        DagreCoordinates.undo(graph, Direction.LR);

        assertEquals(39.140625, tokenEdge().labelWidth);
        assertEquals(24, tokenEdge().labelHeight);
    }

    @Test
    void parentsDummiesOnTheWayThroughNestedSubgraphs() {
        DagreGraph<NodeData, EdgeData> nested = new DagreGraph<>();
        subgraph(nested, "outer", 0, 10);
        subgraph(nested, "left", 1, 4);
        subgraph(nested, "deep", 2, 3);
        subgraph(nested, "right", 6, 9);
        node(nested, "a", 2);
        node(nested, "b", 8);
        nested.setParent("left", "outer");
        nested.setParent("deep", "left");
        nested.setParent("right", "outer");
        nested.setParent("a", "deep");
        nested.setParent("b", "right");
        nested.setEdge("a", "b", "", new EdgeData());

        List<DagreNormalize.Chain> chains = DagreNormalize.run(nested, Map.of());
        DagreNormalize.parentDummyChains(nested, chains);

        List<String> parents = chains.get(0).dummies().stream()
                .map(id -> nested.parent(id).orElse("none"))
                .toList();
        assertEquals(List.of("deep", "left", "outer", "right", "right"), parents);
    }

    @Test
    void leavesAnEdgeToTheNextRankAlone() {
        DagreGraph<NodeData, EdgeData> small = new DagreGraph<>();
        node(small, "a", 0);
        node(small, "b", 1);
        EdgeData data = new EdgeData();
        small.setEdge("a", "b", "", data);

        assertEquals(List.of(), DagreNormalize.run(small, Map.of()));

        assertSame(data, small.edgeAttributes(new Edge("a", "b", "")));
        assertEquals(2, small.nodeIds().size());
    }

    @Test
    void addsBordersToInnerSubgraphsBeforeOuterOnes() {
        DagreGraph<NodeData, EdgeData> nested = new DagreGraph<>();
        List.of("outer", "first", "second").forEach(id -> subgraph(nested, id, 0, 0));
        nested.setParent("first", "outer");
        nested.setParent("second", "outer");

        Map<String, DagreNormalize.Borders> borders = DagreNormalize.addBorderSegments(nested);

        assertEquals(List.of("first", "second", "outer"), List.copyOf(borders.keySet()));
    }

    @Test
    void handlesManyNestedSubgraphs() {
        DagreGraph<NodeData, EdgeData> nested = new DagreGraph<>();
        List<String> innermostFirst = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            subgraph(nested, "s" + i, 0, 1);
            if (i > 0) {
                nested.setParent("s" + i, "s" + (i - 1));
            }
            innermostFirst.add(0, "s" + i);
        }

        Map<String, DagreNormalize.Borders> borders = DagreNormalize.addBorderSegments(nested);

        assertEquals(innermostFirst, List.copyOf(borders.keySet()));
        assertEquals(1000, nested.nodeIds().size());
    }

    /** Ranks the flowchart as the layout does and returns the ranks of its labels. */
    static Map<Edge, Integer> rankFlowchart(DagreGraph<NodeData, EdgeData> graph) {
        DagreAcyclic.makeSpaceForEdgeLabels(graph, 50);
        DagreAcyclic.run(graph);
        DagreNesting.Nesting nesting = DagreNesting.run(graph);
        DagreNetworkSimplex.rank(
                        graph,
                        edge -> graph.edgeAttributes(edge).minlen,
                        edge -> graph.edgeAttributes(edge).weight)
                .forEach((id, rank) -> graph.nodeAttributes(id).rank = rank);
        Map<String, Edge> proxies = DagreNormalize.injectLabelProxies(graph);
        DagreNesting.removeEmptyRanks(graph, nesting);
        DagreNesting.cleanup(graph, nesting);
        DagreNesting.normalizeRanks(graph);
        DagreNesting.assignRankMinMax(graph);
        return DagreNormalize.removeLabelProxies(graph, proxies);
    }

    /** Returns the rank and parent of the dummies of each chain, by the ends of its edge. */
    private Map<String, String> describe(List<DagreNormalize.Chain> chains) {
        return chains.stream().collect(Collectors.toMap(
                chain -> chain.edge().v() + "-" + chain.edge().w(),
                chain -> chain.dummies().stream()
                        .map(id -> graph.nodeAttributes(id).rank
                                + ":" + graph.parent(id).orElse("none"))
                        .collect(Collectors.joining(" "))));
    }

    /** Gives every dummy its own coordinates and returns them in chain order. */
    private Map<Edge, List<Point>> placeDummies(List<DagreNormalize.Chain> chains) {
        Map<Edge, List<Point>> centers = new LinkedHashMap<>();
        int next = 0;
        for (DagreNormalize.Chain chain : chains) {
            List<Point> points = new ArrayList<>();
            for (String id : chain.dummies()) {
                NodeData dummy = graph.nodeAttributes(id);
                dummy.x = ++next;
                dummy.y = 10 * next;
                points.add(new Point(dummy.x, dummy.y));
            }
            centers.put(chain.edge(), points);
        }
        return centers;
    }

    private NodeData labelDummy() {
        return graph.nodeIds().stream()
                .map(graph::nodeAttributes)
                .filter(node -> node.dummy == Dummy.EDGE_LABEL)
                .findFirst()
                .orElseThrow();
    }

    private EdgeData tokenEdge() {
        return graph.edges().stream()
                .filter(edge -> edge.v().equals("UI") && edge.w().equals("Auth"))
                .map(graph::edgeAttributes)
                .findFirst()
                .orElseThrow();
    }

    private void assertEveryEdgeSpansOneRank() {
        for (Edge edge : graph.edges()) {
            int tail = graph.nodeAttributes(edge.v()).rank;
            assertEquals(tail + 1, graph.nodeAttributes(edge.w()).rank, edge.toString());
        }
    }

    private void assertBorders(
            Map<String, DagreNormalize.Borders> borders, String id, int minRank, int ranks) {
        for (List<String> side : List.of(borders.get(id).left(), borders.get(id).right())) {
            assertEquals(ranks, side.size(), id);
            for (int i = 0; i < ranks; i++) {
                NodeData border = graph.nodeAttributes(side.get(i));
                assertEquals(Dummy.BORDER, border.dummy);
                assertEquals(minRank + i, border.rank);
                assertEquals(Optional.of(id), graph.parent(side.get(i)));
            }
        }
    }

    private static void node(DagreGraph<NodeData, EdgeData> graph, String id, int rank) {
        NodeData data = new NodeData();
        data.rank = rank;
        graph.setNode(id, data);
    }

    private static void subgraph(
            DagreGraph<NodeData, EdgeData> graph, String id, int minRank, int maxRank) {
        NodeData data = new NodeData();
        data.borderTop = Optional.of(id + "-top");
        data.minRank = minRank;
        data.maxRank = maxRank;
        graph.setNode(id, data);
    }
}
