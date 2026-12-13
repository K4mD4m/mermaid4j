// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Tells which subgraphs are crossed by edges that join a member to a node outside the subgraph. */
final class SubgraphBoundaries {

    private SubgraphBoundaries() {
    }

    /**
     * Classifies every subgraph of the flowchart.
     *
     * <p>A subgraph is crossed when some edge joins one of its members (at any nesting depth, including nested
     * subgraph ids) to an id outside it. An edge that has the subgraph id itself as an end is ignored.
     *
     * @param chart the parsed flowchart
     * @return subgraph id to {@code true} when crossed, {@code false} when self-contained, in declaration order
     */
    static Map<String, Boolean> crossed(Flowchart chart) {
        Map<String, FlowSubgraph> byId = new HashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            byId.put(sub.id(), sub);
        }
        Map<String, Boolean> result = new LinkedHashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            Set<String> inside = descendants(sub, byId);
            result.put(sub.id(), isCrossed(sub.id(), inside, chart));
        }
        return result;
    }

    private static boolean isCrossed(String id, Set<String> inside, Flowchart chart) {
        for (FlowEdge edge : chart.edges()) {
            if (edge.from().equals(id) || edge.to().equals(id)) {
                continue;
            }
            if (inside.contains(edge.from()) != inside.contains(edge.to())) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> descendants(FlowSubgraph root, Map<String, FlowSubgraph> byId) {
        Set<String> seen = new HashSet<>();
        Deque<FlowSubgraph> todo = new ArrayDeque<>();
        todo.push(root);
        while (!todo.isEmpty()) {
            for (String member : todo.pop().members()) {
                if (seen.add(member) && byId.containsKey(member)) {
                    todo.push(byId.get(member));
                }
            }
        }
        return seen;
    }
}
