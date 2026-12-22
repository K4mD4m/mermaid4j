// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.layout.DagreGraph.Edge;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DagreGraphTest {

    private static DagreGraph<String, String> graph(String... ids) {
        DagreGraph<String, String> graph = new DagreGraph<>();
        for (String id : ids) {
            graph.setNode(id, id);
        }
        return graph;
    }

    @Test
    void iteratesArrayIndicesFirstInNumericOrder() {
        var graph = graph("b", "10", "a", "2", "t", "01", "4294967295");
        for (String id : List.of("b", "10", "a", "2")) {
            graph.setEdge(id, "t", "e", "");
            graph.setParent(id, "t");
        }

        assertEquals(List.of("2", "10", "b", "a", "t", "01", "4294967295"), graph.nodeIds());
        assertEquals(List.of("2", "10", "b", "a"), graph.predecessors("t"));
        assertEquals(List.of("2", "10", "b", "a"), graph.children("t"));
        assertEquals("b", graph.inEdges("t").get(0).v());
    }

    @Test
    void keepsParallelEdgesApartByName() {
        var graph = graph("a", "b");
        graph.setEdge("a", "b", "x", "first");
        graph.setEdge("a", "b", "y", "second");
        graph.setEdge("a", "b", "x", "replaced");
        Edge x = new Edge("a", "b", "x");
        Edge y = new Edge("a", "b", "y");

        assertEquals(List.of(x, y), graph.outEdges("a"));
        assertEquals("replaced", graph.edgeAttributes(x));
        graph.removeEdge(x);
        assertEquals(List.of("a"), graph.predecessors("b"));
        graph.removeEdge(y);
        assertEquals(List.of(), graph.predecessors("b"));
    }

    @Test
    void removesNodeWithEdgesAndChildren() {
        var graph = graph("outer", "group", "a", "b");
        graph.setParent("group", "outer");
        graph.setParent("a", "group");
        graph.setEdge("group", "b", "out", "");
        graph.setEdge("b", "group", "in", "");
        graph.setEdge("group", "group", "self", "");

        graph.removeNode("group");

        assertEquals(List.of("outer", "a", "b"), graph.nodeIds());
        assertEquals(List.of("outer", "b", "a"), graph.roots());
        assertEquals(Optional.empty(), graph.parent("a"));
        assertEquals(List.of(), graph.children("outer"));
        assertEquals(List.of(), graph.edges());
    }

    @Test
    void generatesUnusedIdsPerGraph() {
        var graph = graph("_d1");

        assertEquals("_d2", graph.newId("_d"));
        assertEquals("_b3", graph.newId("_b"));
        assertEquals("_d1", graph().newId("_d"));
    }

    @Test
    void holdsDocs008Graph() {
        var graph =
                graph("Storage", "Services", "Client", "UI", "Cache", "API", "Auth", "Orders", "DB");
        graph.setParent("UI", "Client");
        graph.setParent("Cache", "Client");
        graph.setParent("API", "Services");
        graph.setParent("Auth", "Services");
        graph.setParent("Orders", "Services");
        graph.setParent("DB", "Storage");
        for (String edge : "UI-API UI-Cache API-Auth API-Orders Orders-DB Auth-UI".split(" ")) {
            String[] ends = edge.split("-");
            graph.setEdge(ends[0], ends[1], "L_" + ends[0] + "_" + ends[1], "");
        }

        assertEquals(List.of("Storage", "Services", "Client"), graph.roots());
        assertEquals(List.of("API", "Auth", "Orders"), graph.children("Services"));
        assertEquals(6, graph.edges().size());
        assertEquals(List.of("API", "Cache"), graph.successors("UI"));
        assertEquals(List.of("Auth"), graph.predecessors("UI"));
        assertEquals(List.of("Storage", "Services", "Client"), graph.sources());
    }
}
