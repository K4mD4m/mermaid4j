// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Layers and places the root graph of a chart with crossed subgraphs.
 *
 * <p>Items are layered by longest path, and a long edge gets a dummy in every layer it passes. The
 * first layer keeps the order of the items; every other layer is ordered by the ports of the layer
 * before it, an item with several edges by the first of those ports, ties by edge order. The dummy of a
 * labelled long edge in the layer below its label is as wide as the label, and the edge runs at its middle.
 * {@link BrandesKoepf} gives the cross-axis positions.
 */
final class CrossedLayers {

    private static final BrandesKoepf.Spacings SPACINGS = new BrandesKoepf.Spacings(40, 20, 20);

    /** Starts the id of a dummy, so that it differs from the id of every item. */
    private static final String DUMMY = "\0";

    /** The layer of an item and the cross-axis position of its start side. */
    record Spot(int layer, double start) {}

    /**
     * The placed graph.
     *
     * @param items the spot of every item, by id
     * @param lines for every edge, in input order, the cross-axis position of its line in each layer
     *     it passes, by layer (the middle of a label's dummy); empty for an edge between adjacent layers
     */
    record Result(Map<String, Spot> items, List<Map<Integer, Double>> lines) {}

    /** The part of an edge between two adjacent layers. */
    private record Segment(BrandesKoepf.Edge ends, int edge) {}

    /** Where a segment starts: the position of its source in its layer, the port and the edge. */
    private record Port(int position, double offset, int edge) {}

    private static final Comparator<Port> PORT_ORDER = Comparator.comparingInt(Port::position)
            .thenComparingDouble(Port::offset)
            .thenComparingInt(Port::edge);

    private CrossedLayers() {
    }

    /**
     * Places the graph.
     *
     * @param items the nodes and blocks with their cross-axis sizes
     * @param edges the edges, subgraph feedback edges already reversed; the port offsets run from the
     *     start side of each item
     * @throws IllegalArgumentException if an id occurs twice, an edge ends at an unknown item or the
     *     edges form a cycle
     */
    static Result place(List<BrandesKoepf.Item> items, List<BrandesKoepf.Edge> edges) {
        return place(items, edges, new double[edges.size()]);
    }

    /**
     * Places the graph, keeping room for the labels of the long edges.
     *
     * @param labelWidths per edge, the cross-axis size of its label, 0 without one
     */
    static Result place(List<BrandesKoepf.Item> items, List<BrandesKoepf.Edge> edges, double[] labelWidths) {
        return place(items, edges, labelWidths, longestPaths(items, edges));
    }

    /**
     * Places the graph on the given layers.
     *
     * @param layerOf the layer of every item, by id; every edge leads to a higher layer
     */
    static Result place(List<BrandesKoepf.Item> items, List<BrandesKoepf.Edge> edges, double[] labelWidths,
            Map<String, Integer> layerOf) {
        List<List<BrandesKoepf.Item>> layers = new ArrayList<>();
        for (BrandesKoepf.Item item : items) {
            int layer = layerOf.get(item.id());
            while (layers.size() <= layer) {
                layers.add(new ArrayList<>());
            }
            layers.get(layer).add(item);
        }
        List<Segment> segments = split(edges, labelWidths, layerOf, layers);
        order(layers, segments);
        List<BrandesKoepf.Edge> parts = segments.stream().map(Segment::ends).toList();
        Map<String, Double> positions = BrandesKoepf.place(layers, parts, SPACINGS).positions();

        Map<String, Spot> spots = new LinkedHashMap<>();
        for (BrandesKoepf.Item item : items) {
            spots.put(item.id(), new Spot(layerOf.get(item.id()), positions.get(item.id())));
        }
        List<Map<Integer, Double>> lines = new ArrayList<>(edges.size());
        for (int e = 0; e < edges.size(); e++) {
            Map<Integer, Double> line = new LinkedHashMap<>();
            int from = layerOf.get(edges.get(e).from());
            int to = layerOf.get(edges.get(e).to());
            for (int i = from + 1; i < to; i++) {
                double half = i == from + 1 + labelGap(to - from) ? labelWidths[e] / 2 : 0;
                line.put(i, positions.get(dummyId(e, i)) + half);
            }
            lines.add(Collections.unmodifiableMap(line));
        }
        return new Result(Collections.unmodifiableMap(spots), Collections.unmodifiableList(lines));
    }

    /** Returns for every item the length of the longest path that reaches it. */
    private static Map<String, Integer> longestPaths(
            List<BrandesKoepf.Item> items, List<BrandesKoepf.Edge> edges) {
        Map<String, List<String>> successors = new LinkedHashMap<>();
        for (BrandesKoepf.Item item : items) {
            if (successors.put(item.id(), new ArrayList<>()) != null) {
                throw new IllegalArgumentException("duplicate item: " + item.id());
            }
        }
        Map<String, Integer> waiting = new HashMap<>();
        for (BrandesKoepf.Edge edge : edges) {
            if (!successors.containsKey(edge.from()) || !successors.containsKey(edge.to())) {
                throw new IllegalArgumentException("unknown item in edge: " + edge);
            }
            successors.get(edge.from()).add(edge.to());
            waiting.merge(edge.to(), 1, Integer::sum);
        }
        Map<String, Integer> layer = new HashMap<>();
        Deque<String> ready = new ArrayDeque<>();
        for (String id : successors.keySet()) {
            layer.put(id, 0);
            if (!waiting.containsKey(id)) {
                ready.add(id);
            }
        }
        int done = 0;
        while (!ready.isEmpty()) {
            String id = ready.remove();
            done++;
            for (String next : successors.get(id)) {
                layer.merge(next, layer.get(id) + 1, Math::max);
                if (waiting.merge(next, -1, Integer::sum) == 0) {
                    ready.add(next);
                }
            }
        }
        if (done < successors.size()) {
            throw new IllegalArgumentException("the edges form a cycle");
        }
        return layer;
    }

