// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The ranks of the nodes in Mermaid's default ELK layout: the total length of the edges is minimal
 * (network simplex), so a node with slack sits next to its neighbors instead of as far up as
 * possible.
 *
 * <p>A node with as many incoming as outgoing edges can often sit on several ranks at the same total
 * length. It currently takes the earliest of them. Mermaid instead balances such nodes onto less
 * crowded ranks, which is not done yet, so their ranks can differ from Mermaid's.
 */
final class ElkRanks {

    /** An edge between two node numbers; a minimal length below 1 counts as 1. */
    record Edge(int from, int to, int minlen) {}

    private final List<List<Edge>> incident = new ArrayList<>();
    private final int[] ranks;

    private ElkRanks(int nodeCount, List<Edge> edges) {
        ranks = new int[nodeCount];
        for (int v = 0; v < nodeCount; v++) {
            incident.add(new ArrayList<>());
        }
        for (Edge edge : edges) {
            Edge e = new Edge(edge.from(), edge.to(), Math.max(1, edge.minlen()));
            incident.get(e.from()).add(e);
            incident.get(e.to()).add(e);
        }
    }

    /**
     * Ranks the nodes 0 to {@code nodeCount - 1} of an acyclic graph. Every connected part starts at
     * rank 0. A part too large for the network simplex gets longest path ranks instead.
     *
     * @return the rank of each node
     * @throws IllegalArgumentException if the edges have a cycle
     */
    static int[] rank(int nodeCount, List<Edge> edges) {
        ElkRanks result = new ElkRanks(nodeCount, edges);
        result.run();
        return result.ranks;
    }

    private void run() {
        for (List<Integer> part : parts()) {
            if (simplex(part)) {
                moveUp(part);
            } else {
                longestPath(part);
            }
        }
    }

    /** The connected parts, each with its nodes in depth first order. */
    private List<List<Integer>> parts() {
        List<List<Integer>> parts = new ArrayList<>();
        boolean[] seen = new boolean[ranks.length];
        Deque<Map.Entry<Integer, Iterator<Edge>>> stack = new ArrayDeque<>();
        for (int root = 0; root < ranks.length; root++) {
            if (seen[root]) {
                continue;
            }
            seen[root] = true;
            List<Integer> part = new ArrayList<>(List.of(root));
            stack.push(Map.entry(root, incident.get(root).iterator()));
            while (!stack.isEmpty()) {
                int v = stack.peek().getKey();
                Iterator<Edge> edges = stack.peek().getValue();
                if (!edges.hasNext()) {
                    stack.pop();
                    continue;
                }
                Edge edge = edges.next();
                int w = edge.from() == v ? edge.to() : edge.from();
                if (!seen[w]) {
                    seen[w] = true;
                    part.add(w);
                    stack.push(Map.entry(w, incident.get(w).iterator()));
                }
            }
            parts.add(part);
        }
        return parts;
    }

    /** Sets optimal ranks starting at 0, or returns false if they take too much work. */
    private boolean simplex(List<Integer> part) {
        // ids that are not array indices keep their insertion order in the graph
        DagreGraph<Boolean, Integer> graph = new DagreGraph<>();
        part.forEach(v -> graph.setNode("n" + v, true));
        int name = 0;
        for (int v : part) {
            for (Edge edge : incident.get(v)) {
                if (edge.from() == v) {
                    graph.setEdge("n" + v, "n" + edge.to(), "e" + name++, edge.minlen());
                }
            }
        }
        Map<String, Integer> found;
        try {
            found = DagreNetworkSimplex.rank(graph, graph::edgeAttributes, edge -> 1);
        } catch (LimitException e) {
            return false;
        }
        int first = found.values().stream().mapToInt(Integer::intValue).min().orElse(0);
        part.forEach(v -> ranks[v] = found.get("n" + v) - first);
        return true;
    }

    /** Moves every node that can move alone at no cost to its earliest rank. */
    private void moveUp(List<Integer> part) {
        // edges point to higher ranks, so predecessors are moved before their successors
        for (int v : part.stream().sorted(Comparator.comparingInt(v -> ranks[v])).toList()) {
            if (isFree(v)) {
                ranks[v] = earliest(v);
            }
        }
    }

    /** Whether moving the node alone keeps the total length: as many edges in as out, not none. */
    private boolean isFree(int v) {
        int in = 0;
        for (Edge edge : incident.get(v)) {
            in += edge.to() == v ? 1 : -1;
        }
        return in == 0 && !incident.get(v).isEmpty();
    }

    /** The first rank the predecessors of the node allow. */
    private int earliest(int v) {
        int rank = 0;
        for (Edge edge : incident.get(v)) {
            if (edge.to() == v) {
                rank = Math.max(rank, ranks[edge.from()] + edge.minlen());
            }
        }
        return rank;
    }

    /** Puts every node on its earliest rank; the part is known to be acyclic. */
    private void longestPath(List<Integer> part) {
        int[] waiting = new int[ranks.length];
        Deque<Integer> ready = new ArrayDeque<>();
        for (int v : part) {
            for (Edge edge : incident.get(v)) {
                waiting[v] += edge.to() == v ? 1 : 0;
            }
            if (waiting[v] == 0) {
                ready.add(v);
            }
        }
        while (!ready.isEmpty()) {
            int v = ready.remove();
            ranks[v] = earliest(v);
            for (Edge edge : incident.get(v)) {
                if (edge.from() == v && --waiting[edge.to()] == 0) {
                    ready.add(edge.to());
                }
            }
        }
    }
}
