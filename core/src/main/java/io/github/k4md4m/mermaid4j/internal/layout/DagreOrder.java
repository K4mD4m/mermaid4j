// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The order of the nodes within their ranks in the dagre layout, following {@code dagre/order} of
 * dagre-d3-es 7.0.14. Starting from the order of a depth-first search, sweeps down and up the ranks
 * sort each one by the barycenters of the neighbors in the rank before it, keeping the nodes of a
 * subgraph together. The order with the fewest weighted edge crossings wins.
 */
final class DagreOrder {

    /** Counts the best sweep itself: the third sweep in a row without improvement is the last. */
    private static final int SWEEPS_SINCE_BEST = 4;

    private final DagreGraph<NodeData, EdgeData> graph;
    private final Map<String, DagreNormalize.Borders> borders;
    /** For each rank, the nodes and subgraphs in it by their parent. */
    private final List<Map<Optional<String>, List<String>>> ranks = new ArrayList<>();
    /** The current order of each rank. */
    private final List<List<String>> layers = new ArrayList<>();

    private DagreOrder(
            DagreGraph<NodeData, EdgeData> graph, Map<String, DagreNormalize.Borders> borders) {
        this.graph = graph;
        this.borders = borders;
    }

    /** A node, or nodes that must stay together, while a rank is sorted. */
    private static final class Entry {
        private List<String> ids;
        /** The position among the entries before sorting. */
        private int index;
        private double barycenter;
        /** The weight of the edges behind the barycenter; 0 if there is no barycenter. */
        private int weight;
        private boolean merged;
        private int unresolved;
        private final List<Entry> before = new ArrayList<>();
        private final List<Entry> after = new ArrayList<>();

        Entry(List<String> ids, int index) {
            this.ids = ids;
            this.index = index;
        }
    }

    /** The sorted nodes of a subgraph or of a whole rank, with their common barycenter. */
    private record Sorted(List<String> ids, double barycenter, int weight) {}

    /**
     * Sets the order of every node. Every edge must lead to the next rank.
     *
     * @param borders the border nodes of each subgraph
     */
    static void run(
            DagreGraph<NodeData, EdgeData> graph, Map<String, DagreNormalize.Borders> borders) {
        new DagreOrder(graph, borders).run();
    }

    private void run() {
        List<String> leaves = collectRanks();
        if (leaves.isEmpty()) {
            return;
        }
        initialOrder(leaves);
        List<List<String>> best = List.of();
        long fewest = Long.MAX_VALUE;
        for (int i = 0, sinceBest = 0; sinceBest < SWEEPS_SINCE_BEST; i++, sinceBest++) {
            sweep(i % 2 == 1, i % 4 >= 2);
            long crossings = crossings(graph, layers);
            if (crossings < fewest) {
                sinceBest = 0;
                fewest = crossings;
                best = List.copyOf(layers);
            }
        }
        best.forEach(this::assignOrder);
    }

    /** Fills {@link #ranks} and returns the nodes that are not subgraphs. */
    private List<String> collectRanks() {
        List<String> leaves = new ArrayList<>();
        for (String id : graph.nodeIds()) {
            NodeData node = graph.nodeAttributes(id);
            boolean subgraph = node.borderTop.isPresent();
            int first = subgraph ? node.minRank : node.rank;
            int last = subgraph ? node.maxRank : node.rank;
            for (int rank = first; rank <= last; rank++) {
                while (ranks.size() <= rank) {
                    ranks.add(new HashMap<>());
                }
                ranks.get(rank)
                        .computeIfAbsent(graph.parent(id), parent -> new ArrayList<>())
                        .add(id);
            }
            if (!subgraph) {
                leaves.add(id);
            }
        }
        return leaves;
    }

    /** Orders each rank as a depth-first search from the highest nodes reaches it. */
    private void initialOrder(List<String> leaves) {
        ranks.forEach(rank -> layers.add(new ArrayList<>()));
        List<String> byRank = new ArrayList<>(leaves);
        byRank.sort(Comparator.comparingInt(id -> graph.nodeAttributes(id).rank));
        Set<String> visited = new HashSet<>();
        // An explicit stack, as a path may be as long as there are nodes.
        Deque<String> pending = new ArrayDeque<>();
        for (String start : byRank) {
            pending.push(start);
            while (!pending.isEmpty()) {
                String id = pending.pop();
                if (visited.add(id)) {
                    layers.get(graph.nodeAttributes(id).rank).add(id);
                    List<String> successors = graph.successors(id);
                    for (int i = successors.size() - 1; i >= 0; i--) {
                        pending.push(successors.get(i));
                    }
                }
            }
        }
        layers.forEach(this::assignOrder);
    }

    private void assignOrder(List<String> layer) {
        for (int i = 0; i < layer.size(); i++) {
            graph.nodeAttributes(layer.get(i)).order = i;
        }
    }

