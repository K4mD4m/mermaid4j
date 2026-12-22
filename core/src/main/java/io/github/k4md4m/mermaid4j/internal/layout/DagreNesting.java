// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Optional;
import java.util.TreeSet;

/**
 * The handling of subgraphs while the dagre layout ranks a graph, following
 * {@code dagre/nesting-graph.js} and the rank functions of {@code dagre/util.js} of dagre-d3-es
 * 7.0.14 (the idea is from Sander, "Layout of Compound Directed Graphs").
 *
 * <p>The steps are, in this order: {@link #run}, ranking, {@link #removeEmptyRanks},
 * {@link #cleanup}, {@link #normalizeRanks} and {@link #assignRankMinMax}. A subgraph is a node
 * with children; it has no rank of its own.
 */
final class DagreNesting {

    /**
     * What {@link #run} added to the graph.
     *
     * @param root the node that connects the graph
     * @param nodeRankFactor what every minlen was multiplied by, so that the ranks between two
     *     multiples of it are only needed by subgraph borders
     */
    record Nesting(String root, int nodeRankFactor) {}

    /** A subgraph whose children are being visited. */
    private record Open(String id, Iterator<String> children) {}

    private DagreNesting() {}

    /**
     * Adds a top and a bottom border node to every subgraph, edges that keep its content between
     * the two, and a root node that connects everything. The graph must be acyclic.
     */
    static Nesting run(DagreGraph<NodeData, EdgeData> graph) {
        List<String> top = graph.roots();
        Map<String, Integer> depths = depths(graph, top);
        int height = depths.values().stream().mapToInt(Integer::intValue).max().orElse(1) - 1;
        int factor = 2 * height + 1;
        int weight = 1;
        for (Edge edge : graph.edges()) {
            EdgeData data = graph.edgeAttributes(edge);
            data.minlen *= factor;
            weight += data.weight;
        }
        String root = addDummy(graph, "_root", Dummy.ROOT);
        // An explicit stack, as subgraphs may be nested as deeply as there are nodes.
        Deque<Open> path = new ArrayDeque<>();
        for (String first : top) {
            String next = first;
            while (next != null) {
                List<String> children = graph.children(next);
                if (children.isEmpty()) {
                    addEdge(graph, root, next, 0, factor, false);
                    nest(graph, path.peek(), next, weight, height, depths);
                } else {
                    addBorders(graph, next);
                    path.push(new Open(next, children.iterator()));
                }
                next = null;
                while (next == null && !path.isEmpty()) {
                    Open open = path.peek();
                    if (open.children().hasNext()) {
                        next = open.children().next();
                    } else {
                        path.pop();
                        String id = open.id();
                        if (graph.parent(id).isEmpty()) {
                            String border = graph.nodeAttributes(id).borderTop.orElseThrow();
                            addEdge(graph, root, border, 0, height + depths.get(id), false);
                        }
                        nest(graph, path.peek(), id, weight, height, depths);
                    }
                }
            }
        }
        return new Nesting(root, factor);
    }

    /** Removes the root node and the nesting edges; the border nodes stay. */
    static void cleanup(DagreGraph<NodeData, EdgeData> graph, Nesting nesting) {
        graph.removeNode(nesting.root());
        for (Edge edge : graph.edges()) {
            if (graph.edgeAttributes(edge).nesting) {
                graph.removeEdge(edge);
            }
        }
    }

    /**
     * Closes the gaps between ranks without nodes, except for the ranks that are a multiple of the
     * node rank factor, counted from the first rank.
     */
    static void removeEmptyRanks(DagreGraph<NodeData, EdgeData> graph, Nesting nesting) {
        NavigableSet<Integer> used = new TreeSet<>();
        List<NodeData> ranked = ranked(graph);
        ranked.forEach(node -> used.add(node.rank));
        int factor = nesting.nodeRankFactor();
        Map<Integer, Integer> moved = new HashMap<>();
        int previous = -1;
        int removed = 0;
        for (int rank : used) {
            int offset = rank - used.first();
            int multiples = Math.floorDiv(offset - 1, factor) - Math.floorDiv(previous, factor);
            removed += offset - 1 - previous - multiples;
            moved.put(rank, rank - removed);
            previous = offset;
        }
        ranked.forEach(node -> node.rank = moved.get(node.rank));
    }

