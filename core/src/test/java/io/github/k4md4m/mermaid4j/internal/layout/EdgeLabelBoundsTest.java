// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.List;
import org.junit.jupiter.api.Test;

class EdgeLabelBoundsTest {

    private static Layout layout(String source) {
        return NaiveLayout.layout(FlowchartParser.parse(source));
    }

    private static void assertCentre(double x, double y, Layout layout, String id) {
        NodeBox node = layout.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow();
        assertEquals(x, node.cx(), 0.6);
        assertEquals(y, node.cy(), 0.6);
    }

    private static void assertStartsAtOrigin(Layout layout) {
        assertEquals(12, layout.x(), 1e-6);
        assertEquals(12, layout.y(), 1e-6);
    }

    @Test
    void tallLabelMovesTheRow() {
        Layout four = layout("flowchart LR\n  A -->|one<br/>two<br/>three<br/>four| B --> C");
        assertStartsAtOrigin(four);
        assertCentre(88, 54.5, four, "A");
        // the label and the edge end move with the nodes
        EdgeRoute edge = four.edges().get(0);
        assertEquals(12, edge.label().y() - edge.labelHeight() / 2, 1e-6);
        assertEquals(54.5, edge.points().get(0).y(), 0.6);
        Layout three = layout("flowchart LR\n  A -->|one<br/>two<br/>three| B");
        assertStartsAtOrigin(three);
        assertCentre(88, 44, three, "A");
    }

    @Test
    void wideLabelMovesTheColumn() {
        Layout layout = layout("flowchart BT\n  A -->|a very long label on an edge which wraps| B");
        assertStartsAtOrigin(layout);
        assertCentre(112, 201.5, layout, "A");
        EdgeRoute edge = layout.edges().get(0);
        assertEquals(12, edge.label().x() - edge.labelWidth() / 2, 1e-6);
        assertEquals(112, edge.points().get(0).x(), 0.6);
    }

    @Test
    void smallLabelMovesNothing() {
        Layout layout = layout("flowchart LR\n  A -->|x| B");
        assertStartsAtOrigin(layout);
        assertCentre(88, 34.5, layout, "A");
    }

    @Test
    void movesSubgraphsWithTheirMembers() {
        Layout layout = layout("flowchart LR\n  subgraph s\n    C\n  end\n"
                + "  A -->|one<br/>two<br/>three<br/>four<br/>five<br/>six<br/>seven<br/>eight| B");
        assertStartsAtOrigin(layout);
        ClusterBox cluster = layout.clusters().get(0);
        NodeBox member = layout.nodes().stream().filter(n -> n.id().equals("C")).findFirst().orElseThrow();
        assertEquals(member.cx(), cluster.x() + cluster.width() / 2, 1e-6);
        assertTrue(cluster.y() + 29 <= member.cy() - member.height() / 2 + 1e-6);
    }

    @Test
    void movesLoopsReachingPastTheirSubgraph() {
        Layout layout = layout("flowchart TB\n  subgraph s\n    A\n  end\n  A --> A\n  A --> A\n  A --> A");
        assertStartsAtOrigin(layout);
        assertEquals(12, layout.edges().get(2).points().get(1).x(), 1e-6);
    }

    @Test
    void movesACrossedRootAsAWhole() {
        String chart = """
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
        Layout plain = layout(chart);
        Layout labelled = layout(chart.replace("one --> two", "one -->|a very long label on an edge which wraps| two"));

        assertStartsAtOrigin(labelled);
        EdgeRoute edge = labelled.edges().get(4);
        assertEquals(12, edge.label().x() - edge.labelWidth() / 2, 1e-6);
        // the label widens the drawing to the left only, so everything moves across by the same distance
        double dx = labelled.clusters().get(0).x() - plain.clusters().get(0).x();
        assertTrue(dx > 40, "moved by " + dx);
        for (int i = 0; i < plain.clusters().size(); i++) {
            assertEquals(plain.clusters().get(i).x() + dx, labelled.clusters().get(i).x(), 1e-6);
        }
        for (int i = 0; i < plain.nodes().size(); i++) {
            assertEquals(plain.nodes().get(i).cx() + dx, labelled.nodes().get(i).cx(), 1e-6);
        }
        for (int i = 0; i < plain.edges().size(); i++) {
            List<Point> before = plain.edges().get(i).points();
            List<Point> after = labelled.edges().get(i).points();
            assertEquals(before.get(0).x() + dx, after.get(0).x(), 1e-6);
            assertEquals(before.get(before.size() - 1).x() + dx, after.get(after.size() - 1).x(), 1e-6);
        }
        // along the layers the label opens its gap, and the ends stay on their frames
        ClusterBox one = labelled.clusters().stream().filter(c -> c.id().equals("one")).findFirst().orElseThrow();
        ClusterBox two = labelled.clusters().stream().filter(c -> c.id().equals("two")).findFirst().orElseThrow();
        assertEquals(one.y() + one.height(), edge.points().get(0).y(), 1e-6);
        assertEquals(two.y(), edge.points().get(edge.points().size() - 1).y(), 1e-6);
    }
}
