// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LongEdgeLayoutTest {

    private static Layout layout(String source) {
        return NaiveLayout.layout(FlowchartParser.parse(source));
    }

    private static void assertCentres(Layout layout, double... expected) {
        for (int i = 0; i < expected.length; i += 2) {
            NodeBox box = layout.nodes().get(i / 2);
            assertEquals(expected[i], box.cx(), 0.5, box.id());
            assertEquals(expected[i + 1], box.cy(), 0.5, box.id());
        }
    }

    private static void assertPoints(EdgeRoute route, double... expected) {
        assertEquals(expected.length / 2, route.points().size(), route.points().toString());
        for (int i = 0; i < expected.length; i += 2) {
            assertEquals(expected[i], route.points().get(i / 2).x(), 0.5, route.points().toString());
            assertEquals(expected[i + 1], route.points().get(i / 2).y(), 0.5, route.points().toString());
        }
    }

    @Test
    void routesLongEdgeBesideTheNodeBetween() {
        Layout layout = layout("flowchart TB; A-->B-->C; A-->C");

        assertCentres(layout, 136, 34.5, 88, 119.5, 136, 204.5);
        assertPoints(layout.edges().get(0), 114, 57, 114, 77, 88, 77, 88, 97);
        assertPoints(layout.edges().get(2), 158, 57, 158, 77, 184, 77, 184, 162, 158, 162, 158, 182);
    }

    @Test
    void routesLongEdgeInHorizontalChart() {
        Layout layout = layout("flowchart LR; A-->B-->C; A-->C");

        assertCentres(layout, 88, 55.75, 280, 34.5, 472, 55.75);
        assertTrue(layout.edges().get(2).points().stream().anyMatch(p -> Math.abs(p.y() - 77) <= 0.5));
    }

    @Test
    void routesBackEdgeAsTheReversedLongEdge() {
        Layout layout = layout("flowchart TB; A-->B-->C-->A");

        assertCentres(layout, 136, 34.5, 88, 119.5, 136, 204.5);
        assertPoints(layout.edges().get(2), 158, 182, 158, 162, 184, 162, 184, 77, 158, 77, 158, 57);
    }

    @Test
    void keepsOneLaneAcrossTwoRanks() {
        Layout layout = layout("flowchart TB; A-->B-->C-->D; A-->D");

        assertCentres(layout, 136, 34.5, 88, 119.5, 88, 204.5, 136, 289.5);
        assertTrue(layout.edges().get(3).points().stream().filter(p -> Math.abs(p.x() - 184) <= 0.5).count() == 2);
    }

    @Test
    void putsTheLabelOfALongEdgeOnItsLaneInTheGapItWidens() {
        Layout layout = layout("flowchart TB; A-->B-->C; A-->|skip|C");

        EdgeRoute skip = layout.edges().get(2);
        NodeBox b = layout.nodes().get(1);
        assertEquals(107.5, skip.label().y(), 0.5);
        assertTrue(skip.label().x() - skip.labelWidth() / 2 >= b.cx() + b.width() / 2 + 20 - 0.5, skip.toString());
        assertTrue(skip.points().stream().filter(p -> Math.abs(p.x() - skip.label().x()) <= 0.5).count() == 2,
                skip.toString());
    }

    @Test
    void putsTheLabelOfAnEdgeAcrossThreeRanksInTheMiddleGap() {
        Layout layout = layout("flowchart TB; A-->B-->C-->D; A-->|skip|D");

        assertEquals(192.5, layout.edges().get(3).label().y(), 0.5);
    }

    @Test
    void noEdgeCrossesANodeItDoesNotEndAt() {
        for (String source : new String[] {"flowchart TB; A-->B-->C; A-->C", "flowchart LR; A-->B-->C; A-->C",
                "flowchart BT; A-->B-->C; A-->C", "flowchart RL; A-->B-->C-->A", "flowchart TB; A-->C; A-->B-->C",
                "flowchart TB; A-->B-->C-->D; A-->D", "flowchart TB; A-->B & C & D-->E; A-->E",
                // short back edges beside a taller neighbour
                "flowchart BT; N0-->N1; N0-->N2; N1-->N3; N0-->N3; N1-->N0; N3-->N0; N2-->N0;"
                        + " N2{long decision text here}"}) {
            Flowchart chart = FlowchartParser.parse(source);
            Layout layout = NaiveLayout.layout(chart);
            for (EdgeRoute route : layout.edges()) {
                String from = chart.edges().get(route.index()).from();
                String to = chart.edges().get(route.index()).to();
                for (int i = 1; i < route.points().size(); i++) {
                    Point p = route.points().get(i - 1);
                    Point q = route.points().get(i);
                    assertTrue(Math.abs(p.x() - q.x()) <= 0.5 || Math.abs(p.y() - q.y()) <= 0.5, source);
                    for (NodeBox n : layout.nodes()) {
                        boolean apart = Math.max(p.x(), q.x()) <= n.cx() - n.width() / 2
                                || Math.min(p.x(), q.x()) >= n.cx() + n.width() / 2
                                || Math.max(p.y(), q.y()) <= n.cy() - n.height() / 2
                                || Math.min(p.y(), q.y()) >= n.cy() + n.height() / 2;
                        assertTrue(apart || n.id().equals(from) || n.id().equals(to), source + " " + n.id());
                    }
                }
            }
        }
    }

    @Test
    void alignsUnconnectedPartsWithTheirNeighbours() {
        for (String direction : new String[] {"TD", "LR"}) {
            Layout layout = layout("flowchart " + direction + "\nA-->B\nC-->D\nE");
            boolean vertical = direction.equals("TD");
            for (int i = 0; i < 2; i++) {
                NodeBox from = layout.nodes().get(2 * i);
                NodeBox to = layout.nodes().get(2 * i + 1);
                assertEquals(vertical ? from.cx() : from.cy(), vertical ? to.cx() : to.cy(), 0.5, to.id());
                List<Point> points = layout.edges().get(i).points();
                for (Point p : points) {
                    assertEquals(vertical ? from.cx() : from.cy(), vertical ? p.x() : p.y(), 0.5, direction);
                }
            }
        }
    }

    @Test
    void centresChildrenOfAnUnevenTree() {
        Layout layout = layout("flowchart TD\nA-->B & C\nB-->D & E\nC-->F");

        assertEquals("C", layout.nodes().get(2).id());
        assertEquals("F", layout.nodes().get(5).id());
        assertEquals(layout.nodes().get(2).cx(), layout.nodes().get(5).cx(), 0.5);
    }

    @Test
    void leavesOtherChartsToTheGridLayout() {
        int[] skipping = {0, 1, 2};
        assertNull(of("flowchart TB\nsubgraph s\nA-->B-->C\nend", skipping));
        assertNull(LongEdgeLayout.of(FlowchartParser.parse("flowchart TB; A-->B"), new int[] {0, 1},
                Map.of("A", new double[] {152, 45}, "B", new double[] {152, 45}), Map.of(), false));
        assertNull(of("flowchart TB; A; B; C-->C", new int[] {0, 0, 0}));
        assertNotNull(of("flowchart TB; A-->B-->C; A-->|x|C", skipping));
        assertNull(LongEdgeLayout.of(FlowchartParser.parse("flowchart TB; A-->B-->C; A-->|x|C"), skipping,
                Map.of("A", new double[] {152, 45}, "B", new double[] {152, 45}, "C", new double[] {152, 45}),
                Map.of(), false));
        assertNull(of("flowchart TB\nsubgraph s\nA-->B-->C\nA-->C\nend", skipping));
        assertNull(of("flowchart TB; A-->B-->C; A-->C", new int[] {0, 1, LongEdgeLayout.MAX_DUMMIES + 2}));
    }

    private static LongEdgeLayout of(String source, int[] rank) {
        Flowchart chart = FlowchartParser.parse(source);
        Map<String, double[]> sizes = new HashMap<>();
        chart.nodes().forEach(n -> sizes.put(n.id(), new double[] {152, 45}));
        return LongEdgeLayout.of(chart, rank, sizes, Map.of(), chart.subgraphs().isEmpty());
    }
}
