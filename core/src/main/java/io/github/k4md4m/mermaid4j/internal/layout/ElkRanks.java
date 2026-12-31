// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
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
 * <p>Tie rule. A node with as many incoming as outgoing edges can often sit on several ranks at the
 * same total length. It then goes to the rank that holds the fewest nodes, as in the balancing step
 * of Gansner et al. The following was observed in mermaid-cli with mermaid 12.4.1:
 *
 * <ul>
 *   <li>Each such node starts on its earliest rank and moves to a later one only if that rank holds
 *       strictly fewer nodes, the moving node counted where it is. In {@code A-->X-->Y-->B;
 *       A-->C-->B} node C ends up next to Y; with three more nodes next to Y it stays next to X.
 *   <li>The nodes are visited once, depth first along the edges in the order of their declaration,
 *       so of two such nodes the one reached first moves.
 *   <li>Unconnected parts are balanced from the one with the most nodes to the one with the fewest,
 *       parts of equal size in the order of their first nodes, and each part counts the nodes of the
 *       parts before it on every rank.
 *   <li>The label of an edge counts as a node of its rank. It is counted here only if the caller
 *       passes it as a node, not as a longer edge.
 * </ul>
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
        List<List<Integer>> parts = parts();
        // the sort is stable
        parts.sort(Comparator.comparingInt((List<Integer> part) -> part.size()).reversed());
        int[] counts = new int[1];
        for (List<Integer> part : parts) {
            boolean optimal = simplex(part);
            if (optimal) {
                moveUp(part);
            } else {
                longestPath(part);
            }
            for (int v : part) {
                if (ranks[v] >= counts.length) {
                    counts = Arrays.copyOf(counts, Math.max(ranks[v] + 1, 2 * counts.length));
                }
                counts[ranks[v]]++;
            }
            if (optimal) {
                balance(part, counts);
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

    /** Moves every node that may be balanced to its earliest rank. */
    private void moveUp(List<Integer> part) {
        // edges point to higher ranks, so predecessors are moved before their successors
        for (int v : part.stream().sorted(Comparator.comparingInt(v -> ranks[v])).toList()) {
            if (isFree(v)) {
                ranks[v] = earliest(v);
            }
        }
    }

    private void balance(List<Integer> part, int[] counts) {
        for (int v : part) {
            if (!isFree(v)) {
                continue;
            }
            int latest = Integer.MAX_VALUE;
            for (Edge edge : incident.get(v)) {
                if (edge.from() == v) {
                    latest = Math.min(latest, ranks[edge.to()] - edge.minlen());
                }
            }
            int best = ranks[v];
            for (int r = ranks[v] + 1; r <= latest; r++) {
                if (counts[r] < counts[best]) {
                    best = r;
                }
            }
            counts[ranks[v]]--;
            counts[best]++;
            ranks[v] = best;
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