    /** Which of the gaps an edge passes, counted from its upper end, holds its label: the middle one. */
    static int labelGap(int span) {
        return (span - 1) / 2;
    }

    private static String dummyId(int edge, int layer) {
        return DUMMY + edge + ':' + layer;
    }

    /** Adds the dummies of the long edges to the layers and returns the parts of all edges. */
    private static List<Segment> split(List<BrandesKoepf.Edge> edges, double[] labelWidths,
            Map<String, Integer> layerOf, List<List<BrandesKoepf.Item>> layers) {
        List<Segment> segments = new ArrayList<>();
        for (int e = 0; e < edges.size(); e++) {
            BrandesKoepf.Edge edge = edges.get(e);
            String from = edge.from();
            double offset = edge.fromOffset();
            int top = layerOf.get(from);
            int bottom = layerOf.get(edge.to());
            for (int i = top + 1; i < bottom; i++) {
                String dummy = dummyId(e, i);
                boolean labelled = labelWidths[e] > 0 && i == top + 1 + labelGap(bottom - top);
                double middle = labelled ? labelWidths[e] / 2 : 0;
                layers.get(i).add(labelled ? new BrandesKoepf.Item(dummy, labelWidths[e], true)
                        : BrandesKoepf.Item.dummy(dummy));
                segments.add(new Segment(new BrandesKoepf.Edge(from, dummy, offset, middle), e));
                from = dummy;
                offset = middle;
            }
            segments.add(new Segment(new BrandesKoepf.Edge(from, edge.to(), offset, edge.toOffset()), e));
        }
        return segments;
    }

    /**
     * Orders every layer after the first by the ports its items are reached from. An item that no edge reaches
     * goes directly before the first reached item given after it, or to the end if there is none; such items
     * keep their given order. The dummies of long edges are not given items, so none goes before one for its sake.
     */
    private static void order(List<List<BrandesKoepf.Item>> layers, List<Segment> segments) {
        Map<String, List<Segment>> incoming = new HashMap<>();
        for (Segment segment : segments) {
            incoming.computeIfAbsent(segment.ends().to(), id -> new ArrayList<>()).add(segment);
        }
        for (int i = 1; i < layers.size(); i++) {
            Map<String, Integer> before = new HashMap<>();
            for (BrandesKoepf.Item item : layers.get(i - 1)) {
                before.put(item.id(), before.size());
            }
            Map<String, Port> first = new HashMap<>();
            List<BrandesKoepf.Item> reached = new ArrayList<>();
            List<BrandesKoepf.Item> unreached = new ArrayList<>();
            // how many reached items each unreached one goes after, filled from the back
            Map<String, Integer> slot = new HashMap<>();
            for (BrandesKoepf.Item item : layers.get(i)) {
                List<Segment> into = incoming.get(item.id());
                if (into == null) {
                    unreached.add(item);
                } else {
                    // Every segment into this layer starts in the layer before it.
                    first.put(item.id(), into.stream()
                            .map(s -> new Port(before.get(s.ends().from()), s.ends().fromOffset(), s.edge()))
                            .min(PORT_ORDER)
                            .orElseThrow());
                    reached.add(item);
                }
            }
            reached.sort(Comparator.comparing(item -> first.get(item.id()), PORT_ORDER));
            layers.set(i, merge(layers.get(i), reached, unreached));
        }
    }

    /**
     * Inserts each unreached item before the first of the sorted reached items that is given after it.
     *
     * @param given all items of the layer, in their given order
     */
    private static List<BrandesKoepf.Item> merge(List<BrandesKoepf.Item> given, List<BrandesKoepf.Item> reached,
            List<BrandesKoepf.Item> unreached) {
        Map<String, Integer> givenAt = new HashMap<>();
        for (BrandesKoepf.Item item : given) {
            givenAt.put(item.id(), givenAt.size());
        }
        // the latest given position among the reached items up to each one; it never decreases
        int[] latest = new int[reached.size()];
        for (int k = 0; k < latest.length; k++) {
            String id = reached.get(k).id();
            latest[k] = Math.max(k == 0 ? -1 : latest[k - 1], id.startsWith(DUMMY) ? -1 : givenAt.get(id));
        }
        List<BrandesKoepf.Item> merged = new ArrayList<>(given.size());
        int next = 0;
        for (BrandesKoepf.Item item : unreached) {
            while (next < latest.length && latest[next] < givenAt.get(item.id())) {
                merged.add(reached.get(next++));
            }
            merged.add(item);
        }
        merged.addAll(reached.subList(next, reached.size()));
        return merged;
    }
}
