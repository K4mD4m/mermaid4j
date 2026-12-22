// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The expected positions of docs-101 are those of the reference. */
class CrossedRootTest {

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
    void placesTheFramesOfDocs101() {
        Layout layout = layout(DOCS_101);

        assertFrame(layout, "three", 131.5, 12);
        assertFrame(layout, "one", 12, 294);
        assertFrame(layout, "two", 171.5, 556);
        assertEquals(244.5, cluster(layout, "three").width(), 0.5);
        assertEquals(244, cluster(layout, "one").width(), 0.5);
        assertEquals(364, layout.width(), 0.5);
    }

    @Test
    void routesTheSubgraphEdgesAndTheReversedEdgeInTheirOwnDirection() {
        Layout layout = layout(DOCS_101);

        assertEnds(layout, 4, 68, 516, 226.5, 556);
        assertEnds(layout, 5, 288, 234, 316.5, 556);
        assertEnds(layout, 6, 271.5, 556, 276, 210);
    }

    @Test
    void placesAChartFromLeftToRight() {
        Layout layout = layout(DOCS_101.replace("TB", "LR"));

        ClusterBox three = cluster(layout, "three");
        ClusterBox one = cluster(layout, "one");
        ClusterBox two = cluster(layout, "two");
        assertTrue(three.x() + three.width() < one.x(), layout.clusters().toString());
        assertTrue(one.x() + one.width() < two.x(), layout.clusters().toString());
        List<Point> back = route(layout, 6).points();
        assertEquals(two.x(), back.get(0).x(), 0.5);
        assertTrue(back.get(back.size() - 1).x() < two.x(), back.toString());
    }

    @Test
    void leavesAChartWithANodeOutsideTheFramesToTheGridLayout() {
        String chart = DOCS_101 + "    x --> a1\n";

        assertTrue(cluster(layout(chart), "three").width() > 0);
        assertTrue(Math.abs(cluster(layout(chart), "two").x() - 171.5) > 1);
    }

    @Test
    void leavesAChartWhoseEdgesWouldCoverEachOtherToTheGridLayout() {
        Layout layout = layout("""
                flowchart LR
                subgraph s0
                a0-->b0
                end
                subgraph s1
                a1-->b1
                end
                b0-->a1
                s1-->b0
                """);

        List<Point> there = route(layout, 2).points();
        List<Point> back = route(layout, 3).points();
        for (int i = 1; i < there.size(); i++) {
            for (int j = 1; j < back.size(); j++) {
                double y = there.get(i).y();
                if (there.get(i - 1).y() == y && back.get(j - 1).y() == back.get(j).y()
                        && Math.abs(back.get(j).y() - y) < 1) {
                    double common = Math.min(Math.max(there.get(i - 1).x(), there.get(i).x()),
                            Math.max(back.get(j - 1).x(), back.get(j).x()))
                            - Math.max(Math.min(there.get(i - 1).x(), there.get(i).x()),
                                    Math.min(back.get(j - 1).x(), back.get(j).x()));
                    assertTrue(common <= 10, there + " " + back);
                }
            }
        }
    }

    @Test
    void appliesOnlyToChartsWithAFeedbackEdgeOrAnEdgeEndingAtASubgraph() {
        assertTrue(CrossedRoot.applies(FlowchartParser.parse(DOCS_101)));
        assertFalse(CrossedRoot.applies(FlowchartParser.parse("flowchart TB\nsubgraph s\na\nend\na --> b\n")));
    }

    private static Layout layout(String source) {
        return NaiveLayout.layout(FlowchartParser.parse(source));
    }

    private static ClusterBox cluster(Layout layout, String id) {
        return layout.clusters().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    private static EdgeRoute route(Layout layout, int edge) {
        return layout.edges().stream().filter(e -> e.index() == edge).findFirst().orElseThrow();
    }

    private static void assertFrame(Layout layout, String id, double x, double y) {
        assertEquals(x, cluster(layout, id).x(), 0.5, id);
        assertEquals(y, cluster(layout, id).y(), 0.5, id);
    }

    private static void assertEnds(Layout layout, int edge, double fromX, double fromY, double toX, double toY) {
        List<Point> points = route(layout, edge).points();
        assertEquals(fromX, points.get(0).x(), 0.5);
        assertEquals(fromY, points.get(0).y(), 0.5);
        assertEquals(toX, points.get(points.size() - 1).x(), 0.5);
        assertEquals(toY, points.get(points.size() - 1).y(), 0.5);
    }
}
