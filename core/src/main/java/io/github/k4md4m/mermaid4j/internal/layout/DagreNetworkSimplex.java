// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * The network simplex ranking of the dagre layout (Gansner et al., "A Technique for Drawing Directed
 * Graphs"), following {@code dagre/rank/} of dagre-d3-es 7.0.14, including the way it breaks ties.
 */
final class DagreNetworkSimplex {

    /**
     * The most work spent on improving the ranking, counted as the number of exchanged tree edges
     * times the number of nodes and edges, as each exchange visits them all.
     */
    static final int MAX_WORK = 5_000_000;

    /** An edge of the simplified graph: all parallel edges between two nodes. */
    private record Merged(int weight, int minlen) {}

    private final DagreGraph<Boolean, Merged> graph = new DagreGraph<>();
    // The spanning tree of tight edges. Each edge runs from the smaller id to the larger one, as in
    // an undirected graphlib graph, which fixes the order of the neighbors of a node.
    private final DagreGraph<Boolean, Boolean> tree = new DagreGraph<>();
    private final Map<String, Integer> ranks = new HashMap<>();

    // The tree rooted at its first node: low and lim are the postorder numbers of a subtree.
    private final Map<String, String> parents = new HashMap<>();
    private final Map<String, Integer> low = new HashMap<>();
    private final Map<String, Integer> lim = new HashMap<>();
    private final List<String> postorder = new ArrayList<>();
    // The cut value of the tree edge from a node to its parent.
    private final Map<String, Integer> cutValues = new HashMap<>();

    private DagreNetworkSimplex() {}

    /**
     * Ranks the nodes that have no children so that {@code rank(w) - rank(v) >= minlen} holds for
     * every edge and the sum of {@code weight * (rank(w) - rank(v))} is minimal. As in dagre, a
     * minlen below 1 counts as 1, edges of nodes with children are not expected and are ignored, and
     * the ranks may be negative.
     *
     * @return the rank of each ranked node, in the node order of the graph
     * @throws IllegalArgumentException if the ranked nodes are not a connected acyclic graph
     * @throws LimitException if the ranking needs more than {@link #MAX_WORK}
     */
    static <N, E> Map<String, Integer> rank(
            DagreGraph<N, E> graph, ToIntFunction<Edge> minlen, ToIntFunction<Edge> weight) {
        DagreNetworkSimplex simplex = new DagreNetworkSimplex();
        simplex.simplify(graph, minlen, weight);
        return simplex.run();
    }

    private <N, E> void simplify(
            DagreGraph<N, E> source, ToIntFunction<Edge> minlen, ToIntFunction<Edge> weight) {
        for (String v : source.nodeIds()) {
            if (source.children(v).isEmpty()) {
                graph.setNode(v, true);
            }
        }
        Map<Edge, Merged> merged = new LinkedHashMap<>();
        for (Edge edge : source.edges()) {
            if (graph.hasNode(edge.v()) && graph.hasNode(edge.w())) {
                Merged one = new Merged(weight.applyAsInt(edge), Math.max(1, minlen.applyAsInt(edge)));
                merged.merge(
                        new Edge(edge.v(), edge.w(), ""),
                        one,
                        (a, b) -> new Merged(a.weight() + b.weight(), Math.max(a.minlen(), b.minlen())));
            }
        }
        merged.forEach((edge, value) -> graph.setEdge(edge.v(), edge.w(), "", value));
    }

    private Map<String, Integer> run() {
        List<String> ids = graph.nodeIds();
        if (ids.isEmpty()) {
            return Map.of();
        }
        longestPath();
        feasibleTree(ids.get(0));
        numberTree();
        computeCutValues();
        int size = ids.size() + graph.edges().size();
        int work = 0;
        Edge leaving = leaveEdge();
        while (leaving != null) {
            work += size;
            if (work > MAX_WORK) {
                throw new LimitException("layout ranking work", MAX_WORK, work);
            }
            exchange(leaving, enterEdge(leaving));
            leaving = leaveEdge();
        }
        Map<String, Integer> result = new LinkedHashMap<>();
        ids.forEach(v -> result.put(v, ranks.get(v)));
        return result;
    }

    /** Puts every node as far down as its successors allow, starting with the sinks at 0. */
    private void longestPath() {
        Map<String, Integer> unranked = new HashMap<>();
        Deque<String> ready = new ArrayDeque<>();
        for (String v : graph.nodeIds()) {
            unranked.put(v, graph.outEdges(v).size());
            if (graph.outEdges(v).isEmpty()) {
                ready.add(v);
            }
        }
        while (!ready.isEmpty()) {
            String v = ready.remove();
            int rank = graph.outEdges(v).stream()
                    .mapToInt(e -> ranks.get(e.w()) - graph.edgeAttributes(e).minlen())
                    .min()
                    .orElse(0);
            ranks.put(v, rank);
            for (Edge edge : graph.inEdges(v)) {
                if (unranked.merge(edge.v(), -1, Integer::sum) == 0) {
                    ready.add(edge.v());
                }
            }
        }
        if (ranks.size() < unranked.size()) {
            throw new IllegalArgumentException("the graph has a cycle");
        }
    }

    private int slack(Edge edge) {
        return ranks.get(edge.w()) - ranks.get(edge.v()) - graph.edgeAttributes(edge).minlen();
    }

    /** Grows a tree of tight edges, shifting its ranks until it spans the graph. */
    private void feasibleTree(String start) {
        int size = graph.nodeIds().size();
        tree.setNode(start, true);
        while (growTightTree() < size) {
            Edge best = null;
            for (Edge edge : graph.edges()) {
                if (tree.hasNode(edge.v()) != tree.hasNode(edge.w())
                        && (best == null || slack(edge) < slack(best))) {
                    best = edge;
                }
            }
            if (best == null) {
                throw new IllegalArgumentException("the graph is not connected");
            }
            int delta = tree.hasNode(best.v()) ? slack(best) : -slack(best);
            tree.nodeIds().forEach(v -> ranks.merge(v, delta, Integer::sum));
        }
    }

