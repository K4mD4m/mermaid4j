// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAlignment.Alignment;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAlignment.Conflict;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.DoubleSummaryStatistics;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The second part of the coordinate assignment of Brandes and Köpf as done by {@code
 * dagre/position/bk.js}: placing the blocks of each of the four alignments of {@link
 * DagreAlignment} and combining the results.
 *
 * <p>Coordinates run across the layers, so for a flowchart from left to right they are still the
 * {@code x} of the top to bottom layout.
 */
final class DagreCompaction {

    private static final double EDGE_SEPARATION = 20;

    private DagreCompaction() {}

    /**
     * Sets the {@code x} of the center of every node that has no children. The nodes must have their
     * ranks and orders.
     *
     * @param graph the graph with its dummy and border nodes
     * @param borders the left and right border nodes of each subgraph
     * @param nodeSeparation the distance between two neighboring nodes of a layer
     */
    static void positionX(
            DagreGraph<NodeData, EdgeData> graph,
            Map<String, DagreNormalize.Borders> borders,
            double nodeSeparation) {
        List<List<String>> layers = layers(graph);
        Set<Conflict> conflicts =
                new LinkedHashSet<>(DagreAlignment.findType1Conflicts(graph, layers));
        conflicts.addAll(DagreAlignment.findType2Conflicts(graph, layers));
        Set<String> leftBorders = new HashSet<>();
        Set<String> rightBorders = new HashSet<>();
        for (DagreNormalize.Borders sides : borders.values()) {
            leftBorders.addAll(sides.left());
            rightBorders.addAll(sides.right());
        }
        List<List<String>> mirrored = new ArrayList<>();
        for (List<String> layer : layers) {
            List<String> reversed = new ArrayList<>(layer);
            Collections.reverse(reversed);
            mirrored.add(reversed);
        }
        Map<String, Map<String, Double>> coordinates = new LinkedHashMap<>();
        DagreAlignment.alignments(graph, layers, conflicts).forEach((name, alignment) -> {
            boolean right = name.endsWith("r");
            // A border on the far side of the bias stays put, so its subgraph does not widen.
            Map<String, Double> xs = compact(
                    graph,
                    right ? mirrored : layers,
                    alignment,
                    right ? leftBorders : rightBorders,
                    nodeSeparation);
            if (right) {
                xs.replaceAll((id, x) -> -x);
            }
            coordinates.put(name, xs);
        });
        alignCoordinates(coordinates, smallestWidth(graph, coordinates));
        balance(graph, coordinates);
    }

    /** Returns the nodes without children of each rank, by their order. */
    private static List<List<String>> layers(DagreGraph<NodeData, EdgeData> graph) {
        List<List<String>> layers = new ArrayList<>();
        for (String id : graph.nodeIds()) {
            if (graph.children(id).isEmpty()) {
                int rank = graph.nodeAttributes(id).rank;
                while (layers.size() <= rank) {
                    layers.add(new ArrayList<>());
                }
                layers.get(rank).add(id);
            }
        }
        for (List<String> layer : layers) {
            layer.sort((a, b) ->
                    Integer.compare(
                            graph.nodeAttributes(a).order, graph.nodeAttributes(b).order));
        }
        return layers;
    }

    /**
     * Places the blocks of one alignment: first each as far to the start as its neighbors allow,
     * then, unless it is one of the fixed nodes, as close to the blocks after it as they allow.
     */
    private static Map<String, Double> compact(
            DagreGraph<NodeData, EdgeData> graph,
            List<List<String>> layers,
            Alignment alignment,
            Set<String> fixed,
            double nodeSeparation) {
        Map<String, String> root = alignment.root();
        // The block graph: the least distance from each block to the blocks right after it.
        Map<String, Map<String, Double>> before = new LinkedHashMap<>();
        Map<String, Map<String, Double>> after = new LinkedHashMap<>();
        for (List<String> layer : layers) {
            for (int i = 0; i < layer.size(); i++) {
                String v = layer.get(i);
                String block = root.get(v);
                before.computeIfAbsent(block, key -> new LinkedHashMap<>());
                after.computeIfAbsent(block, key -> new LinkedHashMap<>());
                if (i > 0) {
                    String u = layer.get(i - 1);
                    double separation = separation(graph, u, v, nodeSeparation);
                    before.get(block).merge(root.get(u), separation, Math::max);
                    after.get(root.get(u)).merge(block, separation, Math::max);
                }
            }
        }
        List<String> sorted = topologicalOrder(before, after);
        Map<String, Double> xs = new HashMap<>();
        for (String block : sorted) {
            double x = 0;
            for (Map.Entry<String, Double> previous : before.get(block).entrySet()) {
                x = Math.max(x, xs.get(previous.getKey()) + previous.getValue());
            }
            xs.put(block, x);
        }
        for (int i = sorted.size() - 1; i >= 0; i--) {
            String block = sorted.get(i);
            double limit = Double.POSITIVE_INFINITY;
            for (Map.Entry<String, Double> next : after.get(block).entrySet()) {
                limit = Math.min(limit, xs.get(next.getKey()) - next.getValue());
            }
            if (limit != Double.POSITIVE_INFINITY && !fixed.contains(block)) {
                xs.put(block, Math.max(xs.get(block), limit));
            }
        }
        Map<String, Double> result = new LinkedHashMap<>();
        root.forEach((v, block) -> result.put(v, xs.get(block)));
        return result;
    }

