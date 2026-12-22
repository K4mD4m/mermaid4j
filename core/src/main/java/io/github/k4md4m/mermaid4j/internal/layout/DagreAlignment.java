// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The first part of the coordinate assignment of Brandes and Köpf as done by {@code
 * dagre/position/bk.js}: marking the segments that must not be aligned and joining nodes of
 * neighboring layers into vertical blocks.
 *
 * <p>The layers must be ordered: the {@code order} of each node is its index in its layer, and the
 * edges lead from one layer to the next one.
 */
final class DagreAlignment {

    private DagreAlignment() {}

    /** Two nodes whose connecting segment must not be part of a block, in either order. */
    record Conflict(String first, String second) implements Comparable<Conflict> {

        Conflict {
            if (first.compareTo(second) > 0) {
                String swap = first;
                first = second;
                second = swap;
            }
        }

        @Override
        public int compareTo(Conflict other) {
            int result = first.compareTo(other.first);
            return result != 0 ? result : second.compareTo(other.second);
        }
    }

    /**
     * The blocks of one alignment: {@code root} maps each node to the first node of its block,
     * {@code align} to the next node of its block, the last one back to the root.
     */
    record Alignment(Map<String, String> root, Map<String, String> align) {}

    /** Returns the segments that cross an inner segment, one between two dummy nodes. */
    static Set<Conflict> findType1Conflicts(
            DagreGraph<NodeData, EdgeData> graph, List<List<String>> layers) {
        Set<Conflict> conflicts = new LinkedHashSet<>();
        for (int i = 1; i < layers.size(); i++) {
            List<String> layer = layers.get(i);
            // The upper ends of the last two inner segments bound the segments in between.
            int left = 0;
            int scanned = 0;
            for (int j = 0; j < layer.size(); j++) {
                Optional<String> inner = innerSegmentTail(graph, layer.get(j));
                if (inner.isEmpty() && j < layer.size() - 1) {
                    continue;
                }
                int right = inner.map(id -> graph.nodeAttributes(id).order)
                        .orElse(layers.get(i - 1).size());
                for (; scanned <= j; scanned++) {
                    String v = layer.get(scanned);
                    for (String u : graph.predecessors(v)) {
                        NodeData tail = graph.nodeAttributes(u);
                        if ((tail.order < left || right < tail.order)
                                && !(isDummy(graph, u) && isDummy(graph, v))) {
                            conflicts.add(new Conflict(u, v));
                        }
                    }
                }
                left = right;
            }
        }
        return conflicts;
    }

    /** Returns the segments between dummy nodes that cross the side of a subgraph. */
    static Set<Conflict> findType2Conflicts(
            DagreGraph<NodeData, EdgeData> graph, List<List<String>> layers) {
        Set<Conflict> conflicts = new LinkedHashSet<>();
        for (int i = 1; i < layers.size(); i++) {
            List<String> south = layers.get(i);
            int northSize = layers.get(i - 1).size();
            int previous = -1;
            // dagre scans the rest of the layer again after every border; the largest position of
            // the borders passed so far gives the same result in one pass.
            int furthest = -1;
            int scanned = 0;
            for (int j = 0; j < south.size(); j++) {
                String v = south.get(j);
                List<String> above = graph.predecessors(v);
                if (graph.nodeAttributes(v).dummy == Dummy.BORDER && !above.isEmpty()) {
                    int next = graph.nodeAttributes(above.get(0)).order;
                    for (; scanned < j; scanned++) {
                        addCrossing(graph, south.get(scanned), previous, next, conflicts);
                    }
                    previous = next;
                    furthest = Math.max(furthest, next);
                }
                addCrossing(graph, v, furthest, northSize, conflicts);
            }
        }
        return conflicts;
    }

    private static void addCrossing(
            DagreGraph<NodeData, EdgeData> graph,
            String v,
            int left,
            int right,
            Set<Conflict> conflicts) {
        if (!isDummy(graph, v)) {
            return;
        }
        for (String u : graph.predecessors(v)) {
            int order = graph.nodeAttributes(u).order;
            if (isDummy(graph, u) && (order < left || order > right)) {
                conflicts.add(new Conflict(u, v));
            }
        }
    }

    private static boolean isDummy(DagreGraph<NodeData, EdgeData> graph, String id) {
        return graph.nodeAttributes(id).dummy != Dummy.NONE;
    }

    private static Optional<String> innerSegmentTail(
            DagreGraph<NodeData, EdgeData> graph, String v) {
        if (isDummy(graph, v)) {
            for (String u : graph.predecessors(v)) {
                if (isDummy(graph, u)) {
                    return Optional.of(u);
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Returns the four alignments {@code ul}, {@code ur}, {@code dl} and {@code dr}, in this order:
     * with the upper or lower neighbors, preferring the left or the right.
     */
    static Map<String, Alignment> alignments(
            DagreGraph<NodeData, EdgeData> graph,
            List<List<String>> layers,
            Set<Conflict> conflicts) {
        Map<String, Alignment> alignments = new LinkedHashMap<>();
        for (String vertical : List.of("u", "d")) {
            boolean up = vertical.equals("u");
            List<List<String>> downward = new ArrayList<>(layers);
            if (!up) {
                Collections.reverse(downward);
            }
            Function<String, List<String>> neighbors =
                    up ? graph::predecessors : graph::successors;
            alignments.put(vertical + "l", verticalAlignment(downward, conflicts, neighbors));
            List<List<String>> mirrored = new ArrayList<>();
            for (List<String> layer : downward) {
                List<String> reversed = new ArrayList<>(layer);
                Collections.reverse(reversed);
                mirrored.add(reversed);
            }
            alignments.put(vertical + "r", verticalAlignment(mirrored, conflicts, neighbors));
        }
        return alignments;
    }

    /**
     * Joins each node to the block of a median neighbor, unless their segment has a conflict or
     * would cross a block made earlier in the same layer.
     */
    static Alignment verticalAlignment(
            List<List<String>> layers,
            Set<Conflict> conflicts,
            Function<String, List<String>> neighbors) {
        Map<String, String> root = new LinkedHashMap<>();
        Map<String, String> align = new LinkedHashMap<>();
        Map<String, Integer> position = new HashMap<>();
        for (List<String> layer : layers) {
            for (int i = 0; i < layer.size(); i++) {
                String v = layer.get(i);
                root.put(v, v);
                align.put(v, v);
                position.put(v, i);
            }
        }
        for (List<String> layer : layers) {
            int previous = -1;
            for (String v : layer) {
                List<String> sorted = new ArrayList<>(neighbors.apply(v));
                if (sorted.isEmpty()) {
                    continue;
                }
                sorted.sort(Comparator.comparing(position::get));
                int last = sorted.size() / 2;
                for (int i = (sorted.size() - 1) / 2; i <= last; i++) {
                    String w = sorted.get(i);
                    if (align.get(v).equals(v)
                            && previous < position.get(w)
                            && !conflicts.contains(new Conflict(v, w))) {
                        align.put(w, v);
                        root.put(v, root.get(w));
                        align.put(v, root.get(w));
                        previous = position.get(w);
                    }
                }
            }
        }
        return new Alignment(root, align);
    }
}