    /** Shifts all ranks so that the first one is 0. */
    static void normalizeRanks(DagreGraph<NodeData, EdgeData> graph) {
        List<NodeData> ranked = ranked(graph);
        int min = ranked.stream().mapToInt(node -> node.rank).min().orElse(0);
        ranked.forEach(node -> node.rank -= min);
    }

    /**
     * Sets the first and last rank of every subgraph from its border nodes.
     *
     * @return the last rank of all subgraphs, or 0 without subgraphs
     */
    static int assignRankMinMax(DagreGraph<NodeData, EdgeData> graph) {
        int max = 0;
        for (String id : graph.nodeIds()) {
            NodeData node = graph.nodeAttributes(id);
            if (node.borderTop.isPresent()) {
                node.minRank = graph.nodeAttributes(node.borderTop.get()).rank;
                node.maxRank = graph.nodeAttributes(node.borderBottom.orElseThrow()).rank;
                max = Math.max(max, node.maxRank);
            }
        }
        return max;
    }

    /** Returns the depth of every node, 1 for a node without a parent. */
    private static Map<String, Integer> depths(
            DagreGraph<NodeData, EdgeData> graph, List<String> top) {
        Map<String, Integer> depths = new HashMap<>();
        Deque<String> pending = new ArrayDeque<>(top);
        top.forEach(id -> depths.put(id, 1));
        while (!pending.isEmpty()) {
            String id = pending.pop();
            for (String child : graph.children(id)) {
                depths.put(child, depths.get(id) + 1);
                pending.push(child);
            }
        }
        return depths;
    }

    private static void addBorders(DagreGraph<NodeData, EdgeData> graph, String subgraph) {
        String top = addDummy(graph, "_bt", Dummy.BORDER);
        String bottom = addDummy(graph, "_bb", Dummy.BORDER);
        graph.setParent(top, subgraph);
        graph.setParent(bottom, subgraph);
        NodeData data = graph.nodeAttributes(subgraph);
        data.borderTop = Optional.of(top);
        data.borderBottom = Optional.of(bottom);
    }

    /** Puts a child, or its borders if it is a subgraph, between the borders of its parent. */
    private static void nest(
            DagreGraph<NodeData, EdgeData> graph,
            Open parent,
            String child,
            int weight,
            int height,
            Map<String, Integer> depths) {
        if (parent == null) {
            return;
        }
        NodeData outer = graph.nodeAttributes(parent.id());
        NodeData inner = graph.nodeAttributes(child);
        boolean subgraph = inner.borderTop.isPresent();
        int borderWeight = subgraph ? weight : 2 * weight;
        int minlen = subgraph ? 1 : height - depths.get(parent.id()) + 1;
        String first = inner.borderTop.orElse(child);
        String last = inner.borderBottom.orElse(child);
        addEdge(graph, outer.borderTop.orElseThrow(), first, borderWeight, minlen, true);
        addEdge(graph, last, outer.borderBottom.orElseThrow(), borderWeight, minlen, true);
    }

    /** Adds a node of size zero that the layout needs and returns its new id. */
    static String addDummy(DagreGraph<NodeData, EdgeData> graph, String prefix, Dummy dummy) {
        String id = graph.newId(prefix);
        NodeData data = new NodeData();
        data.dummy = dummy;
        graph.setNode(id, data);
        return id;
    }

    private static void addEdge(
            DagreGraph<NodeData, EdgeData> graph,
            String v,
            String w,
            int weight,
            int minlen,
            boolean nesting) {
        EdgeData data = new EdgeData();
        data.weight = weight;
        data.minlen = minlen;
        data.nesting = nesting;
        graph.setEdge(v, w, "", data);
    }

    /** Returns the nodes that have a rank: all but the subgraphs. */
    private static List<NodeData> ranked(DagreGraph<NodeData, EdgeData> graph) {
        return graph.nodeIds().stream()
                .filter(id -> graph.children(id).isEmpty())
                .map(graph::nodeAttributes)
                .toList();
    }
}