    private void sweep(boolean down, boolean biasRight) {
        // Which subgraph has to stay left of which, as found in the ranks already sorted.
        Map<String, Set<String>> constraints = new HashMap<>();
        for (int i = 1; i < layers.size(); i++) {
            int rank = down ? i : layers.size() - 1 - i;
            List<String> sorted = sortRank(rank, down, biasRight, constraints);
            layers.set(rank, sorted);
            assignOrder(sorted);
            addConstraints(sorted, constraints);
        }
    }

    private List<String> sortRank(
            int rank, boolean down, boolean biasRight, Map<String, Set<String>> constraints) {
        Map<Optional<String>, List<String>> members = ranks.get(rank);
        // Parents come before their subgraphs, so sorting from the end sorts inner ones first.
        List<Optional<String>> parents = new ArrayList<>(List.of(Optional.<String>empty()));
        for (int i = 0; i < parents.size(); i++) {
            for (String id : members.getOrDefault(parents.get(i), List.of())) {
                if (members.containsKey(Optional.of(id))) {
                    parents.add(Optional.of(id));
                }
            }
        }
        Map<String, Sorted> subgraphs = new HashMap<>();
        for (int i = parents.size() - 1; i > 0; i--) {
            String id = parents.get(i).orElseThrow();
            int side = rank - graph.nodeAttributes(id).minRank;
            String left = borders.get(id).left().get(side);
            String right = borders.get(id).right().get(side);
            List<String> movable = new ArrayList<>(members.get(parents.get(i)));
            movable.removeAll(List.of(left, right));
            Sorted inner = sort(movable, subgraphs, down, biasRight, constraints);
            subgraphs.put(id, enclose(inner, left, right, down));
        }
        List<String> top = members.getOrDefault(Optional.<String>empty(), List.of());
        return sort(top, subgraphs, down, biasRight, constraints).ids();
    }

    /** Puts the border nodes around a subgraph; their neighbors add to its barycenter. */
    private Sorted enclose(Sorted inner, String left, String right, boolean down) {
        List<String> ids = new ArrayList<>(inner.ids().size() + 2);
        ids.add(left);
        ids.addAll(inner.ids());
        ids.add(right);
        List<Edge> leftEdges = down ? graph.inEdges(left) : graph.outEdges(left);
        if (leftEdges.isEmpty()) {
            return new Sorted(ids, inner.barycenter(), inner.weight());
        }
        List<Edge> rightEdges = down ? graph.inEdges(right) : graph.outEdges(right);
        double sum = inner.barycenter() * inner.weight()
                + neighborOrder(leftEdges.get(0), down)
                + neighborOrder(rightEdges.get(0), down);
        int weight = inner.weight() + 2;
        return new Sorted(ids, sum / weight, weight);
    }

    private int neighborOrder(Edge edge, boolean down) {
        return graph.nodeAttributes(down ? edge.v() : edge.w()).order;
    }

    private Sorted sort(
            List<String> movable,
            Map<String, Sorted> subgraphs,
            boolean down,
            boolean biasRight,
            Map<String, Set<String>> constraints) {
        Map<String, Entry> entries = new LinkedHashMap<>();
        for (String id : movable) {
            Entry entry = new Entry(List.of(id), entries.size());
            Sorted subgraph = subgraphs.get(id);
            if (subgraph == null) {
                setBarycenter(entry, id, down);
            } else {
                entry.barycenter = subgraph.barycenter();
                entry.weight = subgraph.weight();
            }
            entries.put(id, entry);
        }
        List<Entry> resolved = resolveConflicts(entries, constraints);
        for (Entry entry : resolved) {
            List<String> ids = new ArrayList<>();
            for (String id : entry.ids) {
                Sorted subgraph = subgraphs.get(id);
                if (subgraph == null) {
                    ids.add(id);
                } else {
                    ids.addAll(subgraph.ids());
                }
            }
            entry.ids = ids;
        }
        return sortEntries(resolved, biasRight);
    }

    private void setBarycenter(Entry entry, String id, boolean down) {
        long sum = 0;
        for (Edge edge : down ? graph.inEdges(id) : graph.outEdges(id)) {
            int weight = graph.edgeAttributes(edge).weight;
            sum += (long) weight * neighborOrder(edge, down);
            entry.weight += weight;
        }
        if (entry.weight > 0) {
            entry.barycenter = (double) sum / entry.weight;
        }
    }

