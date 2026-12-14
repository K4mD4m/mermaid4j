// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ranks the units of a flowchart, where a unit is an outermost subgraph or a node outside every subgraph.
 *
 * <p>Edges are lifted to unit level; edges inside one unit are dropped. Rank is the longest path over the lifted
 * edges, ignoring every edge that would close a cycle when edges are taken in declaration order.
 */
final class ClusterGraph {

    private ClusterGraph() {
    }

    /**
     * Ranks the units of the flowchart.
     *
     * @param chart the parsed flowchart
     * @return unit id (outermost subgraph id or free node id) to rank starting at 0
     */
    static Map<String, Integer> rank(Flowchart chart) {
        Map<String, String> unitOf = unitOf(chart);
        Map<String, Set<String>> successors = new LinkedHashMap<>();
        for (String unit : new LinkedHashSet<>(unitOf.values())) {
            successors.put(unit, new LinkedHashSet<>());
        }
        for (FlowEdge edge : chart.edges()) {
            String from = unitOf.getOrDefault(edge.from(), edge.from());
            String to = unitOf.getOrDefault(edge.to(), edge.to());
            successors.computeIfAbsent(from, k -> new LinkedHashSet<>());
            successors.computeIfAbsent(to, k -> new LinkedHashSet<>());
            if (!from.equals(to) && !reaches(successors, to, from)) {
                successors.get(from).add(to);
            }
        }
        return longestPaths(successors);
    }

    /** Maps every node and subgraph id to its unit; subgraph ids come first so nesting resolves outward. */
    private static Map<String, String> unitOf(Flowchart chart) {
        Set<String> nested = new HashSet<>();
        Set<String> subIds = new HashSet<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            subIds.add(sub.id());
        }
        for (FlowSubgraph sub : chart.subgraphs()) {
            for (String member : sub.members()) {
                if (subIds.contains(member)) {
                    nested.add(member);
                }
            }
        }
        Map<String, String> unitOf = new LinkedHashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (!nested.contains(sub.id())) {
                claim(sub, sub.id(), chart, unitOf, new HashSet<>());
            }
        }
        for (FlowNode node : chart.nodes()) {
            unitOf.putIfAbsent(node.id(), node.id());
        }
        return unitOf;
    }

    private static void claim(FlowSubgraph sub, String unit, Flowchart chart, Map<String, String> unitOf,
            Set<String> visiting) {
        if (!visiting.add(sub.id())) {
            return;
        }
        unitOf.putIfAbsent(sub.id(), unit);
        for (String member : sub.members()) {
            unitOf.putIfAbsent(member, unit);
            for (FlowSubgraph child : chart.subgraphs()) {
                if (child.id().equals(member)) {
                    claim(child, unit, chart, unitOf, visiting);
                }
            }
        }
    }

    private static boolean reaches(Map<String, Set<String>> successors, String start, String target) {
        Set<String> seen = new HashSet<>();
        List<String> todo = new ArrayList<>();
        todo.add(start);
        while (!todo.isEmpty()) {
            String current = todo.remove(todo.size() - 1);
            if (current.equals(target)) {
                return true;
            }
            if (seen.add(current)) {
                todo.addAll(successors.getOrDefault(current, Set.of()));
            }
        }
        return false;
    }

    private static Map<String, Integer> longestPaths(Map<String, Set<String>> successors) {
        Map<String, Integer> rank = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();
        for (String unit : successors.keySet()) {
            rank.put(unit, 0);
            inDegree.putIfAbsent(unit, 0);
            for (String next : successors.get(unit)) {
                inDegree.merge(next, 1, Integer::sum);
            }
        }
        List<String> ready = new ArrayList<>();
        for (String unit : successors.keySet()) {
            if (inDegree.get(unit) == 0) {
                ready.add(unit);
            }
        }
        for (int i = 0; i < ready.size(); i++) {
            String unit = ready.get(i);
            for (String next : successors.get(unit)) {
                rank.merge(next, rank.get(unit) + 1, Math::max);
                if (inDegree.merge(next, -1, Integer::sum) == 0) {
                    ready.add(next);
                }
            }
        }
        return rank;
    }
}
