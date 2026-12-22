// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The first part of the dagre layout, in the order of {@code runLayout} in {@code dagre/layout.js}
 * of dagre-d3-es 7.0.14: from the input graph to ranked and ordered layers in which every edge
 * leads to the next layer.
 */
final class DagreLayering {

    /** The most dummy and border nodes that may be added for long edges and subgraph sides. */
    static final int MAX_DUMMY_NODES = 50_000;

    /**
     * What the positioning of the nodes needs besides the graph.
     *
     * @param ranksep the rank separation to use from now on, half of the given one
     * @param chains the long edges that were replaced by dummy nodes
     * @param borders the border nodes of each subgraph
     * @param layers the nodes of each rank in their order; a rank may be empty
     */
    record Layering(
            double ranksep,
            List<DagreNormalize.Chain> chains,
            Map<String, DagreNormalize.Borders> borders,
            List<List<String>> layers) {}

    private DagreLayering() {}

    /**
     * Changes the graph into its layered form and sets the rank and order of every node without
     * children. The graph must not have self edges or edges that end at a subgraph.
     *
     * @throws LimitException if long edges and subgraphs need more than {@link #MAX_DUMMY_NODES}
     *     nodes; none of them has been added then
     */
    static Layering run(DagreGraph<NodeData, EdgeData> graph, double ranksep) {
        double halved = DagreAcyclic.makeSpaceForEdgeLabels(graph, ranksep);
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
        Map<Edge, Integer> labelRanks = DagreNormalize.removeLabelProxies(graph, proxies);
        checkDummyCount(graph);
        List<DagreNormalize.Chain> chains = DagreNormalize.run(graph, labelRanks);
        DagreNormalize.parentDummyChains(graph, chains);
        Map<String, DagreNormalize.Borders> borders = DagreNormalize.addBorderSegments(graph);
        DagreOrder.run(graph, borders);
        return new Layering(halved, chains, borders, layers(graph));
    }

    /** Counts the nodes that the long edges and the sides of the subgraphs are going to need. */
    private static void checkDummyCount(DagreGraph<NodeData, EdgeData> graph) {
        long count = 0;
        for (Edge edge : graph.edges()) {
            long span = (long) graph.nodeAttributes(edge.w()).rank - graph.nodeAttributes(edge.v()).rank;
            count += Math.max(0, span - 1);
        }
        for (String id : graph.nodeIds()) {
            NodeData node = graph.nodeAttributes(id);
            if (node.borderTop.isPresent()) {
                count += 2 * ((long) node.maxRank - node.minRank + 1);
            }
        }
        if (count > MAX_DUMMY_NODES) {
            throw new LimitException(
                    "layout dummy nodes", MAX_DUMMY_NODES, (int) Math.min(count, Integer.MAX_VALUE));
        }
    }

    private static List<List<String>> layers(DagreGraph<NodeData, EdgeData> graph) {
        List<String> leaves = new ArrayList<>(graph.nodeIds());
        leaves.removeIf(id -> !graph.children(id).isEmpty());
        int count = 0;
        for (String id : leaves) {
            count = Math.max(count, graph.nodeAttributes(id).rank + 1);
        }
        List<List<String>> layers = new ArrayList<>(count);
        for (int rank = 0; rank < count; rank++) {
            layers.add(new ArrayList<>());
        }
        leaves.sort((a, b) -> Integer.compare(graph.nodeAttributes(a).order, graph.nodeAttributes(b).order));
        for (String id : leaves) {
            layers.get(graph.nodeAttributes(id).rank).add(id);
        }
        return layers.stream().map(List::copyOf).toList();
    }
}