    /**
     * Merges entries whose barycenters would put them against a constraint into one entry that keeps
     * them in the constrained order.
     */
    private static List<Entry> resolveConflicts(
            Map<String, Entry> entries, Map<String, Set<String>> constraints) {
        entries.forEach((id, entry) -> {
            for (String target : constraints.getOrDefault(id, Set.of())) {
                Entry other = entries.get(target);
                if (other != null) {
                    other.unresolved++;
                    entry.after.add(other);
                }
            }
        });
        List<Entry> sources = new ArrayList<>();
        entries.values().stream().filter(entry -> entry.unresolved == 0).forEach(sources::add);
        List<Entry> visited = new ArrayList<>();
        while (!sources.isEmpty()) {
            Entry entry = sources.remove(sources.size() - 1);
            visited.add(entry);
            for (int i = entry.before.size() - 1; i >= 0; i--) {
                Entry other = entry.before.get(i);
                if (!other.merged
                        && (other.weight == 0
                                || entry.weight == 0
                                || other.barycenter >= entry.barycenter)) {
                    merge(entry, other);
                }
            }
            for (Entry next : entry.after) {
                next.before.add(entry);
                if (--next.unresolved == 0) {
                    sources.add(next);
                }
            }
        }
        // Constraints from several ranks, joined by merges, may form a cycle, whose entries never
        // become sources. They must stay in the rank, so they follow as they are.
        entries.values().stream().filter(entry -> entry.unresolved > 0).forEach(visited::add);
        visited.removeIf(entry -> entry.merged);
        return visited;
    }

    private static void merge(Entry target, Entry source) {
        int weight = target.weight + source.weight;
        if (weight > 0) {
            target.barycenter = (target.barycenter * target.weight
                            + source.barycenter * source.weight)
                    / weight;
        }
        target.weight = weight;
        List<String> ids = new ArrayList<>(source.ids);
        ids.addAll(target.ids);
        target.ids = ids;
        target.index = Math.min(source.index, target.index);
        source.merged = true;
    }

    /**
     * Sorts the entries by barycenter; an entry without one stays about where it was. The bias
     * decides which of two equal barycenters comes first.
     */
    private static Sorted sortEntries(List<Entry> entries, boolean biasRight) {
        Comparator<Entry> byIndex = Comparator.comparingInt(entry -> entry.index);
        Comparator<Entry> byBarycenter = Comparator.comparingDouble(entry -> entry.barycenter);
        List<Entry> sortable = new ArrayList<>();
        // The first one is at the end.
        List<Entry> fixed = new ArrayList<>();
        entries.forEach(entry -> (entry.weight > 0 ? sortable : fixed).add(entry));
        sortable.sort(byBarycenter.thenComparing(biasRight ? byIndex.reversed() : byIndex));
        fixed.sort(byIndex.reversed());
        List<String> ids = new ArrayList<>();
        double sum = 0;
        int weight = 0;
        int position = takeFixed(ids, fixed, 0);
        for (Entry entry : sortable) {
            position += entry.ids.size();
            ids.addAll(entry.ids);
            sum += entry.barycenter * entry.weight;
            weight += entry.weight;
            position = takeFixed(ids, fixed, position);
        }
        return new Sorted(ids, weight > 0 ? sum / weight : 0, weight);
    }

    private static int takeFixed(List<String> ids, List<Entry> fixed, int position) {
        int next = position;
        while (!fixed.isEmpty() && fixed.get(fixed.size() - 1).index <= next) {
            ids.addAll(fixed.remove(fixed.size() - 1).ids);
            next++;
        }
        return next;
    }

    /** Records, for the next ranks, which sibling subgraphs this rank has put side by side. */
    private void addConstraints(List<String> sorted, Map<String, Set<String>> constraints) {
        Map<Optional<String>, String> previous = new HashMap<>();
        for (String id : sorted) {
            Optional<String> child = graph.parent(id);
            while (child.isPresent()) {
                Optional<String> parent = graph.parent(child.get());
                String left = previous.put(parent, child.get());
                if (left != null && !left.equals(child.get())) {
                    constraints
                            .computeIfAbsent(left, key -> new LinkedHashSet<>())
                            .add(child.get());
                    break;
                }
                child = parent;
            }
        }
    }

    /**
     * Counts the crossings of the edges between consecutive ranks, each crossing as the product of
     * the weights of its two edges.
     */
    static long crossings(DagreGraph<NodeData, EdgeData> graph, List<List<String>> layers) {
        long crossings = 0;
        for (int i = 1; i < layers.size(); i++) {
            crossings += crossings(graph, layers.get(i - 1), layers.get(i));
        }
        return crossings;
    }

    private static long crossings(
            DagreGraph<NodeData, EdgeData> graph, List<String> north, List<String> south) {
        Map<String, Integer> positions = new HashMap<>();
        south.forEach(id -> positions.put(id, positions.size()));
        int leaves = 1;
        while (leaves < south.size()) {
            leaves <<= 1;
        }
        // An accumulator tree: each element holds the weight of the edges that end below it.
        long[] tree = new long[2 * leaves - 1];
        long crossings = 0;
        for (String id : north) {
            List<Edge> edges = new ArrayList<>(graph.outEdges(id));
            edges.sort(Comparator.comparingInt(edge -> positions.get(edge.w())));
            for (Edge edge : edges) {
                int weight = graph.edgeAttributes(edge).weight;
                int index = positions.get(edge.w()) + leaves - 1;
                long right = 0;
                tree[index] += weight;
                while (index > 0) {
                    if (index % 2 == 1) {
                        right += tree[index + 1];
                    }
                    index = (index - 1) / 2;
                    tree[index] += weight;
                }
                crossings += weight * right;
            }
        }
        return crossings;
    }
}