    /** Returns the blocks, each after all the blocks before it; the block graph has no cycles. */
    private static List<String> topologicalOrder(
            Map<String, Map<String, Double>> before, Map<String, Map<String, Double>> after) {
        Map<String, Integer> waiting = new HashMap<>();
        Deque<String> ready = new ArrayDeque<>();
        before.forEach((block, previous) -> {
            waiting.put(block, previous.size());
            if (previous.isEmpty()) {
                ready.add(block);
            }
        });
        List<String> sorted = new ArrayList<>();
        while (!ready.isEmpty()) {
            String block = ready.remove();
            sorted.add(block);
            for (String next : after.get(block).keySet()) {
                if (waiting.merge(next, -1, Integer::sum) == 0) {
                    ready.add(next);
                }
            }
        }
        if (sorted.size() != before.size()) {
            throw new IllegalStateException("blocks of an alignment cross");
        }
        return sorted;
    }

    /** Returns the least distance between the centers of two neighbors in a layer. */
    private static double separation(
            DagreGraph<NodeData, EdgeData> graph, String u, String v, double nodeSeparation) {
        NodeData first = graph.nodeAttributes(u);
        NodeData second = graph.nodeAttributes(v);
        return first.width / 2 + margin(first, nodeSeparation) + margin(second, nodeSeparation) + second.width / 2;
    }

    private static double margin(NodeData node, double nodeSeparation) {
        return (node.dummy == Dummy.NONE ? nodeSeparation : EDGE_SEPARATION) / 2;
    }

    /** Returns the first of the alignments that spans the least, node widths included. */
    private static Map<String, Double> smallestWidth(
            DagreGraph<NodeData, EdgeData> graph, Map<String, Map<String, Double>> coordinates) {
        Map<String, Double> smallest = Map.of();
        double width = Double.POSITIVE_INFINITY;
        for (Map<String, Double> xs : coordinates.values()) {
            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            for (Map.Entry<String, Double> node : xs.entrySet()) {
                double half = graph.nodeAttributes(node.getKey()).width / 2;
                min = Math.min(min, node.getValue() - half);
                max = Math.max(max, node.getValue() + half);
            }
            if (max - min < width) {
                width = max - min;
                smallest = xs;
            }
        }
        return smallest;
    }

    /**
     * Shifts each left biased alignment to start, and each right biased one to end, where the
     * target alignment does.
     */
    private static void alignCoordinates(
            Map<String, Map<String, Double>> coordinates, Map<String, Double> target) {
        DoubleSummaryStatistics bounds = bounds(target);
        coordinates.forEach((name, xs) -> {
            DoubleSummaryStatistics own = bounds(xs);
            double delta = name.endsWith("r")
                    ? bounds.getMax() - own.getMax()
                    : bounds.getMin() - own.getMin();
            xs.replaceAll((id, x) -> x + delta);
        });
    }

    private static DoubleSummaryStatistics bounds(Map<String, Double> xs) {
        return xs.values().stream().mapToDouble(Double::doubleValue).summaryStatistics();
    }

    /** Gives each node the mean of the two middle ones of its four coordinates. */
    private static void balance(
            DagreGraph<NodeData, EdgeData> graph, Map<String, Map<String, Double>> coordinates) {
        List<Map<String, Double>> all = List.copyOf(coordinates.values());
        for (String id : all.get(0).keySet()) {
            double[] xs = all.stream().mapToDouble(map -> map.get(id)).toArray();
            Arrays.sort(xs);
            graph.nodeAttributes(id).x = (xs[1] + xs[2]) / 2;
        }
    }
}