    /** Adds all nodes reachable over tight edges, depth first, and returns the size of the tree. */
    private int growTightTree() {
        Deque<Map.Entry<String, Iterator<Edge>>> stack = new ArrayDeque<>();
        for (String root : tree.nodeIds()) {
            stack.push(Map.entry(root, incidentEdges(root).iterator()));
            while (!stack.isEmpty()) {
                String v = stack.peek().getKey();
                Iterator<Edge> edges = stack.peek().getValue();
                if (!edges.hasNext()) {
                    stack.pop();
                    continue;
                }
                Edge edge = edges.next();
                String w = v.equals(edge.v()) ? edge.w() : edge.v();
                if (!tree.hasNode(w) && slack(edge) == 0) {
                    tree.setNode(w, true);
                    addTreeEdge(v, w);
                    stack.push(Map.entry(w, incidentEdges(w).iterator()));
                }
            }
        }
        return tree.nodeIds().size();
    }

    private List<Edge> incidentEdges(String v) {
        List<Edge> edges = new ArrayList<>(graph.inEdges(v));
        edges.addAll(graph.outEdges(v));
        return edges;
    }

    private void addTreeEdge(String v, String w) {
        boolean ordered = v.compareTo(w) < 0;
        tree.setEdge(ordered ? v : w, ordered ? w : v, "", true);
    }

    private Iterator<String> neighbors(String v) {
        List<String> neighbors = new ArrayList<>(tree.predecessors(v));
        neighbors.addAll(tree.successors(v));
        return neighbors.iterator();
    }

    /** Roots the tree and numbers its nodes in postorder. */
    private void numberTree() {
        parents.clear();
        low.clear();
        lim.clear();
        postorder.clear();
        String root = tree.nodeIds().get(0);
        Deque<Map.Entry<String, Iterator<String>>> stack = new ArrayDeque<>();
        stack.push(Map.entry(root, neighbors(root)));
        low.put(root, 1);
        while (!stack.isEmpty()) {
            String v = stack.peek().getKey();
            Iterator<String> next = stack.peek().getValue();
            if (!next.hasNext()) {
                stack.pop();
                postorder.add(v);
                lim.put(v, postorder.size());
                continue;
            }
            String w = next.next();
            if (!low.containsKey(w)) {
                parents.put(w, v);
                low.put(w, postorder.size() + 1);
                stack.push(Map.entry(w, neighbors(w)));
            }
        }
    }

    /** Computes the cut values from the leaves up; the root, which is last, has none. */
    private void computeCutValues() {
        cutValues.clear();
        for (String child : postorder.subList(0, postorder.size() - 1)) {
            String parent = parents.get(child);
            boolean childIsTail = graph.hasSuccessor(child, parent);
            Edge treeEdge = childIsTail ? new Edge(child, parent, "") : new Edge(parent, child, "");
            int cutValue = graph.edgeAttributes(treeEdge).weight();
            for (Edge edge : incidentEdges(child)) {
                boolean out = edge.v().equals(child);
                String other = out ? edge.w() : edge.v();
                if (!other.equals(parent)) {
                    boolean pointsToHead = out == childIsTail;
                    int weight = graph.edgeAttributes(edge).weight();
                    cutValue += pointsToHead ? weight : -weight;
                    if (child.equals(parents.get(other))) {
                        int below = cutValues.get(other);
                        cutValue += pointsToHead ? -below : below;
                    }
                }
            }
            cutValues.put(child, cutValue);
        }
    }

    /** Returns the first tree edge with a negative cut value, or null if the ranking is optimal. */
    private Edge leaveEdge() {
        for (Edge edge : tree.edges()) {
            String child = edge.w().equals(parents.get(edge.v())) ? edge.v() : edge.w();
            if (cutValues.get(child) < 0) {
                return edge;
            }
        }
        return null;
    }

    /** Returns the edge with the least slack that reconnects the two parts of the tree. */
    private Edge enterEdge(Edge leaving) {
        boolean forward = graph.hasSuccessor(leaving.v(), leaving.w());
        String v = forward ? leaving.v() : leaving.w();
        String w = forward ? leaving.w() : leaving.v();
        // With the root on the tail side, the subtree below the edge is on the head side.
        boolean flip = lim.get(v) > lim.get(w);
        String subtree = flip ? w : v;
        Edge best = null;
        for (Edge edge : graph.edges()) {
            if (flip == isDescendant(edge.v(), subtree)
                    && flip != isDescendant(edge.w(), subtree)
                    && (best == null || slack(edge) < slack(best))) {
                best = edge;
            }
        }
        return best;
    }

    private boolean isDescendant(String v, String root) {
        return low.get(root) <= lim.get(v) && lim.get(v) <= lim.get(root);
    }

    private void exchange(Edge leaving, Edge entering) {
        tree.removeEdge(leaving);
        addTreeEdge(entering.v(), entering.w());
        numberTree();
        computeCutValues();
        // Parents come before their children in reverse postorder.
        for (int i = postorder.size() - 2; i >= 0; i--) {
            String v = postorder.get(i);
            String parent = parents.get(v);
            boolean tail = graph.hasSuccessor(v, parent);
            int minlen = graph.edgeAttributes(
                            tail ? new Edge(v, parent, "") : new Edge(parent, v, ""))
                    .minlen();
            ranks.put(v, ranks.get(parent) + (tail ? -minlen : minlen));
        }
    }
}
