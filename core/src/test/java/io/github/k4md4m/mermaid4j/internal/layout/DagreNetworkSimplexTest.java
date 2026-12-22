// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DagreNetworkSimplexTest {

    private record Spec(int minlen, int weight) {}

    @Test
    void ranksDiamondWithSidePathOptimally() {
        assertOptimal(graph("a b 1 1", "b d 1 1", "a c 1 1", "c d 2 1", "a d 1 1", "e d 1 1"));
    }

    @Test
    void movesNodeAwayFromItsLongestPathRank() {
        // Longest path puts x next to d, although the heavy edge a-x should be the short one.
        DagreGraph<String, Spec> graph =
                graph("a b 1 1", "b c 1 1", "c d 1 1", "a x 1 5", "x d 1 1");

        assertOptimal(graph);
        Map<String, Integer> ranks = rank(graph);
        assertEquals(1, ranks.get("x") - ranks.get("a"));
    }

    @Test
    void mergesParallelEdges() {
        // Only the sum of the two a-x weights outweighs x-d.
        assertOptimal(
                graph("a b 1 1", "b c 1 1", "c d 1 1", "a x 1 2", "x d 1 3", "a x 2 2"));
    }

    @Test
    void ignoresNodesWithChildren() {
        DagreGraph<String, Spec> graph = graph("a b 2 1");
        graph.setNode("cluster", "cluster");
        graph.setParent("a", "cluster");

        Map<String, Integer> ranks = rank(graph);

        assertEquals(List.of("a", "b"), List.copyOf(ranks.keySet()));
        assertEquals(2, ranks.get("b") - ranks.get("a"));
    }

    @Test
    void ranksLongChainWithoutStackOverflow() {
        DagreGraph<String, Spec> graph = new DagreGraph<>();
        for (int i = 0; i < 2000; i++) {
            graph.setNode("n" + i, "");
            if (i > 0) {
                graph.setEdge("n" + (i - 1), "n" + i, "", new Spec(1, 1));
            }
        }

        Map<String, Integer> ranks = rank(graph);

        assertEquals(1999, ranks.get("n1999") - ranks.get("n0"));
    }

    @Test
    void rejectsCycleAndDisconnectedGraph() {
        assertThrows(IllegalArgumentException.class, () -> rank(graph("a b 1 1", "b a 1 1")));
        assertThrows(IllegalArgumentException.class, () -> rank(graph("a b 1 1", "c d 1 1")));
    }

    /** Builds a graph from edges written as "tail head minlen weight". */
    private static DagreGraph<String, Spec> graph(String... edges) {
        DagreGraph<String, Spec> graph = new DagreGraph<>();
        for (String edge : edges) {
            String[] parts = edge.split(" ");
            graph.setNode(parts[0], "");
            graph.setNode(parts[1], "");
            Spec spec = new Spec(Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            graph.setEdge(parts[0], parts[1], "e" + graph.edges().size(), spec);
        }
        return graph;
    }

    private static Map<String, Integer> rank(DagreGraph<String, Spec> graph) {
        return DagreNetworkSimplex.rank(
                graph,
                edge -> graph.edgeAttributes(edge).minlen(),
                edge -> graph.edgeAttributes(edge).weight());
    }

    private static void assertOptimal(DagreGraph<String, Spec> graph) {
        Map<String, Integer> ranks = rank(graph);
        for (Edge edge : graph.edges()) {
            int length = ranks.get(edge.w()) - ranks.get(edge.v());
            assertTrue(length >= graph.edgeAttributes(edge).minlen(), edge.toString());
        }
        List<String> ids = graph.nodeIds();
        int maxRank = graph.edges().stream().mapToInt(e -> graph.edgeAttributes(e).minlen()).sum();
        assertEquals(cheapest(graph, ids, new int[ids.size()], 0, maxRank), cost(graph, ids, ranks));
    }

    private static int cost(
            DagreGraph<String, Spec> graph, List<String> ids, Map<String, Integer> ranks) {
        return cost(graph, ids, ids.stream().mapToInt(ranks::get).toArray());
    }

    /** The sum of weight * length, or the largest int if an edge is too short. */
    private static int cost(DagreGraph<String, Spec> graph, List<String> ids, int[] ranks) {
        int cost = 0;
        for (Edge edge : graph.edges()) {
            int length = ranks[ids.indexOf(edge.w())] - ranks[ids.indexOf(edge.v())];
            if (length < graph.edgeAttributes(edge).minlen()) {
                return Integer.MAX_VALUE;
            }
            cost += graph.edgeAttributes(edge).weight() * length;
        }
        return cost;
    }

    /** Tries every assignment of the ranks 0 to maxRank to the nodes from the given index on. */
    private static int cheapest(
            DagreGraph<String, Spec> graph, List<String> ids, int[] ranks, int node, int maxRank) {
        if (node == ranks.length) {
            return cost(graph, ids, ranks);
        }
        int best = Integer.MAX_VALUE;
        for (int rank = 0; rank <= maxRank; rank++) {
            ranks[node] = rank;
            best = Math.min(best, cheapest(graph, ids, ranks, node + 1, maxRank));
        }
        return best;
    }
}
