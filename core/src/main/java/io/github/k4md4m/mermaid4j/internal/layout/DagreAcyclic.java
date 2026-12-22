// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The first steps of the dagre layout, following {@code dagre/layout.js} and {@code
 * dagre/acyclic.js} of dagre-d3-es 7.0.14: making room for edge labels and making the graph acyclic
 * by reversing the back edges of a depth-first search. Self edges must be removed beforehand.
 */
final class DagreAcyclic {

    private DagreAcyclic() {}

    /**
     * Doubles the minimum length of every edge, which leaves a rank in the middle of each edge for
     * its label. Labels are always centered on their edge, as Mermaid requests them.
     *
     * @return the rank separation to use from now on, half of the given one
     */
    static <N> double makeSpaceForEdgeLabels(DagreGraph<N, EdgeData> graph, double ranksep) {
        for (Edge edge : graph.edges()) {
            graph.edgeAttributes(edge).minlen *= 2;
        }
        return ranksep / 2;
    }

    /** Reverses the edges that close a cycle; each keeps its attributes under a new name. */
    static <N> void run(DagreGraph<N, EdgeData> graph) {
        // A new name may be one that the caller gave to an edge running the other way.
        Set<Edge> taken = new HashSet<>(graph.edges());
        for (Edge edge : backEdges(graph)) {
            EdgeData data = graph.edgeAttributes(edge);
            graph.removeEdge(edge);
            data.reversed = true;
            data.forwardName = edge.name();
            String name = graph.newId("rev");
            while (taken.contains(new Edge(edge.w(), edge.v(), name))) {
                name = graph.newId("rev");
            }
            graph.setEdge(edge.w(), edge.v(), name, data);
        }
    }

    /** Restores the direction and name of the reversed edges and reverses their points. */
    static <N> void undo(DagreGraph<N, EdgeData> graph) {
        for (Edge edge : graph.edges()) {
            EdgeData data = graph.edgeAttributes(edge);
            if (data.reversed) {
                graph.removeEdge(edge);
                Collections.reverse(data.points);
                graph.setEdge(edge.w(), edge.v(), data.forwardName, data);
                data.reversed = false;
                data.forwardName = "";
            }
        }
    }

    /** Returns the edges that lead back to a node on the path of a depth-first search. */
    private static <N> List<Edge> backEdges(DagreGraph<N, EdgeData> graph) {
        List<Edge> back = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        Set<String> onPath = new HashSet<>();
        // An explicit stack, as the path may be as long as the graph.
        Deque<Map.Entry<String, Iterator<Edge>>> path = new ArrayDeque<>();
        for (String root : graph.nodeIds()) {
            if (!visited.add(root)) {
                continue;
            }
            onPath.add(root);
            path.push(Map.entry(root, graph.outEdges(root).iterator()));
            while (!path.isEmpty()) {
                Iterator<Edge> edges = path.peek().getValue();
                if (!edges.hasNext()) {
                    onPath.remove(path.pop().getKey());
                    continue;
                }
                Edge edge = edges.next();
                if (onPath.contains(edge.w())) {
                    back.add(edge);
                } else if (visited.add(edge.w())) {
                    onPath.add(edge.w());
                    path.push(Map.entry(edge.w(), graph.outEdges(edge.w()).iterator()));
                }
            }
        }
        return back;
    }
}
