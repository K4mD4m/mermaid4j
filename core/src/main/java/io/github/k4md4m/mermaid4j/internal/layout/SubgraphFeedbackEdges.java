// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the edges that close a cycle only because a subgraph is laid out as one node.
 *
 * <p>Each edge is looked at on the graph of its lowest common subgraph, with every subgraph below it
 * collapsed to a single node. A depth-first search from the sources, in declaration order, flags an edge
 * that points at a node still on the stack, but only when one of its ends is a collapsed subgraph; a
 * cycle between plain nodes is left to the layout's own cycle breaking. Mermaid's ELK layout lays the
 * flagged edges out reversed.
 */
final class SubgraphFeedbackEdges {

    private static final String ROOT = "";

    private SubgraphFeedbackEdges() {
    }

    /** One edge as seen on the graph of its lowest common subgraph. */
    private record LevelEdge(int index, String from, String to, boolean collapsed) {
    }

    /**
     * Computes the feedback flags of a chart.
     *
     * @param chart the flowchart
     * @return one flag per edge, in declaration order, true where the edge is a feedback edge
     */
    static boolean[] find(Flowchart chart) {
        Map<String, String> parent = parents(chart);
        List<FlowEdge> edges = chart.edges();
        boolean[] flags = new boolean[edges.size()];
        Map<String, List<LevelEdge>> levels = new LinkedHashMap<>();
        for (int i = 0; i < edges.size(); i++) {
            String source = edges.get(i).from();
            String target = edges.get(i).to();
            if (source.equals(target)) {
                continue;
            }
            String ancestor = commonAncestor(source, target, parent);
            if (ancestor.equals(source) || ancestor.equals(target)) {
                continue;
            }
            String from = childOnPath(source, ancestor, parent);
            String to = childOnPath(target, ancestor, parent);
            boolean collapsed = !from.equals(source) || !to.equals(target);
            levels.computeIfAbsent(ancestor, k -> new ArrayList<>()).add(new LevelEdge(i, from, to, collapsed));
        }
        for (List<LevelEdge> level : levels.values()) {
            flagLevel(level, flags);
        }
        return flags;
    }

    private static Map<String, String> parents(Flowchart chart) {
        Map<String, String> parent = new HashMap<>();
        for (FlowSubgraph subgraph : chart.subgraphs()) {
            for (String member : subgraph.members()) {
                parent.putIfAbsent(member, subgraph.id());
            }
        }
        return parent;
    }

    private static String parentOf(String id, Map<String, String> parent) {
        return parent.getOrDefault(id, ROOT);
    }

    private static String commonAncestor(String a, String b, Map<String, String> parent) {
        Set<String> visited = new HashSet<>();
        String current = a;
        while (!current.equals(ROOT) && visited.add(current)) {
            if (current.equals(b)) {
                return current;
            }
            current = parentOf(current, parent);
        }
        current = b;
        Set<String> seen = new HashSet<>();
        while (!current.equals(ROOT) && seen.add(current)) {
            if (visited.contains(current)) {
                return current;
            }
            current = parentOf(current, parent);
        }
        return ROOT;
    }

    private static String childOnPath(String id, String ancestor, Map<String, String> parent) {
        String current = id;
        while (!parentOf(current, parent).equals(ancestor)) {
            current = parentOf(current, parent);
        }
        return current;
    }

    private static void flagLevel(List<LevelEdge> level, boolean[] flags) {
        Map<String, List<LevelEdge>> successors = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();
        for (LevelEdge edge : level) {
            successors.computeIfAbsent(edge.from(), k -> new ArrayList<>());
            successors.computeIfAbsent(edge.to(), k -> new ArrayList<>());
            inDegree.putIfAbsent(edge.from(), 0);
            inDegree.merge(edge.to(), 1, Integer::sum);
        }
        for (LevelEdge edge : level) {
            successors.get(edge.from()).add(edge);
        }
        List<String> roots = new ArrayList<>();
        for (String node : successors.keySet()) {
            if (inDegree.get(node) == 0) {
                roots.add(node);
            }
        }
        roots.addAll(successors.keySet());
        Map<String, Boolean> onStack = new HashMap<>();
        for (String root : roots) {
            if (!onStack.containsKey(root)) {
                search(root, successors, onStack, flags);
            }
        }
    }

    private static void search(String root, Map<String, List<LevelEdge>> successors,
            Map<String, Boolean> onStack, boolean[] flags) {
        Deque<String> nodes = new ArrayDeque<>();
        Deque<Integer> next = new ArrayDeque<>();
        onStack.put(root, true);
        nodes.push(root);
        next.push(0);
        while (!nodes.isEmpty()) {
            String node = nodes.peek();
            int position = next.pop();
            List<LevelEdge> out = successors.get(node);
            if (position >= out.size()) {
                onStack.put(node, false);
                nodes.pop();
                continue;
            }
            next.push(position + 1);
            LevelEdge edge = out.get(position);
            Boolean state = onStack.get(edge.to());
            if (state == null) {
                onStack.put(edge.to(), true);
                nodes.push(edge.to());
                next.push(0);
            } else if (state) {
                flags[edge.index()] = edge.collapsed();
            }
        }
    }
}
