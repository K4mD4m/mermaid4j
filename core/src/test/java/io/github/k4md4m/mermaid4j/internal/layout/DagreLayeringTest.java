// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import java.util.List;
import org.junit.jupiter.api.Test;

class DagreLayeringTest {

    private static final String CHART = """
            ---
            config:
              look: classic
              layout: dagre
            ---
            flowchart LR
              subgraph Client
                UI[Web app]
                Cache[(Local cache)]
              end
              subgraph Services
                API[API gateway]
                Auth[Auth service]
                Orders[Order service]
              end
              subgraph Storage
                DB[(Orders DB)]
              end
              UI --> API
              UI --> Cache
              API --> Auth
              API --> Orders
              Orders --> DB
              Auth -. token .-> UI
            """;

    private static DagreGraph<NodeData, EdgeData> input(String source) {
        return DagreInput.of(FlowchartParser.parse(source)).orElseThrow();
    }

    @Test
    void ranksNodesAndHalvesRankSeparation() {
        var graph = input(CHART);

        var layering = DagreLayering.run(graph, 50);

        assertEquals(25, layering.ranksep());
        assertEquals(13, layering.layers().size());
        assertEquals(1, graph.nodeAttributes("UI").rank);
        assertEquals(4, graph.nodeAttributes("Cache").rank);
        assertEquals(4, graph.nodeAttributes("API").rank);
        assertEquals(7, graph.nodeAttributes("Auth").rank);
        assertEquals(7, graph.nodeAttributes("Orders").rank);
        assertEquals(11, graph.nodeAttributes("DB").rank);
    }

    @Test
    void ordersLayersWithinSubgraphBorders() {
        var graph = input(CHART);

        var layering = DagreLayering.run(graph, 50);

        var client = layering.borders().get("Client");
        var services = layering.borders().get("Services");
        List<String> fourth = layering.layers().get(4);
        assertEquals(7, fourth.size());
        assertTrue(client.left().contains(fourth.get(0)));
        assertEquals("Cache", fourth.get(1));
        assertEquals(Dummy.EDGE_LABEL, graph.nodeAttributes(fourth.get(2)).dummy);
        assertTrue(client.right().contains(fourth.get(3)));
        assertTrue(services.left().contains(fourth.get(4)));
        assertEquals("API", fourth.get(5));
        assertTrue(services.right().contains(fourth.get(6)));
        List<String> seventh = layering.layers().get(7);
        assertTrue(seventh.indexOf("Auth") < seventh.indexOf("Orders"));
    }

    @Test
    void laysOutChartWithoutSubgraphs() {
        var layering = DagreLayering.run(input("flowchart LR\na --> b\nb --> c\na --> c\n"), 50);

        assertEquals(5, layering.layers().size());
        assertEquals(List.of("a"), layering.layers().get(0));
        assertEquals(List.of("c"), layering.layers().get(4));
        assertEquals(1, layering.chains().stream().filter(c -> c.dummies().size() == 3).count());
        assertTrue(layering.borders().isEmpty());
    }

    @Test
    void laysOutSingleNode() {
        var layering = DagreLayering.run(input("flowchart LR\na\n"), 50);

        assertEquals(List.of(List.of("a")), layering.layers());
        assertTrue(layering.chains().isEmpty());
    }

    @Test
    void throwsBeforeAddingDummiesAboveLimit() {
        var graph = input("flowchart LR\na --> b\n");
        graph.edgeAttributes(graph.edges().get(0)).minlen = DagreLayering.MAX_DUMMY_NODES;

        assertThrows(LimitException.class, () -> DagreLayering.run(graph, 50));

        assertEquals(List.of("a", "b"), graph.nodeIds());
    }
}
