// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DagreInputTest {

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

    private static Optional<DagreGraph<DagreAttributes.NodeData, DagreAttributes.EdgeData>> input(String source) {
        return DagreInput.of(FlowchartParser.parse(source));
    }

    @Test
    void addsSubgraphsInReverseOrderBeforeNodes() {
        var graph = input(CHART).orElseThrow();

        assertEquals(List.of("Storage", "Services", "Client", "UI", "Cache", "API", "Auth", "Orders", "DB"),
                graph.nodeIds());
    }

    @Test
    void takesParentsFromSubgraphMembers() {
        var graph = input(CHART).orElseThrow();

        assertEquals(List.of("UI", "Cache"), graph.children("Client"));
        assertEquals(List.of("API", "Auth", "Orders"), graph.children("Services"));
        assertEquals(List.of("DB"), graph.children("Storage"));
        assertEquals(List.of("Storage", "Services", "Client"), graph.roots());
    }

    @Test
    void sizesNodesForTheClassicLook() {
        var graph = input(CHART).orElseThrow();

        assertEquals(180, graph.nodeAttributes("UI").width, 0.001);
        assertEquals(54, graph.nodeAttributes("UI").height, 0.001);
        assertEquals(135, graph.nodeAttributes("Cache").width, 0.001);
        assertEquals(77.9423, graph.nodeAttributes("Cache").height, 0.001);
    }

    @Test
    void measuresEdgeLabelsAndNamesEdgesByTheirIds() {
        var chart = FlowchartParser.parse(CHART);
        var graph = DagreInput.of(chart).orElseThrow();

        for (var edge : chart.edges()) {
            var data = graph.edgeAttributes(new DagreGraph.Edge(edge.from(), edge.to(), edge.id()));
            boolean labelled = edge.from().equals("Auth");
            assertEquals(labelled ? 39.140625 : 0, data.labelWidth);
            assertEquals(labelled ? 24 : 0, data.labelHeight);
            assertEquals(1, data.minlen);
            assertEquals(1, data.weight);
        }
        assertEquals(6, graph.edges().size());
    }

    @Test
    void takesMinimumRankLengthFromEdgeLength() {
        var chart = FlowchartParser.parse("flowchart LR\na --> b\nb ---> c\nc ----> d\n");
        var graph = DagreInput.of(chart).orElseThrow();

        List<Integer> lengths = chart.edges().stream()
                .map(e -> graph.edgeAttributes(new DagreGraph.Edge(e.from(), e.to(), e.id())).minlen)
                .toList();
        assertEquals(List.of(1, 2, 3), lengths);
    }

    @Test
    void rejectsSubgraphThatIsNotCrossed() {
        assertTrue(input("flowchart LR\nsubgraph S\n a --> b\nend\n").isEmpty());
    }

    @Test
    void rejectsEmptySubgraph() {
        assertTrue(input("flowchart LR\nsubgraph S\nend\na --> b\n").isEmpty());
    }

    @Test
    void rejectsCollapsedSubgraph() {
        assertTrue(input("flowchart LR\nsubgraph S\n a\nend\na --> b\nS@{ view: collapsed }\n").isEmpty());
    }

    @Test
    void rejectsSubgraphWithItsOwnDirection() {
        assertTrue(input("flowchart LR\nsubgraph S\n direction TB\n a\nend\na --> b\n").isEmpty());
    }

    @Test
    void rejectsEdgeThatEndsAtSubgraph() {
        assertTrue(input("flowchart LR\nsubgraph S\n a\nend\na --> b\nb --> S\n").isEmpty());
    }

    @Test
    void rejectsSelfLoop() {
        assertTrue(input("flowchart LR\na --> a\n").isEmpty());
    }

    @Test
    void nestsSubgraphsThatMentionEachOtherUnderTheLaterOne() {
        var graph = input("""
                flowchart LR
                subgraph B
                  x
                end
                subgraph A
                  subgraph B
                  end
                end
                subgraph B
                  subgraph A
                  end
                end
                x --> y
                """).orElseThrow();

        assertEquals(List.of("B"), graph.children("A"));
        assertEquals(List.of("x"), graph.children("B"));
        assertEquals(List.of("A", "y"), graph.roots());
    }

    @Test
    void measuresEntityCodesDecodedInMarkdownEdgeLabels() {
        String head = "---\nconfig:\n  look: classic\n  layout: dagre\n---\nflowchart LR\n  A -->|\"`";
        var coded = input(head + "x #35;#35;#35; y`\"| B").orElseThrow();
        var plain = input(head + "x ### y`\"| B").orElseThrow();

        var codedEdge = coded.edgeAttributes(coded.edges().get(0));
        var plainEdge = plain.edgeAttributes(plain.edges().get(0));

        assertEquals(plainEdge.labelWidth, codedEdge.labelWidth, 0.001);
        assertEquals(plainEdge.labelHeight, codedEdge.labelHeight, 0.001);
    }
}
