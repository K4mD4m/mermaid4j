// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The mutable, directed, compound multigraph used by the dagre layout. All returned lists are
 * copies, so the graph may be changed while iterating over them.
 *
 * <p>The layout depends on iteration order, which follows the JavaScript objects that dagre keeps
 * its graph in: ids that are array indices come first in numeric order, all others follow in
 * insertion order.
 *
 * @param <N> node attributes
 * @param <E> edge attributes
 */
final class DagreGraph<N, E> {

    private static final Pattern INTEGER = Pattern.compile("0|[1-9][0-9]{0,9}");
    private static final long MAX_INDEX = 0xFFFF_FFFEL;

    /** A directed edge; the name tells apart parallel edges. */
    record Edge(String v, String w, String name) {}

    private final Map<String, Node<N>> nodes = new LinkedHashMap<>();
    private final Set<String> roots = new LinkedHashSet<>();
    // An edge key is never an array index, so plain insertion order is enough.
    private final Map<Edge, E> edges = new LinkedHashMap<>();
    private int lastId;

    /** Adds a node without a parent, or replaces the attributes of an existing node. */
    void setNode(String id, N attributes) {
        Objects.requireNonNull(attributes);
        if (hasNode(id)) {
            node(id).attributes = attributes;
        } else {
            nodes.put(id, new Node<>(attributes));
            roots.add(id);
        }
    }

    boolean hasNode(String id) {
        return nodes.get(id) != null;
    }

    N nodeAttributes(String id) {
        return node(id).attributes;
    }

    List<String> nodeIds() {
        return keyOrder(nodes.keySet());
    }

    /** Returns an id, starting with the prefix, that no node of this graph has. */
    String newId(String prefix) {
        String id;
        do {
            id = prefix + ++lastId;
        } while (hasNode(id));
        return id;
    }

    /** Removes the node and its edges; its children are left without a parent. */
    void removeNode(String id) {
        Node<N> node = node(id);
        for (String child : keyOrder(node.children)) {
            node(child).parent = null;
            roots.add(child);
        }
        node.in.stream().toList().forEach(this::removeEdge);
        node.out.stream().toList().forEach(this::removeEdge);
        siblings(node).remove(id);
        nodes.remove(id);
    }

    /**
     * Makes the child the last child of the parent; the child must not be the parent or one of its
     * ancestors.
     */
    void setParent(String child, String parent) {
        Node<N> node = node(child);
        node(parent);
        siblings(node).remove(child);
        node.parent = parent;
        siblings(node).add(child);
    }

    Optional<String> parent(String id) {
        return Optional.ofNullable(node(id).parent);
    }

    List<String> children(String id) {
        return keyOrder(node(id).children);
    }

    List<String> roots() {
        return keyOrder(roots);
    }

    /** Adds an edge between existing nodes, or replaces the attributes of an existing edge. */
    void setEdge(String v, String w, String name, E attributes) {
        Objects.requireNonNull(attributes);
        Node<N> tail = node(v);
        Node<N> head = node(w);
        Edge edge = new Edge(v, w, Objects.requireNonNull(name));
        if (edges.put(edge, attributes) == null) {
            tail.out.add(edge);
            head.in.add(edge);
            tail.successors.merge(w, 1, Integer::sum);
            head.predecessors.merge(v, 1, Integer::sum);
        }
    }

    E edgeAttributes(Edge edge) {
        return Objects.requireNonNull(edges.get(edge), "no such edge");
    }

    List<Edge> edges() {
        return List.copyOf(edges.keySet());
    }

    void removeEdge(Edge edge) {
        if (edges.remove(edge) != null) {
            Node<N> tail = node(edge.v());
            Node<N> head = node(edge.w());
            tail.out.remove(edge);
            head.in.remove(edge);
            tail.successors.computeIfPresent(edge.w(), (id, n) -> n == 1 ? null : n - 1);
            head.predecessors.computeIfPresent(edge.v(), (id, n) -> n == 1 ? null : n - 1);
        }
    }

    List<Edge> inEdges(String id) {
        return List.copyOf(node(id).in);
    }

    List<Edge> outEdges(String id) {
        return List.copyOf(node(id).out);
    }

    List<String> predecessors(String id) {
        return keyOrder(node(id).predecessors.keySet());
    }

    List<String> successors(String id) {
        return keyOrder(node(id).successors.keySet());
    }

    /** Whether at least one edge leads from the first node to the second. */
    boolean hasSuccessor(String v, String w) {
        return node(v).successors.containsKey(w);
    }

    List<String> sources() {
        return nodeIds().stream().filter(id -> node(id).in.isEmpty()).toList();
    }

    private Node<N> node(String id) {
        Node<N> node = nodes.get(id);
        if (node == null) {
            throw new IllegalArgumentException("no such node: " + id);
        }
        return node;
    }

    private Set<String> siblings(Node<N> node) {
        return node.parent == null ? roots : node(node.parent).children;
    }

    private static List<String> keyOrder(Collection<String> ids) {
        // Most graphs have no id that is an array index, and the layout asks for this order very often.
        for (String id : ids) {
            if (arrayIndex(id) != Long.MAX_VALUE) {
                // The sort is stable, so ids that are not array indices keep their insertion order.
                return ids.stream().sorted(Comparator.comparingLong(DagreGraph::arrayIndex)).toList();
            }
        }
        return List.copyOf(ids);
    }

    private static long arrayIndex(String id) {
        if (id.isEmpty() || id.charAt(0) < '0' || id.charAt(0) > '9') {
            return Long.MAX_VALUE;
        }
        boolean digits = INTEGER.matcher(id).matches() && Long.parseLong(id) <= MAX_INDEX;
        return digits ? Long.parseLong(id) : Long.MAX_VALUE;
    }

    private static final class Node<N> {
        private N attributes;
        private String parent;
        private final Set<String> children = new LinkedHashSet<>();
        private final Set<Edge> in = new LinkedHashSet<>();
        private final Set<Edge> out = new LinkedHashSet<>();
        private final Map<String, Integer> predecessors = new LinkedHashMap<>();
        private final Map<String, Integer> successors = new LinkedHashMap<>();

        Node(N attributes) {
            this.attributes = attributes;
        }
    }
}
