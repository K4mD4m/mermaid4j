// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DagreLayoutTest {

    private static final String DAGRE = """
            ---
            config:
              layout: dagre
            ---
            """;

    private static final String CLASSIC = """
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

    private static Flowchart parse(String source) {
        return FlowchartParser.parse(source);
    }

    @Test
    void placesNodesAndSubgraphsAsDagreDoes() {
        Layout layout = DagreLayout.of(parse(CLASSIC)).orElseThrow();

        double[][] centers = {{123, 156.9423}, {378, 81.9712}, {378, 404.9423}, {633, 300.9423},
            {633, 404.9423}, {890.5, 404.9423}};
        for (int i = 0; i < centers.length; i++) {
            assertEquals(centers[i][0], layout.nodes().get(i).cx(), 0.01);
            assertEquals(centers[i][1], layout.nodes().get(i).cy(), 0.01);
        }
        double[][] boxes = {{8, 8, 485, 210.9423}, {263, 238.9423, 485, 228}, {798, 330.9712, 185, 147.9423}};
        for (int i = 0; i < boxes.length; i++) {
            ClusterBox box = layout.clusters().get(i);
            assertEquals(boxes[i][0], box.x(), 0.01);
            assertEquals(boxes[i][1], box.y(), 0.01);
            assertEquals(boxes[i][2], box.width(), 0.01);
            assertEquals(boxes[i][3], box.height(), 0.01);
        }
    }

    @Test
    void standsForkUprightInLeftToRightChart() {
        Layout layout = DagreLayout.of(parse(DAGRE + "flowchart LR\n  A --> F@{shape: fork}\n  F --> B"))
                .orElseThrow();

        NodeBox fork = layout.nodes().stream().filter(n -> n.id().equals("F")).findFirst().orElseThrow();
        assertEquals(10, fork.width());
        assertEquals(70, fork.height());
    }

    @ParameterizedTest
    @ValueSource(strings = {"TB", "BT", "RL"})
    void separatesNodesAndEdgesInEveryDirection(String direction) {
        Layout layout = DagreLayout.of(parse(DAGRE + "flowchart " + direction + """

                  subgraph S
                    a[Alpha]
                    b[(Beta)]
                  end
                  a --> b
                  b --> a
                  a --> c
                  a -->|yes| d
                  a --> d
                  c --> d
                  d --> a
                """)).orElseThrow();

        List<NodeBox> nodes = layout.nodes();
        for (int i = 0; i < nodes.size(); i++) {
            for (int j = i + 1; j < nodes.size(); j++) {
                NodeBox a = nodes.get(i);
                NodeBox b = nodes.get(j);
                assertTrue(Math.abs(a.cx() - b.cx()) >= (a.width() + b.width()) / 2
                        || Math.abs(a.cy() - b.cy()) >= (a.height() + b.height()) / 2, a.id() + " " + b.id());
            }
        }
        List<EdgeRoute> edges = layout.edges();
        assertEquals(7, edges.size());
        for (int i = 0; i < edges.size(); i++) {
            for (int j = i + 1; j < edges.size(); j++) {
                assertFalse(overlap(edges.get(i).points(), edges.get(j).points()), "edges " + i + " " + j);
            }
        }
    }

    /** Whether a segment of one route runs along a segment of the other. */
    private static boolean overlap(List<Point> first, List<Point> second) {
        for (int i = 1; i < first.size(); i++) {
            Point a = first.get(i - 1);
            double dx = first.get(i).x() - a.x();
            double dy = first.get(i).y() - a.y();
            double length = Math.hypot(dx, dy);
            for (int j = 1; j < second.size(); j++) {
                Point c = second.get(j - 1);
                Point d = second.get(j);
                boolean onLine = Math.abs(dx * (c.y() - a.y()) - dy * (c.x() - a.x())) < 0.5 * length
                        && Math.abs(dx * (d.y() - a.y()) - dy * (d.x() - a.x())) < 0.5 * length;
                double from = (dx * (c.x() - a.x()) + dy * (c.y() - a.y())) / length;
                double to = (dx * (d.x() - a.x()) + dy * (d.y() - a.y())) / length;
                if (onLine && Math.min(length, Math.max(from, to)) - Math.max(0, Math.min(from, to)) > 1) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void givesNeoCylinderABoxWithItsCaps() {
        Flowchart chart = parse(DAGRE + "flowchart TB\n  a[(Data)] --> b\n");
        double[] size = NodeSizing.measure(chart.nodes().get(0).shape(), "Data", chart.nodes().get(0).metadata(), true);

        Layout layout = DagreLayout.of(chart).orElseThrow();

        NodeBox cylinder = layout.nodes().get(0);
        assertEquals(size[1], cylinder.height(), 0.01);
        assertEquals(8 + size[1] / 2, cylinder.cy(), 0.01);
    }

    @ParameterizedTest
    @CsvSource({
        "'', 50, 50",
        "'\"nodeSpacing\":0,\"rankSpacing\":0', 50, 50",
        "'\"nodeSpacing\":100,\"rankSpacing\":120', 100, 120"})
    void keepsNodesAndRanksAsFarApartAsConfigured(String keys, double nodeGap, double rankGap) {
        Layout layout = DagreLayout.of(parse(fork("dagre", keys))).orElseThrow();

        NodeBox a = layout.nodes().get(0);
        NodeBox b = layout.nodes().get(1);
        NodeBox c = layout.nodes().get(2);
        assertEquals(nodeGap, c.cx() - c.width() / 2 - (b.cx() + b.width() / 2), 0.01);
        assertEquals(rankGap, b.cy() - b.height() / 2 - (a.cy() + a.height() / 2), 0.01);
    }

    @Test
    void leavesElkChartsUnchangedBySpacings() {
        assertEquals(NaiveLayout.layout(parse(fork("elk", ""))),
                NaiveLayout.layout(parse(fork("elk", "\"nodeSpacing\":100,\"rankSpacing\":120"))));
    }

    private static String fork(String layout, String keys) {
        return "%%{init: {\"layout\":\"" + layout + "\",\"flowchart\":{" + keys + "}}}%%\n"
                + "flowchart TB\nA-->B\nA-->C\n";
    }

    @Test
    void leavesUnsupportedChartsToTheGridLayout() {
        Flowchart chart = parse(DAGRE + "flowchart TB\n  a --> a\n");

        assertTrue(DagreLayout.of(chart).isEmpty());
        assertTrue(DagreLayout.of(parse(DAGRE + "flowchart TB\n")).isEmpty());
        assertEquals(1, NaiveLayout.layout(chart).nodes().size());
    }

    @Test
    void limitsDummyNodes() {
        StringBuilder source = new StringBuilder(DAGRE).append("flowchart TB\n");
        for (int i = 0; i < 100; i++) {
            source.append('n').append(i).append("-->n").append(i + 1).append('\n');
        }
        for (int i = 0; i < 300; i++) {
            source.append("n0-->n100\n");
        }
        Flowchart chart = parse(source.toString());

        LimitException e = assertThrows(LimitException.class, () -> DagreLayout.of(chart));

        assertEquals("layout dummy nodes", e.limit());
    }

    @Test
    void limitsRankingWork() {
        StringBuilder source = new StringBuilder(DAGRE).append("flowchart TB\n");
        for (int group = 0; group < 190; group++) {
            source.append("subgraph G").append(group).append('\n');
            for (int i = 0; i < 10; i++) {
                source.append('m').append(group * 10 + i).append('\n');
            }
            source.append("end\n");
        }
        for (int i = 0; i < 500; i++) {
            source.append('m').append(i < 190 ? i * 10 : i * 37 % 1900).append("-->o").append(i % 20).append('\n');
        }
        Flowchart chart = parse(source.toString());

        LimitException e = assertThrows(LimitException.class, () -> DagreLayout.of(chart));

        assertEquals("layout ranking work", e.limit());
    }
}
