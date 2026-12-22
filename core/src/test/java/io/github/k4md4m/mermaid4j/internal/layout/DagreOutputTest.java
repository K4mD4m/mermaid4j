// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DagreOutputTest {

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

    private final Flowchart chart = FlowchartParser.parse(CHART);

    /** The docs-008 graph with the positions that dagre gives it. */
    private DagreGraph<NodeData, EdgeData> positioned() {
        DagreGraph<NodeData, EdgeData> graph = DagreInput.of(chart).orElseThrow();
        place(graph, "Client", 250.5, 113.47115, 485, 210.9423);
        place(graph, "Services", 505.5, 352.9423, 485, 228);
        place(graph, "Storage", 890.5, 404.9423, 185, 147.9423);
        center(graph, "UI", 123, 156.9423);
        center(graph, "Cache", 378, 81.9712);
        center(graph, "API", 378, 404.9423);
        center(graph, "Auth", 633, 300.9423);
        center(graph, "Orders", 633, 404.9423);
        center(graph, "DB", 890.5, 404.9423);
        route(graph, 0, new Point(213, 181.203), new Point(363.69, 377.94));
        route(graph, 1, new Point(164.42, 129.94), new Point(310.5, 81.97));
        route(graph, 2, new Point(428.08, 377.94), new Point(559.07, 327.94));
        route(graph, 3, new Point(468, 404.94), new Point(543, 404.94));
        route(graph, 4, new Point(723, 404.94), new Point(823, 404.94));
        route(graph, 5, new Point(543, 284.51), new Point(213, 165.55));
        edge(graph, 5).labelPosition = Optional.of(new Point(378, 167.9423));
        return graph;
    }

    private static void center(DagreGraph<NodeData, EdgeData> graph, String id, double x, double y) {
        graph.nodeAttributes(id).x = x;
        graph.nodeAttributes(id).y = y;
    }

    private static void place(DagreGraph<NodeData, EdgeData> graph, String id, double x, double y, double width,
            double height) {
        center(graph, id, x, y);
        graph.nodeAttributes(id).width = width;
        graph.nodeAttributes(id).height = height;
    }

    private EdgeData edge(DagreGraph<NodeData, EdgeData> graph, int index) {
        var edge = chart.edges().get(index);
        return graph.edgeAttributes(new DagreGraph.Edge(edge.from(), edge.to(), edge.id()));
    }

    private void route(DagreGraph<NodeData, EdgeData> graph, int index, Point... points) {
        edge(graph, index).points.addAll(List.of(points));
    }

    @Test
    void mapsNodesWithoutCylinderCaps() {
        List<NodeBox> nodes = DagreOutput.of(chart, positioned()).nodes();

        assertEquals(List.of("UI", "Cache", "API", "Auth", "Orders", "DB"),
                nodes.stream().map(NodeBox::id).toList());
        assertBox(nodes.get(0), 123, 156.9423, 180, 54);
        assertBox(nodes.get(1), 378, 81.9712, 135, 51.9808);
    }

    @Test
    void mapsEdgesWithLabelPositions() {
        List<EdgeRoute> edges = DagreOutput.of(chart, positioned()).edges();

        assertEquals(6, edges.size());
        assertEquals(new Point(468, 404.94), edges.get(3).points().get(0));
        assertEquals(505.5, edges.get(3).label().x(), 0.01);
        assertEquals(0, edges.get(3).labelWidth());
        assertEquals(new Point(378, 167.9423), edges.get(5).label());
        assertEquals(39.140625, edges.get(5).labelWidth(), 0.01);
        assertEquals(24, edges.get(5).labelHeight(), 0.01);
    }

    @Test
    void mapsClustersInSubgraphOrder() {
        List<ClusterBox> clusters = DagreOutput.of(chart, positioned()).clusters();

        assertCluster(clusters.get(0), "Client", 8, 8, 485, 210.9423, 40.90625);
        assertCluster(clusters.get(1), "Services", 263, 238.9423, 485, 228, 61.359375);
        assertCluster(clusters.get(2), "Storage", 798, 330.9712, 185, 147.9423, 56.046875);
    }

    @Test
    void boundsTheContentWithoutMargins() {
        Layout layout = DagreOutput.of(chart, positioned());

        assertEquals(8, layout.x(), 0.01);
        assertEquals(8, layout.y(), 0.01);
        assertEquals(975, layout.width(), 0.01);
        assertEquals(470.9135, layout.height(), 0.01);
    }

    private static void assertBox(NodeBox box, double cx, double cy, double width, double height) {
        assertEquals(cx, box.cx(), 0.01);
        assertEquals(cy, box.cy(), 0.01);
        assertEquals(width, box.width(), 0.01);
        assertEquals(height, box.height(), 0.01);
        assertEquals(120, box.labelWidth(), 0.01);
        assertEquals(24, box.labelHeight(), 0.01);
    }

    private static void assertCluster(ClusterBox box, String id, double x, double y, double width, double height,
            double titleWidth) {
        assertEquals(id, box.id());
        assertEquals(x, box.x(), 0.01);
        assertEquals(y, box.y(), 0.01);
        assertEquals(width, box.width(), 0.01);
        assertEquals(height, box.height(), 0.01);
        assertEquals(titleWidth, box.titleWidth(), 0.01);
        assertEquals(24, box.titleHeight(), 0.01);
    }
}
