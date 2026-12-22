// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The preparation of a ranked graph for ordering and positioning in the dagre layout, following
 * {@code dagre/normalize.js}, {@code dagre/parent-dummy-chains.js}, {@code
 * dagre/add-border-segments.js} and the edge label proxies of {@code dagre/layout.js} of
 * dagre-d3-es 7.0.14.
 *
 * <p>The steps of ranking and of this class are, in this order: {@link DagreNesting#run}, ranking,
 * {@link #injectLabelProxies}, {@link DagreNesting#removeEmptyRanks}, {@link DagreNesting#cleanup},
 * {@link DagreNesting#normalizeRanks}, {@link DagreNesting#assignRankMinMax}, {@link
 * #removeLabelProxies}, {@link #run}, {@link #parentDummyChains} and {@link #addBorderSegments}.
 * {@link #undo} puts the long edges back once the nodes have coordinates.
 */
final class DagreNormalize {

    /**
     * A long edge that {@link #run} replaced.
     *
     * @param edge the removed edge
     * @param data its attributes, which {@link #undo} gives back to it
     * @param dummies the nodes that took its place, one per rank from its tail to its head
     */
    record Chain(Edge edge, EdgeData data, List<String> dummies) {}

    /**
     * The border nodes on the two sides of a subgraph, both lists indexed by rank minus the first
     * rank of the subgraph.
     */
    record Borders(List<String> left, List<String> right) {}

    private DagreNormalize() {}

    /**
     * Adds a node in the middle of every edge with a label, so that the rank of the label survives
     * the removal of empty ranks.
     *
     * @return the edge of each added node
     */
    static Map<String, Edge> injectLabelProxies(DagreGraph<NodeData, EdgeData> graph) {
        Map<String, Edge> proxies = new LinkedHashMap<>();
        for (Edge edge : graph.edges()) {
            EdgeData data = graph.edgeAttributes(edge);
            if (data.labelWidth > 0 && data.labelHeight > 0) {
                int tail = graph.nodeAttributes(edge.v()).rank;
                int head = graph.nodeAttributes(edge.w()).rank;
                String proxy = DagreNesting.addDummy(graph, "_ep", Dummy.EDGE_PROXY);
                // Rounded down for an odd span, where dagre's fraction would match no dummy.
                graph.nodeAttributes(proxy).rank = tail + (head - tail) / 2;
                proxies.put(proxy, edge);
            }
        }
        return proxies;
    }

    /**
     * Removes the nodes that {@link #injectLabelProxies} added.
     *
     * @return the rank of the label of each edge that has one
     */
    static Map<Edge, Integer> removeLabelProxies(
            DagreGraph<NodeData, EdgeData> graph, Map<String, Edge> proxies) {
        Map<Edge, Integer> labelRanks = new LinkedHashMap<>();
        proxies.forEach((proxy, edge) -> {
            labelRanks.put(edge, graph.nodeAttributes(proxy).rank);
            graph.removeNode(proxy);
        });
        return labelRanks;
    }

    /**
     * Replaces every edge that does not lead to the next rank by a path with a dummy node in each
     * rank in between. The dummy at the rank of the label has the size of the label.
     *
     * @return the replaced edges
     */
    static List<Chain> run(
            DagreGraph<NodeData, EdgeData> graph, Map<Edge, Integer> labelRanks) {
        List<Chain> chains = new ArrayList<>();
        for (Edge edge : graph.edges()) {
            int first = graph.nodeAttributes(edge.v()).rank;
            int last = graph.nodeAttributes(edge.w()).rank;
            if (last == first + 1) {
                continue;
            }
            EdgeData data = graph.edgeAttributes(edge);
            graph.removeEdge(edge);
            data.points.clear();
            List<String> dummies = new ArrayList<>();
            String previous = edge.v();
            for (int rank = first + 1; rank < last; rank++) {
                boolean label = Integer.valueOf(rank).equals(labelRanks.get(edge));
                Dummy kind = label ? Dummy.EDGE_LABEL : Dummy.EDGE;
                String id = DagreNesting.addDummy(graph, "_d", kind);
                NodeData dummy = graph.nodeAttributes(id);
                dummy.rank = rank;
                if (label) {
                    dummy.width = data.labelWidth;
                    dummy.height = data.labelHeight;
                }
                link(graph, previous, id, edge.name(), data.weight);
                dummies.add(id);
                previous = id;
            }
            link(graph, previous, edge.w(), edge.name(), data.weight);
            chains.add(new Chain(edge, data, List.copyOf(dummies)));
        }
        return chains;
    }

    /**
     * Makes each dummy node a child of the subgraph it runs through: on the way from the tail of its
     * edge up to the common ancestor of both ends and down to the head, the subgraph that covers the
     * rank of the dummy.
     */
    static void parentDummyChains(DagreGraph<NodeData, EdgeData> graph, List<Chain> chains) {
        for (Chain chain : chains) {
            List<String> up = ancestors(graph, chain.edge().v());
            // The subgraphs around the head but not around the tail, from the outermost one.
            List<String> down = new ArrayList<>();
            Optional<String> common = graph.parent(chain.edge().w());
            while (common.isPresent() && !up.contains(common.get())) {
                down.add(common.get());
                common = graph.parent(common.get());
            }
            Collections.reverse(down);
            if (common.isPresent()) {
                up = up.subList(0, up.indexOf(common.get()));
            }
            int left = 0;
            int entered = 0;
            for (String dummy : chain.dummies()) {
                int rank = graph.nodeAttributes(dummy).rank;
                while (left < up.size() && graph.nodeAttributes(up.get(left)).maxRank < rank) {
                    left++;
                }
                Optional<String> parent;
                if (left < up.size()) {
                    parent = Optional.of(up.get(left));
                } else {
                    while (entered < down.size()
                            && graph.nodeAttributes(down.get(entered)).minRank <= rank) {
                        entered++;
                    }
                    parent = entered == 0 ? common : Optional.of(down.get(entered - 1));
                }
                parent.ifPresent(subgraph -> graph.setParent(dummy, subgraph));
            }
        }
    }

    /**
     * Adds a left and a right border node in every rank of every subgraph, each side connected from
     * rank to rank.
     *
     * @return the border nodes of each subgraph, inner subgraphs first
     */
    static Map<String, Borders> addBorderSegments(DagreGraph<NodeData, EdgeData> graph) {
        Map<String, Borders> borders = new LinkedHashMap<>();
        for (String id : postorder(graph)) {
            NodeData subgraph = graph.nodeAttributes(id);
            if (subgraph.borderTop.isEmpty()) {
                continue;
            }
            List<String> left = new ArrayList<>();
            List<String> right = new ArrayList<>();
            for (int rank = subgraph.minRank; rank <= subgraph.maxRank; rank++) {
                addBorder(graph, id, "_bl", rank, left);
                addBorder(graph, id, "_br", rank, right);
            }
            borders.put(id, new Borders(List.copyOf(left), List.copyOf(right)));
        }
        return borders;
    }

    /**
     * Removes the dummy nodes and puts the edges of the chains back, with a point at the center of
     * each removed dummy and the label at the center of the label dummy.
     */
    static void undo(DagreGraph<NodeData, EdgeData> graph, List<Chain> chains) {
        for (Chain chain : chains) {
            Edge edge = chain.edge();
            EdgeData data = chain.data();
            graph.setEdge(edge.v(), edge.w(), edge.name(), data);
            for (String id : chain.dummies()) {
                NodeData dummy = graph.nodeAttributes(id);
                Point center = new Point(dummy.x, dummy.y);
                data.points.add(center);
                if (dummy.dummy == Dummy.EDGE_LABEL) {
                    data.labelPosition = Optional.of(center);
                    // The sizes of the dummy follow the direction of the layout, like all others.
                    data.labelWidth = dummy.width;
                    data.labelHeight = dummy.height;
                }
                graph.removeNode(id);
            }
        }
    }

    private static void link(
            DagreGraph<NodeData, EdgeData> graph, String v, String w, String name, int weight) {
        EdgeData data = new EdgeData();
        data.weight = weight;
        graph.setEdge(v, w, name, data);
    }

    /** Returns the subgraphs around a node, from the innermost one. */
    private static List<String> ancestors(DagreGraph<NodeData, EdgeData> graph, String id) {
        List<String> ancestors = new ArrayList<>();
        Optional<String> parent = graph.parent(id);
        while (parent.isPresent()) {
            ancestors.add(parent.get());
            parent = graph.parent(parent.get());
        }
        return ancestors;
    }

    /** Returns all nodes, each after its children and after the siblings before it. */
    private static List<String> postorder(DagreGraph<NodeData, EdgeData> graph) {
        // An explicit stack, as subgraphs may be nested as deeply as there are nodes. It visits
        // parents first and the last child first, which is the reverse of the wanted order.
        Deque<String> pending = new ArrayDeque<>();
        graph.roots().forEach(pending::push);
        List<String> order = new ArrayList<>();
        while (!pending.isEmpty()) {
            String id = pending.pop();
            order.add(id);
            graph.children(id).forEach(pending::push);
        }
        Collections.reverse(order);
        return order;
    }

    private static void addBorder(
            DagreGraph<NodeData, EdgeData> graph,
            String subgraph,
            String prefix,
            int rank,
            List<String> side) {
        String id = DagreNesting.addDummy(graph, prefix, Dummy.BORDER);
        graph.nodeAttributes(id).rank = rank;
        graph.setParent(id, subgraph);
        if (!side.isEmpty()) {
            link(graph, side.get(side.size() - 1), id, "", 1);
        }
        side.add(id);
    }
}
