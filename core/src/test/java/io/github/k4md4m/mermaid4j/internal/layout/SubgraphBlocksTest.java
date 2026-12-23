// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SubgraphBlocksTest {

    private static Map<String, SubgraphBlocks.Block> blocks(String source) {
        Flowchart chart = FlowchartParser.parse(source);
        Map<String, double[]> sizes = new HashMap<>();
        for (var node : chart.nodes()) {
            sizes.put(node.id(), new double[] {60, 30});
        }
        return SubgraphBlocks.build(chart, sizes);
    }

    @Test
    void selfContainedSubgraphBecomesBlock() {
        Map<String, SubgraphBlocks.Block> result = blocks("""
                flowchart TB
                    subgraph one
                    a1-->a2
                    end
                    x-->y
                """);
        assertEquals(List.of("one"), List.copyOf(result.keySet()));
        SubgraphBlocks.Block block = result.get("one");
        assertTrue(block.rects().containsKey("a1"));
        assertTrue(block.rects().containsKey("a2"));
        assertTrue(block.width() >= 60 && block.height() >= 60);
    }

    @Test
    void crossedSubgraphIsNotBlock() {
        Map<String, SubgraphBlocks.Block> result = blocks("""
                flowchart TB
                    c1-->a2
                    subgraph one
                    a1-->a2
                    end
                """);
        assertTrue(result.isEmpty());
    }

    @Test
    void eligibleNestedChildYieldsOnlyParentBlock() {
        Map<String, SubgraphBlocks.Block> result = blocks("""
                flowchart TB
                    subgraph outer
                    subgraph inner
                    a1-->a2
                    end
                    b1-->b2
                    end
                """);
        assertEquals(List.of("outer"), List.copyOf(result.keySet()));
        assertTrue(result.get("outer").rects().containsKey("inner"));
        assertTrue(result.get("outer").rects().containsKey("a1"));
    }

    @Test
    void parentWithCrossedChildIsNotBlock() {
        Map<String, SubgraphBlocks.Block> result = blocks("""
                flowchart TB
                    x-->a1
                    subgraph outer
                    subgraph inner
                    a1-->a2
                    end
                    b1-->b2
                    end
                """);
        assertTrue(result.isEmpty());
    }

    private static SubgraphBlocks.CrossedBlock crossed(String source, String id) {
        Flowchart chart = FlowchartParser.parse(source);
        Map<String, double[]> sizes = new HashMap<>();
        for (var node : chart.nodes()) {
            sizes.put(node.id(), new double[] {152, 45});
        }
        var sub = chart.subgraphs().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
        return SubgraphBlocks.crossedInterior(chart, sub, sizes);
    }

    private static void assertCentre(SubgraphBlocks.Block block, String id, double x, double y) {
        double[] r = block.rects().get(id);
        assertEquals(x, r[0] + r[2] / 2, 0.5, id + " x");
        assertEquals(y, r[1] + r[3] / 2, 0.5, id + " y");
    }

    @Test
    void crossedInteriorOfDocs100() {
        var result = crossed("""
                flowchart TB
                    c1-->a2
                    subgraph ide1 [one]
                    a1-->a2
                    end
                """, "ide1");
        assertEquals(244, result.block().width(), 0.5);
        assertEquals(222, result.block().height(), 0.5);
        assertCentre(result.block(), "a1", 100, 70.5);
        assertCentre(result.block(), "a2", 144, 175.5);
        assertEquals(188, result.ports().get(0).x(), 0.5);
        assertEquals(0, result.ports().get(0).y(), 0.5);
    }

    @Test
    void crossedInteriorOfDocs099Three() {
        var result = crossed("""
                flowchart TB
                    c1-->a2
                    subgraph one
                    a1-->a2
                    end
                    subgraph two
                    b1-->b2
                    end
                    subgraph three
                    c1-->c2
                    end
                """, "three");
        assertEquals(244, result.block().width(), 0.5);
        assertEquals(222, result.block().height(), 0.5);
        assertCentre(result.block(), "c1", 144, 70.5);
        assertCentre(result.block(), "c2", 100, 175.5);
        assertEquals(188, result.ports().get(0).x(), 0.5);
        assertEquals(222, result.ports().get(0).y(), 0.5);
    }

    @Test
    void crossedInteriorEnteringFirstLayerIsStraight() {
        var result = crossed("""
                flowchart TB
                    x-->a1
                    subgraph g
                    a1-->a2
                    end
                """, "g");
        assertCentre(result.block(), "a1", 100, 70.5);
        assertEquals(100, result.ports().get(0).x(), 0.5);
        assertEquals(200, result.block().width(), 0.5);
    }

    @Test
    void nestedCrossedEntering() {
        var result = crossed("""
                flowchart TB
                    X --> i1
                    subgraph O
                    subgraph I
                    i1
                    end
                    end
                """, "O");
        assertEquals(199, result.block().height(), 0.5);
        assertEquals(58, result.block().rects().get("I")[1], 0.5);
        assertEquals(117, result.block().rects().get("I")[3], 0.5);
        assertEquals(106, result.block().rects().get("i1")[1], 0.5);
    }

    @Test
    void nestedCrossedLeaving() {
        var result = crossed("""
                flowchart TB
                    i1 --> X
                    subgraph O
                    subgraph I
                    i1
                    end
                    end
                """, "O");
        assertEquals(199, result.block().height(), 0.5);
        assertEquals(48, result.block().rects().get("I")[1], 0.5);
        assertEquals(117, result.block().rects().get("I")[3], 0.5);
        assertEquals(96, result.block().rects().get("i1")[1], 0.5);
    }

    private static final String DOCS_101 = """
            flowchart TB
                c1-->a2
                subgraph one
                a1-->a2
                end
                subgraph two
                b1-->b2
                end
                subgraph three
                c1-->c2
                end
                one --> two
                three --> two
                two --> c2
            """;

    @Test
    void crossedInteriorOfDocs101Three() {
        var result = crossed(DOCS_101, "three");
        assertEquals(244.5, result.block().width(), 0.5);
        assertEquals(222, result.block().height(), 0.5);
        assertCentre(result.block(), "c1", 100, 70.5);
        assertCentre(result.block(), "c2", 144.5, 175.5);
        List<Point> ports = List.copyOf(result.ports().values());
        assertEquals(55.5, ports.get(0).x(), 0.5);
        assertEquals(222, ports.get(0).y(), 0.5);
        assertEquals(144.5, ports.get(1).x(), 0.5);
        assertEquals(222, ports.get(1).y(), 0.5);
    }

    @Test
    void crossedInteriorWithTwoExitsFollowsMemberWidths() {
        double[][] cases = {{100, 152, 225}, {152, 100, 205.5}, {200, 120, 248}, {80, 80, 154.5}};
        Flowchart chart = FlowchartParser.parse(DOCS_101);
        var three = chart.subgraphs().stream().filter(s -> s.id().equals("three")).findFirst().orElseThrow();
        for (double[] c : cases) {
            Map<String, double[]> sizes = new HashMap<>();
            sizes.put("c1", new double[] {c[0], 45});
            sizes.put("c2", new double[] {c[1], 45});
            var result = SubgraphBlocks.crossedInterior(chart, three, sizes);
            assertEquals(c[2], result.block().width(), 0.5, c[0] + "/" + c[1]);
        }
    }

    private static final String DOCS_007 = """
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

    private static SubgraphBlocks.CrossedBlock crossedDocs007(String id) {
        Flowchart chart = FlowchartParser.parse(DOCS_007);
        Map<String, double[]> sizes = new HashMap<>();
        for (var node : chart.nodes()) {
            boolean cylinder = node.id().equals("Cache") || node.id().equals("DB");
            sizes.put(node.id(), cylinder ? new double[] {144, 85.1487} : new double[] {152, 45});
        }
        var sub = chart.subgraphs().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
        return SubgraphBlocks.crossedInterior(chart, sub, sizes);
    }

    private static void assertPoint(Point point, double x, double y) {
        assertEquals(x, point.x(), 1);
        assertEquals(y, point.y(), 1);
    }

    @Test
    void crossedInteriorOfDocs007Client() {
        var result = crossedDocs007("Client");
        assertCentre(result.block(), "UI", 100, 115.57);
        assertCentre(result.block(), "Cache", 308, 115.57);
        assertPoint(result.ports().get(0), 404, 60);
        assertPoint(result.ports().get(5), 404, 170.15);
    }

    @Test
    void crossedInteriorOfDocs007Services() {
        var result = crossedDocs007("Services");
        assertCentre(result.block(), "API", 100, 74.4);
        assertCentre(result.block(), "Orders", 312, 70.5);
        assertCentre(result.block(), "Auth", 312, 165.5);
        assertPoint(result.ports().get(0), 0, 74.4);
        assertPoint(result.ports().get(5), 0, 169.4);
        assertPoint(result.ports().get(4), 412, 70.5);
    }

    @Test
    void crossedInteriorStraightEntryKeepsSourceClearOfItsLayer() {
        var result = crossed("""
                flowchart LR
                    subgraph S
                    n0
                    n1
                    n2
                    n3
                    end
                    subgraph T
                    o
                    p
                    end
                    n1-->n3
                    n1-->n2
                    o-->n3
                """, "S");
        double[] n0 = result.block().rects().get("n0");
        double[] n1 = result.block().rects().get("n1");
        assertTrue(n1[1] >= n0[1] + n0[3] + 49.5 || n0[1] >= n1[1] + n1[3] + 49.5);
    }

    private static final String LONG_TITLE =
            "This is a very long subgraph title which is far wider than its only node inside the box";

    private static double floor(String title) {
        return TextMeasurer.width(title, 14) + 8;
    }

    @Test
    void widensFrameToItsTitle() {
        for (String direction : new String[] {"TB", "LR", "RL"}) {
            SubgraphBlocks.Block block = blocks("flowchart " + direction + "\nsubgraph S [" + LONG_TITLE
                    + "]\nA-->B\nend").get("S");
            assertEquals(floor(LONG_TITLE), block.width(), 1e-9);
            assertEquals(block.width(), block.rects().get("S")[2]);
            double[] a = block.rects().get("A");
            double[] b = block.rects().get("B");
            double left = Math.min(a[0], b[0]);
            double right = Math.max(a[0] + a[2], b[0] + b[2]);
            double gap = direction.equals("RL") ? block.width() - right : left;
            assertEquals(ClusterFrame.PADDING, gap, 1e-9);
        }
    }

    @Test
    void outerFrameHoldsWidenedInnerFrame() {
        String title = "A subgraph title much wider than its only node";
        SubgraphBlocks.Block block = blocks("flowchart TB\nsubgraph O\nsubgraph I [" + title + "]\nA\nend\nend")
                .get("O");
        double[] inner = block.rects().get("I");
        assertEquals(floor(title), inner[2], 1e-9);
        assertTrue(inner[0] >= 0 && inner[0] + inner[2] <= block.width());
    }

    @Test
    void widensCrossedFrameAndKeepsPortsOnItsMember() {
        Flowchart chart = FlowchartParser.parse("flowchart TB\nx-->A\nsubgraph S [" + LONG_TITLE + "]\nA\nend");
        Map<String, double[]> sizes = Map.of("A", new double[] {60, 30}, "x", new double[] {60, 30});
        SubgraphBlocks.CrossedBlock crossed = SubgraphBlocks.crossedInterior(chart, chart.subgraphs().get(0), sizes);
        assertEquals(floor(LONG_TITLE), crossed.block().width(), 1e-9);
        double[] a = crossed.block().rects().get("A");
        assertEquals(a[0] + a[2] / 2, crossed.ports().get(0).x(), 1e-9);
    }
}
