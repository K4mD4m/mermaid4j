// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline;
import io.github.k4md4m.mermaid4j.internal.render.ViewBox;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NaiveLayoutTest {

    private static Layout layout(String source) {
        return NaiveLayout.layout(FlowchartParser.parse(source));
    }

    private static NodeBox node(Layout l, String id) {
        return l.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void forkStandsAcrossTheFlow() {
        String chart = "\n  A --> F@{shape: fork}\n  F --> B\n  F --> C";
        for (String direction : List.of("LR", "RL")) {
            assertSize(10, 70, node(layout("flowchart " + direction + chart), "F"));
        }
        for (String direction : List.of("TB", "BT")) {
            assertSize(70, 10, node(layout("flowchart " + direction + chart), "F"));
        }
        String fork = "F@{shape: fork}";
        assertSize(10, 70, node(layout("flowchart TB\nsubgraph S\ndirection LR\n" + fork + "\nend"), "F"));
        assertSize(70, 10, node(layout("flowchart LR\nsubgraph S\ndirection TB\n" + fork + "\nend"), "F"));
        String source = "flowchart LR" + chart;
        assertEquals(410, ViewBox.of(FlowchartParser.parse(source), layout(source)).width(), 0.5);
    }

    @Test
    void forkFollowsTheNearestDirectionAroundIt() {
        String inner = "\nsubgraph S\nsubgraph T\nF@{shape: fork}\nend\nend";

        assertSize(10, 70, node(layout("flowchart TB\nsubgraph O\ndirection LR" + inner + "\nend"), "F"));
        // the direction holds although an edge crosses the border of the subgraph
        assertSize(10, 70, node(layout("flowchart TB\nsubgraph S\ndirection LR\nF@{shape: fork}\nend\nF --> B"),
                "F"));
    }

    private static void assertSize(double width, double height, NodeBox box) {
        assertEquals(width, box.width());
        assertEquals(height, box.height());
    }

    @Test
    void placesNodesWithSlackNextToTheirTarget() {
        assertCenter(280, 119.5, "flowchart TB\n A-->X-->B\n C-->B", "C");
        assertCenter(280, 204.5, "flowchart TB\n A-->X-->B; A-->C; B-->D; C-->D", "C");
        assertCenter(280, 204.5, "flowchart TB\n A-->X-->Y-->B; A-->C; C-->B", "C");
        String source = "flowchart TB\n A-->X-->Y-->B; C-->B; C-->E";
        assertCenter(110, 289.5, source, "B");
        assertCenter(280, 204.5, source, "C");
        assertCenter(302, 289.5, source, "E");
        ViewBox box = ViewBox.of(FlowchartParser.parse(source), layout(source));
        assertEquals(4, box.x(), 1);
        assertEquals(4, box.y(), 1);
        assertEquals(382, box.width(), 1);
        assertEquals(316, box.height(), 1);
    }

    @Test
    void keepsRanksOfNodesWithoutSlack() {
        Layout joined = layout("flowchart TB\n A-->X-->B; C-->D-->B");
        assertEquals(node(joined, "A").cy(), node(joined, "C").cy());
        assertEquals(node(joined, "X").cy(), node(joined, "D").cy());
        Layout forked = layout("flowchart TB\n A-->X-->B; A-->C; C-->D");
        assertEquals(node(forked, "X").cy(), node(forked, "C").cy());
        assertEquals(node(forked, "B").cy(), node(forked, "D").cy());
    }

    @Test
    void keepsDeclarationOrderOfNodesNoEdgeReaches() {
        assertCenters("flowchart TB\n C-->B; A-->X-->B",
                Map.of("C", new Point(88, 119.5), "B", new Point(184, 204.5), "A", new Point(280, 34.5),
                        "X", new Point(280, 119.5)));
        assertCenters("flowchart TB\n C-->B; A-->X; A-->Y; X-->B",
                Map.of("C", new Point(88, 119.5), "B", new Point(184, 204.5), "A", new Point(376, 34.5),
                        "X", new Point(280, 119.5), "Y", new Point(472, 119.5)));
        assertCenters("flowchart TB\n A-->X-->B; C-->B; A-->Y-->B",
                Map.of("A", new Point(280, 34.5), "X", new Point(88, 119.5), "B", new Point(280, 204.5),
                        "C", new Point(280, 119.5), "Y", new Point(472, 119.5)));
        assertCenters("flowchart TB\n A-->X; A-->Y; C-->B; X-->B; Y-->B",
                Map.of("A", new Point(184, 34.5), "X", new Point(88, 119.5), "Y", new Point(280, 119.5),
                        "C", new Point(472, 119.5), "B", new Point(280, 204.5)));
    }

    private static void assertCenters(String source, Map<String, Point> centers) {
        centers.forEach((id, center) -> assertCenter(center.x(), center.y(), source, id));
    }

    private static void assertCenter(double x, double y, String source, String id) {
        NodeBox box = node(layout(source), id);
        assertEquals(x, box.cx(), 1, source);
        assertEquals(y, box.cy(), 1, source);
    }

    @Test
    void placesSingleNodeAtOrigin() {
        Layout l = layout("flowchart TD\n  A");
        NodeBox a = node(l, "A");
        assertEquals(152, a.width());
        assertEquals(45, a.height());
        assertEquals(12 + 76, a.cx());
        assertEquals(12 + 22.5, a.cy());
        assertEquals(12, l.x());
        assertEquals(12, l.y());
        assertEquals(152, l.width());
        assertEquals(45, l.height());
    }

    @Test
    void stacksRanksTopDownWithSpacing() {
        Layout l = layout("flowchart TD\n  A --> B --> C");
        assertEquals(node(l, "A").cy() + 45 + 40, node(l, "B").cy());
        assertEquals(node(l, "B").cy() + 45 + 40, node(l, "C").cy());
        assertEquals(node(l, "A").cx(), node(l, "C").cx());
    }

    @Test
    void widensGapWhenEdgesCross() {
        Layout l = layout("flowchart TB\n  A --> C\n  A --> D\n  B --> C\n  B --> D");
        assertEquals(node(l, "A").cy() + 45 + 80, node(l, "C").cy());
    }

    @Test
    void keepsGapWhenEdgesDoNotCross() {
        Layout l = layout("flowchart TB\n  A --> C\n  B --> D");
        assertEquals(node(l, "A").cy() + 45 + 40, node(l, "C").cy());
    }

    @Test
    void ranksByLongestPath() {
        Layout l = layout("flowchart TD\n  A --> B --> C\n  A --> C");
        assertTrue(node(l, "C").cy() > node(l, "B").cy());
    }

    @Test
    void placesSiblingsSideBySide() {
        Layout l = layout("flowchart TD\n  A --> B\n  A --> C");
        assertEquals(node(l, "B").cy(), node(l, "C").cy());
        assertEquals(node(l, "B").cx() + 152 + 40, node(l, "C").cx());
    }

    @Test
    void leftToRightUsesColumns() {
        Layout l = layout("flowchart LR\n  A --> B");
        assertEquals(node(l, "A").cy(), node(l, "B").cy());
        assertEquals(node(l, "A").cx() + 152 + 40, node(l, "B").cx());
    }

    @Test
    void reversedDirectionsFlipTheOrder() {
        Layout bt = layout("flowchart BT\n  A --> B");
        assertTrue(node(bt, "A").cy() > node(bt, "B").cy());
        Layout rl = layout("flowchart RL\n  A --> B");
        assertTrue(node(rl, "A").cx() > node(rl, "B").cx());
    }

    @Test
    void survivesCyclesAndSelfLoops() {
        Layout l = layout("flowchart TD\n  A --> B --> C --> A\n  C --> C");
        assertEquals(3, l.nodes().size());
        assertEquals(4, l.edges().size());
        assertTrue(node(l, "A").cy() < node(l, "B").cy());
        assertTrue(node(l, "B").cy() < node(l, "C").cy());
    }

    @Test
    void drawsSelfLoopOnTheLeftInTopDown() {
        Layout l = layout("flowchart TD\n A[Alpha] --> A\n A --> B[Beta]");
        assertEquals(108, node(l, "A").cx(), 0.1);
        assertEquals(108, node(l, "B").cx(), 0.1);
        assertLoop(edge(l, 0), 32, 31, 12, 31, 12, 38, 32, 38);
    }

    @Test
    void drawsSelfLoopOnTheTopInLeftRight() {
        String source = "flowchart LR\n A[Alpha] --> A\n A --> B[Beta]";
        Layout l = layout(source);
        assertEquals(88, node(l, "A").cx(), 0.1);
        assertEquals(54.5, node(l, "A").cy(), 0.1);
        assertEquals(81, ViewBox.of(FlowchartParser.parse(source), l).height(), 0.1);
        assertLoop(edge(l, 0), 66.7, 32, 66.7, 12, 109.3, 12, 109.3, 32);
    }

    @Test
    void placesASelfLoopLabelBesideTheLoop() {
        for (String direction : new String[] {"TD", "LR"}) {
            boolean vertical = direction.equals("TD");
            String source = "flowchart " + direction + "\n B -->|again| B";
            Layout l = layout(source);
            EdgeRoute loop = edge(l, 0);
            double size = vertical ? loop.labelWidth() : loop.labelHeight();
            NodeBox b = node(l, "B");
            double near = vertical ? b.cx() - b.width() / 2 : b.cy() - b.height() / 2;
            double line = cross(loop.points().get(1), vertical);
            assertEquals(near - 20, line, 1e-9, direction);
            // the label ends 4 px before the line, so it covers neither the line nor the node
            assertEquals(line - 4, cross(loop.label(), vertical) + size / 2, 1e-9, direction);
            assertEquals(vertical ? b.cy() : b.cx(), vertical ? loop.label().y() : loop.label().x(), 1e-9);
            assertEquals(12, cross(loop.label(), vertical) - size / 2, 1e-9, direction);
            ViewBox view = ViewBox.of(FlowchartParser.parse(source), l);
            // mermaid-cli draws these 230 px wide and 106 px high
            assertEquals(vertical ? 230 : 106, vertical ? view.width() : view.height(), 1.5, direction);
        }
    }

    @Test
    void nestsTwoLabelledSelfLoops() {
        for (String direction : new String[] {"TD", "LR"}) {
            boolean vertical = direction.equals("TD");
            Layout l = layout("flowchart " + direction + "\n B -->|again| B\n B -->|or so| B");
            NodeBox b = node(l, "B");
            double at = vertical ? b.cx() - b.width() / 2 : b.cy() - b.height() / 2;
            for (int i = 0; i < 2; i++) {
                EdgeRoute loop = edge(l, i);
                double size = vertical ? loop.labelWidth() : loop.labelHeight();
                double line = cross(loop.points().get(1), vertical);
                assertEquals(at - 20, line, 1e-9, direction + " line " + i);
                assertEquals(line - 4 - size / 2, cross(loop.label(), vertical), 1e-9, direction + " label " + i);
                at = line - 4 - size;
            }
            assertEquals(12, at, 1e-9, direction);
        }
    }

    @Test
    void startsTheNextLoopPastAnUnlabelledLoopAndALabel() {
        Layout l = layout("flowchart TD\n B --> B\n B -->|or so| B\n B --> B");
        NodeBox b = node(l, "B");
        double near = b.cx() - b.width() / 2;
        assertEquals(near - 20, edge(l, 0).points().get(1).x(), 1e-9);
        assertEquals(near - 40, edge(l, 1).points().get(1).x(), 1e-9);
        assertEquals(near - 40 - 4 - edge(l, 1).labelWidth() - 20, edge(l, 2).points().get(1).x(), 1e-9);
    }

    @Test
    void keepsTheNeighbourInTheRankClearOfASelfLoopLabel() {
        Layout l = layout("flowchart TD\n A --> B\n A --> C\n C -->|a label| C");
        NodeBox b = node(l, "B");
        EdgeRoute loop = edge(l, 2);
        assertTrue(loop.label().x() - loop.labelWidth() / 2 >= b.cx() + b.width() / 2 + 40 - 1e-9);
    }

    private static double cross(Point p, boolean vertical) {
        return vertical ? p.x() : p.y();
    }

    @Test
    void centresParentOnNodeShiftedByItsSelfLoop() {
        Layout l = layout("flowchart TD\n A[Alpha] --> B[Beta]\n A --> C[Gamma]\n C --> C");
        NodeBox c = node(l, "C");
        assertEquals(194, node(l, "A").cx(), 0.1);
        assertEquals(88, node(l, "B").cx(), 0.1);
        assertEquals(300, c.cx(), 0.1);
        assertLoop(edge(l, 2), 224, c.cy() - 3.5, 204, c.cy() - 3.5, 204, c.cy() + 3.5, 224, c.cy() + 3.5);
    }

    @Test
    void nestsSecondSelfLoopAroundTheFirst() {
        Layout l = layout("flowchart TD\n A[Alpha] --> A\n A --> A");
        NodeBox a = node(l, "A");
        assertEquals(128, a.cx(), 0.1);
        assertLoop(edge(l, 0), 52, a.cy() - 2.1, 32, a.cy() - 2.1, 32, a.cy() + 2.1, 52, a.cy() + 2.1);
        assertLoop(edge(l, 1), 52, a.cy() - 6.3, 12, a.cy() - 6.3, 12, a.cy() + 6.3, 52, a.cy() + 6.3);
    }

    @Test
    void keepsNodePositionsWhenRankHasRoomForSelfLoop() {
        Layout l = layout("flowchart TD\n S[Start] --> A[Alpha]\n A --> A\n A --> B[Beta]\n A --> C[Gamma]");
        Layout plain = layout("flowchart TD\n S[Start] --> A[Alpha]\n A --> B[Beta]\n A --> C[Gamma]");
        NodeBox a = node(l, "A");
        assertEquals(184, a.cx(), 0.1);
        for (NodeBox box : plain.nodes()) {
            assertEquals(box.cx(), node(l, box.id()).cx(), 0.1, box.id());
            assertEquals(box.cy(), node(l, box.id()).cy(), 0.1, box.id());
        }
        assertLoop(edge(l, 1), 108, a.cy() - 3.5, 88, a.cy() - 3.5, 88, a.cy() + 3.5, 108, a.cy() + 3.5);
    }

    @Test
    void usesTheSameLoopSideInReversedDirections() {
        for (String direction : new String[] {"BT", "RL"}) {
            Layout l = layout("flowchart " + direction + "\n A[Alpha] --> A\n A --> B[Beta]");
            NodeBox a = node(l, "A");
            Point out = edge(l, 0).points().get(1);
            if (direction.equals("BT")) {
                assertEquals(a.cx() - a.width() / 2 - 20, out.x(), 0.1);
            } else {
                assertEquals(a.cy() - a.height() / 2 - 20, out.y(), 0.1);
            }
        }
    }

    @Test
    void keepsLongEdgeLaneWhenItsSelfLoopFitsInFreeSpace() {
        Layout l = layout("flowchart TD\n A --> B --> C\n A --> C\n A --> A");
        Layout plain = layout("flowchart TD\n A --> B --> C\n A --> C");
        List<Point> expected = edge(plain, 2).points();
        List<Point> points = edge(l, 2).points();
        assertEquals(expected.size(), points.size());
        for (int i = 0; i < points.size(); i++) {
            assertEquals(expected.get(i).x(), points.get(i).x(), 0.1, "x of point " + i);
            assertEquals(expected.get(i).y(), points.get(i).y(), 0.1, "y of point " + i);
        }
    }

    @Test
    void usesTheWholeSideOfShapeTooSmallForLoopMargins() {
        Layout l = layout("flowchart TD\n A@{ shape: sm-circ } --> A");
        NodeBox a = node(l, "A");
        List<Point> points = edge(l, 0).points();
        assertEquals(a.cx() - a.width() / 2, points.get(0).x(), 0.1);
        assertEquals(a.cy() - a.height() / 6, points.get(0).y(), 0.1);
        assertEquals(a.cy() + a.height() / 6, points.get(3).y(), 0.1);
    }

    @Test
    void cylinderCapsKeepTheRankGap() {
        assertStartsOnCap("flowchart TB\n  A[(DB)] --> B", NodeShape.CYLINDER, 0, 1);
        assertStartsOnCap("flowchart BT\n  A[(DB)] --> B", NodeShape.CYLINDER, 0, -1);
        assertStartsOnCap("flowchart RL\n  A@{shape: h-cyl, label: \"q\"} --> B", NodeShape.H_CYLINDER, -1, 0);
        String source = "flowchart TB\n  X --> A[(DB)] --> B";
        assertEquals(271.1, ViewBox.of(FlowchartParser.parse(source), layout(source)).height(), 0.5);
    }

    /** Checks that the edge of A is 40 px long and starts on the cap of the drawn shape, towards (dx, dy). */
    private static void assertStartsOnCap(String source, NodeShape shape, int dx, int dy) {
        Layout l = layout(source);
        NodeBox a = node(l, "A");
        List<Point> points = l.edges().get(0).points();
        Point start = points.get(0);
        Point end = points.get(points.size() - 1);
        assertEquals(40, Math.hypot(end.x() - start.x(), end.y() - start.y()), 0.01);
        // the outline starts with a move to the end of a cap, whose radius is that of the arc that follows
        List<ShapeOutline.Segment> outline = ((ShapeOutline.Path) ShapeOutline.of(shape, a.width(), a.height())
                .parts().get(0)).segments();
        int axis = dx != 0 ? 0 : 1;
        double reach = Math.abs(outline.get(0).args()[axis]) + outline.get(1).args()[axis];
        assertEquals(a.cx() + dx * reach, dx != 0 ? start.x() : a.cx(), 0.01);
        assertEquals(a.cy() + dy * reach, dy != 0 ? start.y() : a.cy(), 0.01);
    }

    private static void assertLoop(EdgeRoute route, double... coordinates) {
        assertEquals(coordinates.length / 2, route.points().size());
        for (int i = 0; i < route.points().size(); i++) {
            assertEquals(coordinates[2 * i], route.points().get(i).x(), 0.1, "x of point " + i);
            assertEquals(coordinates[2 * i + 1], route.points().get(i).y(), 0.1, "y of point " + i);
        }
    }

    @Test
    void routesEdgesBorderToBorder() {
        Layout l = layout("flowchart LR\n  A --> B");
        EdgeRoute r = l.edges().get(0);
        assertEquals(2, r.points().size());
        assertEquals(12 + 152, r.points().get(0).x(), 1e-9);
        assertEquals(12 + 152 + 40, r.points().get(1).x(), 1e-9);
        assertEquals(0, r.labelWidth());
    }

    @Test
    void measuresEdgeLabels() {
        Layout l = layout("flowchart LR\n  A -->|yes| B");
        EdgeRoute r = l.edges().get(0);
        assertTrue(r.labelWidth() > 0);
        assertEquals(21, r.labelHeight());
        assertEquals((r.points().get(0).x() + r.points().get(1).x()) / 2, r.label().x(), 1e-9);
    }

    @Test
    void labelledEdgeAddsLabelRank() {
        Layout l = layout("flowchart LR\n  A -->|text| B");
        EdgeRoute r = l.edges().get(0);
        double gap = node(l, "B").cx() - node(l, "A").cx() - 152;
        assertEquals(80 + r.labelWidth(), gap, 1e-9);
        assertEquals(node(l, "A").cx() + 76 + 40 + r.labelWidth() / 2, r.label().x(), 1e-9);
        Layout td = layout("flowchart TD\n  A -->|text| B");
        assertEquals(45 + 80 + 21, node(td, "B").cy() - node(td, "A").cy());
    }

    @Test
    void surroundsSubgraphMembers() {
        Layout l = layout("flowchart TD\n  subgraph S [Group]\n    A --> B\n  end");
        ClusterBox c = l.clusters().get(0);
        assertEquals("S", c.id());
        NodeBox a = node(l, "A");
        NodeBox b = node(l, "B");
        assertTrue(c.x() < a.cx() - a.width() / 2);
        assertTrue(c.y() + 21 < a.cy() - a.height() / 2);
        assertTrue(c.y() + c.height() > b.cy() + b.height() / 2);
        assertEquals(12, l.x());
        assertEquals(12, l.y());
        assertEquals(c.x(), l.x());
    }

    @Test
    void endsEdgeToSubgraphOnTheClusterBox() {
        Layout l = layout("flowchart TD\n  X --> S\n  subgraph S\n    A\n  end");
        ClusterBox c = l.clusters().get(0);
        EdgeRoute r = l.edges().get(0);
        Point end = r.points().get(1);
        boolean onBorder = Math.abs(end.x() - c.x()) < 1e-9 || Math.abs(end.x() - (c.x() + c.width())) < 1e-9
                || Math.abs(end.y() - c.y()) < 1e-9 || Math.abs(end.y() - (c.y() + c.height())) < 1e-9;
        assertTrue(onBorder);
    }

    @Test
    void emptyChartHasEmptyBounds() {
        Layout l = layout("flowchart TD");
        assertEquals(0, l.nodes().size());
        assertEquals(0, l.width());
    }

    @Test
    void spreadsEdgeEndpointsAlongSide() {
        Layout l = layout("flowchart TD\n  A --> B\n  A --> C\n  A --> D");
        NodeBox a = node(l, "A");
        double left = a.cx() - a.width() / 2;
        for (int k = 0; k < 3; k++) {
            Point p = l.edges().get(k).points().get(0);
            assertEquals(left + 10 + (a.width() - 20) * (k + 1) / 4, p.x(), 1e-6);
            assertEquals(a.cy() + a.height() / 2, p.y(), 1e-6);
        }
    }

    @Test
    void spreadsThreeArrowheadsIntoOneSide() {
        Layout l = layout("flowchart LR\n  A --> E\n  B --> E\n  C --> E");

        assertEndYs(l, 107, 119.5, 132);
    }

    @Test
    void spreadsFourArrowheadsIntoOneSide() {
        Layout l = layout("flowchart LR\n  A --> E\n  B --> E\n  C --> E\n  D --> E");

        assertEndYs(l, 149.5, 157 + 5.0 / 6, 166 + 1.0 / 6, 174.5);
    }

    @Test
    void spreadsBothSidesOfACrowdedNode() {
        Layout l = layout("flowchart LR\n  A --> E\n  B --> E\n  C --> E\n  E --> F\n  E --> G\n  E --> H");
        NodeBox e = node(l, "E");

        for (int k = 0; k < 3; k++) {
            double y = e.cy() + (k - 1) * (e.height() - 20) / 2;
            assertEquals(y, end(l, k).y(), 1e-6);
            assertEquals(y, l.edges().get(3 + k).points().get(0).y(), 1e-6);
        }
    }

    @Test
    void spreadsTheOtherSideOfACrowdedNodeWithoutArrowheadsThere() {
        Layout l = layout("flowchart LR\n  A --> E\n  B --> E\n  C --> E\n  E --- F\n  E --- G");
        NodeBox e = node(l, "E");

        assertEquals(e.cy() - e.height() / 2 + 10, l.edges().get(3).points().get(0).y(), 1e-6);
        assertEquals(e.cy() + e.height() / 2 - 10, l.edges().get(4).points().get(0).y(), 1e-6);
    }

    @Test
    void spreadsCrossesAndCircles() {
        for (String link : List.of("--x", "--o", "x--x", "o--o")) {
            String chart = "flowchart LR\n  A " + link + " E\n  B " + link + " E\n  C " + link + " E";

            assertOuterPortsInCorners(layout(chart));
        }
    }

    @Test
    void spreadsCrowdedPortsInTopBottomAndWithSubgraphs() {
        // the node is 152 wide, so it takes ten ports to bring them closer than an arrowhead
        String edges = "\n  A --> E\n  B --> E\n  C --> E\n  D --> E\n  F --> E\n  G --> E\n  H --> E"
                + "\n  I --> E\n  J --> E\n  K --> E";
        for (String chart : List.of("flowchart TB" + edges, "flowchart TB" + edges + "\n  subgraph S\n  Z\n  end")) {
            Layout l = layout(chart);
            NodeBox e = node(l, "E");

            assertEquals(e.cx() - e.width() / 2 + 10, end(l, 0).x(), 1e-6);
            assertEquals(e.cx() + e.width() / 2 - 10, end(l, 9).x(), 1e-6);
        }
    }

    @Test
    void countsABackEdgeOnTheSideItEnters() {
        Layout l = layout("flowchart LR\n  A --> E\n  B --> E\n  E --> C\n  C --> E");
        NodeBox e = node(l, "E");

        assertEquals(e.cy() - e.height() / 2 + 10, end(l, 0).y(), 1e-6);
        assertEquals(e.cy() + e.height() / 2 - 10, end(l, 1).y(), 1e-6);
    }

    @Test
    void keepsThePortsOfOpenLinks() {
        assertEvenPorts(layout("flowchart LR\n  A --- E\n  B --- E\n  C --- E"));
        assertEvenPorts(layout("flowchart LR\n  A --> E\n  B --> E\n  C --- E"));
    }

    @Test
    void keepsThePortsOfOutgoingArrows() {
        // the markers are at the far ends, so E has no arrowhead on this side
        Layout l = layout("flowchart LR\n  E --> A\n  E --> B\n  E --> C");
        NodeBox e = node(l, "E");

        assertEquals(e.cy() - (e.height() - 20) / 4, l.edges().get(0).points().get(0).y(), 1e-6);
    }

    @Test
    void keepsThePortsOfATallNode() {
        assertEvenPorts(layout("flowchart LR\n  E[a<br>b<br>c]\n  A --> E\n  B --> E\n  C --> E"));
    }

    @Test
    void comparesTheGapWithTheMarkersTheLookDraws() {
        // two text lines leave a gap of 11.5 px: narrower than the neo arrowhead, wider than the plain one
        String chart = "flowchart LR\n  E[a<br>b]\n  A e1@--> E\n  B e2@--> E\n  C e3@--> E";
        NodeBox e = node(layout(chart), "E");

        assertEndYs(layout(chart), e.cy() - (e.height() - 20) / 2, e.cy(), e.cy() + (e.height() - 20) / 2);
        assertEvenPorts(layout("---\nconfig:\n  look: classic\n---\n" + chart));
        assertEvenPorts(layout(chart + "\n  e1@{ animate: true }\n  e2@{ animate: true }\n  e3@{ animate: true }"));
    }

    private static Point end(Layout l, int edge) {
        List<Point> points = l.edges().get(edge).points();
        return points.get(points.size() - 1);
    }

    private static void assertEndYs(Layout l, double... ys) {
        for (int k = 0; k < ys.length; k++) {
            assertEquals(ys[k], end(l, k).y(), 1e-6);
        }
    }

    private static void assertOuterPortsInCorners(Layout l) {
        NodeBox e = node(l, "E");
        assertEndYs(l, e.cy() - e.height() / 2 + 10, e.cy(), e.cy() + e.height() / 2 - 10);
    }

    private static void assertEvenPorts(Layout l) {
        NodeBox e = node(l, "E");
        double gap = (e.height() - 20) / 4;
        assertEndYs(l, e.cy() - gap, e.cy(), e.cy() + gap);
    }

    @Test
    void diamondEdgeEndsSitOnTheOutlineAtThePort() {
        Layout l = layout("flowchart TD\n A{x} --> B\n A --> C\n A --> D");
        NodeBox a = l.nodes().get(0);
        for (EdgeRoute r : l.edges()) {
            Point p = r.points().get(0);
            double sum = Math.abs(p.x() - a.cx()) / (a.width() / 2) + Math.abs(p.y() - a.cy()) / (a.height() / 2);
            assertEquals(1.0, sum, 1e-6);
        }
    }

    @Test
    void edgeLabelSitsMidGapAtTheTargetPortCoordinate() {
        Layout l = layout("flowchart TD\n A(x) -->|hi| B\n A --> C");
        EdgeRoute r = l.edges().get(0);
        Point a = r.points().get(0);
        Point b = r.points().get(r.points().size() - 1);
        assertEquals(b.x(), r.label().x(), 1e-6);
        assertEquals((a.y() + b.y()) / 2, r.label().y(), 1e-6);
    }

    @Test
    void placesLoneNodeAtMeanOfItsNeighbours() {
        Layout l = layout("flowchart TD\n  A --> B\n  B --> C\n  C --> D\n  D --> B\n  B --> E");
        assertEquals((node(l, "C").cx() + node(l, "B").cx()) / 2, node(l, "D").cx(), 1e-6);
    }

    @Test
    void keepsEdgeLabelOneSpacingAboveTargetInWideGap() {
        Layout l = layout("flowchart TD\n  A --> B\n  B -- yes --> C\n  C --> D\n  D --> B\n  B -- no ----> E");
        NodeBox c = node(l, "C");
        EdgeRoute r = l.edges().stream().filter(e -> e.labelWidth() > 0).findFirst().orElseThrow();
        assertEquals(c.cy() - c.height() / 2 - 40 - r.labelHeight() / 2, r.label().y(), 1e-6);
    }

    @Test
    void keepsEdgeLabelOneSpacingFromTargetInLeftRight() {
        Layout l = layout("flowchart LR\n  A --> B\n  B -- yes --> C\n  C --> D\n  D --> B\n  B -- no ----> E");
        NodeBox c = node(l, "C");
        EdgeRoute r = l.edges().stream().filter(e -> e.labelWidth() > 0).findFirst().orElseThrow();
        assertEquals(c.cx() - c.width() / 2 - 40 - r.labelWidth() / 2, r.label().x(), 1e-6);
    }

    @Test
    void keepsEdgeLabelOneSpacingFromTargetInBottomTop() {
        Layout l = layout("flowchart BT\n  A --> B\n  B -- yes --> C\n  C --> D\n  D --> B\n  B -- no ----> E");
        NodeBox c = node(l, "C");
        EdgeRoute r = l.edges().stream().filter(e -> e.labelWidth() > 0).findFirst().orElseThrow();
        assertEquals(c.cy() + c.height() / 2 + 40 + r.labelHeight() / 2, r.label().y(), 1e-6);
    }

    @Test
    void centresLoneNodeInsideSubgraphOnItsNeighbours() {
        Layout l = layout("flowchart TD\n  subgraph S\n    B\n    C\n    D\n  end\n  A --> B\n  A --> C\n  B --> D\n  C --> D");
        assertEquals((node(l, "B").cx() + node(l, "C").cx()) / 2, node(l, "D").cx(), 1e-6);
    }

    @Test
    void laysOutSelfContainedSubgraphsAsOneBlock() {
        Layout l = layout("flowchart LR\n  subgraph TOP\n    direction TB\n    subgraph B1\n      direction RL\n"
                + "      i1 --> f1\n    end\n    subgraph B2\n      direction BT\n      i2 --> f2\n    end\n  end\n"
                + "  A --> TOP --> B\n  B1 --> B2");
        ClusterBox top = l.clusters().stream().filter(c -> c.id().equals("TOP")).findFirst().orElseThrow();
        assertEquals(204, top.x(), 0.5);
        assertEquals(12, top.y(), 0.5);
        assertEquals(424, top.width(), 0.5);
        assertEquals(399, top.height(), 0.5);
        assertEquals(88, node(l, "A").cx(), 0.5);
        assertEquals(211.5, node(l, "A").cy(), 0.5);
        assertEquals(744, node(l, "B").cx(), 0.5);
        assertTrue(node(l, "i1").cx() > node(l, "f1").cx());
    }

    @Test
    void keepsAChainThatEntersASubgraphOnOneLine() {
        Layout l = layout("flowchart LR\n  A[One] --> B[Two]\n  subgraph g [Group]\n    B --> C{Three}\n  end");
        assertEquals(node(l, "A").cy(), node(l, "B").cy(), 1e-6);
        assertEquals(node(l, "B").cy(), node(l, "C").cy(), 1e-6);
        assertEquals(597, l.width(), 1);
    }

    @Test
    void placesSubgraphBlocksInReverseDeclarationOrderAcrossTheDirection() {
        Layout l = layout("flowchart LR\n  subgraph One\n    a --> b\n  end\n  subgraph Two\n    c --> d\n  end");
        assertTrue(node(l, "c").cy() < node(l, "a").cy());
    }

    @Test
    void routesCrossOffsetEdgeWithTwoBends() {
        Layout l = layout("flowchart LR\n  A ==> B\n  A --> C");
        for (EdgeRoute r : l.edges()) {
            assertEquals(4, r.points().size());
            assertEquals(r.points().get(0).y(), r.points().get(1).y(), 1e-6);
            assertEquals(r.points().get(1).x(), r.points().get(2).x(), 1e-6);
            assertEquals(r.points().get(2).y(), r.points().get(3).y(), 1e-6);
        }
    }

    @Test
    void jogsTwentyAfterSourceBox() {
        Layout l = layout("flowchart TD\n  A --> B\n  A --> C");
        NodeBox a = node(l, "A");
        boolean jogged = false;
        for (EdgeRoute r : l.edges()) {
            if (r.points().size() == 4) {
                jogged = true;
                assertEquals(a.cy() + a.height() / 2 + 20, r.points().get(1).y(), 1e-6);
            }
        }
        assertTrue(jogged);
    }

    @Test
    void edgesEndOnTheTriangleOutline() {
        String edges = "\n A --> N@{shape: tri, label: \"some node\"}\n B --> N\n N --> C\n N --> D";
        Layout lr = layout("flowchart LR" + edges);
        NodeBox n = node(lr, "N");
        double x = n.cx() - n.width() / 2 - 204;
        double y = n.cy() - n.height() / 2 - 12;
        double[][] expected = {{259.3, 72.3}, {234.2, 122.7}, {319.7, 72.3}, {344.8, 122.7}};
        for (int i = 0; i < 4; i++) {
            List<Point> points = edge(lr, i).points();
            Point end = points.get(i < 2 ? points.size() - 1 : 0);
            assertEquals(expected[i][0] + x, end.x(), 0.5, "x of edge " + i);
            assertEquals(expected[i][1] + y, end.y(), 0.5, "y of edge " + i);
        }
        assertEndsOnSides(layout("flowchart RL" + edges), true);
        assertEndsOnSides(layout("flowchart LR\n subgraph S" + edges + "\n end"), false);
    }

    @Test
    void outlineEndsDoNotChangeTheChosenArrangement() {
        // RL with crossing frames: the root arrangement rejects edges that enter a node box
        String two = "node text node text";
        String three = two + " node text";
        Layout l = layout("flowchart RL\n N0[" + two + "]\n N1((" + three + "))\n N2(node text)\n"
                + " N4@{shape: tri, label: \"" + three + "\"}\n N5[(node text)]\n"
                + " N3@{shape: bolt}\n N6@{shape: bolt}\n N7(((node text)))\n"
                + " N8@{shape: flip-tri, label: \"node text\"}\n"
                + " subgraph S\n N0\n N1\n end\n subgraph T\n N2\n N3\n N4\n N5\n N6\n N7\n N8\n end\n"
                + " N4 -->|label 0 with a longer text| N2\n N8 --> N3\n N1 --> N4\n N6 --> S");
        ClusterBox s = l.clusters().get(0);
        ClusterBox t = l.clusters().get(1);
        assertTrue(s.x() >= t.x() + t.width(), "the frames stay side by side: " + l.clusters());
    }

    /** Asserts that the edges 0 and 1 end, and 2 and 3 start, on the slanted sides of the triangle N. */
    private static void assertEndsOnSides(Layout l, boolean reversed) {
        NodeBox n = node(l, "N");
        for (int i = 0; i < 4; i++) {
            List<Point> points = edge(l, i).points();
            Point end = points.get(i < 2 ? points.size() - 1 : 0);
            // half the width of an upright triangle at the height of the end
            double half = (end.y() - (n.cy() - n.height() / 2)) / n.height() * n.width() / 2;
            double side = (i < 2) == reversed ? 1 : -1;
            assertEquals(n.cx() + side * half, end.x(), 1e-6, "x of edge " + i);
            assertTrue(half < n.width() / 2 - 1, "the port is inside the triangle");
        }
    }

    private static EdgeRoute edge(Layout l, int index) {
        return l.edges().stream().filter(e -> e.index() == index).findFirst().orElseThrow();
    }

    private static void assertPoints(EdgeRoute route, double... coordinates) {
        assertEquals(coordinates.length / 2, route.points().size());
        for (int i = 0; i < route.points().size(); i++) {
            assertEquals(coordinates[2 * i], route.points().get(i).x(), 1e-6, "x of point " + i);
            assertEquals(coordinates[2 * i + 1], route.points().get(i).y(), 1e-6, "y of point " + i);
        }
    }

    @Test
    void routesCrossingEdgesInThreeChannels() {
        Layout l = layout("flowchart TB\n A & B--> C & D");
        assertPoints(edge(l, 0), 66, 57, 66, 137);
        assertPoints(edge(l, 1), 110, 57, 110, 97, 258, 97, 258, 137);
        assertPoints(edge(l, 2), 258, 57, 258, 77, 184, 77, 184, 117, 110, 117, 110, 137);
        assertPoints(edge(l, 3), 302, 57, 302, 137);
    }

    @Test
    void routesCrossingEdgesLeftToRightInTransposedChannels() {
        Layout l = layout("flowchart LR\n A & B--> C & D");
        double ends = node(l, "A").cx() + 76;
        EdgeRoute straight = edge(l, 0);
        assertEquals(2, straight.points().size());
        EdgeRoute over = edge(l, 1);
        assertEquals(4, over.points().size());
        assertEquals(ends + 40, over.points().get(1).x(), 1e-6);
        EdgeRoute split = edge(l, 2);
        assertEquals(6, split.points().size());
        assertEquals(ends + 20, split.points().get(1).x(), 1e-6);
        assertEquals(ends + 60, split.points().get(3).x(), 1e-6);
        assertEquals(77, split.points().get(2).y(), 1e-6);
        assertEquals(77, split.points().get(3).y(), 1e-6);
    }

    @Test
    void mirrorsTheChannelsForBottomToTop() {
        Layout l = layout("flowchart BT\n A & B--> C & D");
        double top = node(l, "A").cy() - 22.5;
        assertPoints(edge(l, 1), 110, top, 110, top - 40, 258, top - 40, 258, top - 80);
        EdgeRoute split = edge(l, 2);
        assertEquals(top - 20, split.points().get(1).y(), 1e-6);
        assertEquals(top - 60, split.points().get(3).y(), 1e-6);
        assertEquals(184, split.points().get(2).x(), 1e-6);
    }

    @Test
    void sizesTheGapByTheNumberOfSlots() {
        Layout l = layout("flowchart TB\n A & B--> C & D & E");
        assertEquals(node(l, "A").cy() + 45 + 100, node(l, "C").cy());
        EdgeRoute first = edge(l, 0);
        assertEquals(node(l, "A").cy() + 22.5 + 20, first.points().get(1).y(), 1e-6);
        assertEquals(node(l, "C").cy() - 22.5, first.points().get(3).y(), 1e-6);
    }

    @Test
    void keepsASingleJogForEdgesThatSkipARank() {
        Layout l = layout("flowchart TB\n A --> B --> C\n A --> C\n D --> C");
        NodeBox a = node(l, "A");
        EdgeRoute skipping = edge(l, 2);
        assertEquals(4, skipping.points().size());
        assertEquals(a.cy() + 22.5 + 20, skipping.points().get(1).y(), 1e-6);
    }

    @Test
    void alignsLayerByEdgeRatio() {
        Layout l = layout("flowchart TB\n  A --> B\n  A --> C\n  C --> D\n  X{{wide}} --> C");
        NodeBox b = node(l, "B");
        NodeBox c = node(l, "C");
        // B only has an incoming edge (ratio 0), so its top sits on the band start
        // C has two incoming and one outgoing edge (ratio 1/3)
        double bandTop = Math.min(b.cy() - b.height() / 2, c.cy() - c.height() / 2);
        assertEquals(bandTop, b.cy() - b.height() / 2, 1e-9);
        assertEquals(bandTop + (Math.max(b.height(), c.height()) - c.height()) / 3,
                c.cy() - c.height() / 2, 1e-9);
    }

    @Test
    void measuresEntityCodesDecodedInMarkdownEdgeLabels() {
        EdgeRoute coded = layout("flowchart LR\n  A -->|\"`x #35;#35;#35; y`\"| B").edges().get(0);
        EdgeRoute plain = layout("flowchart LR\n  A -->|\"`x ### y`\"| B").edges().get(0);
        assertEquals(plain.labelWidth(), coded.labelWidth(), 1e-9);
        assertEquals(plain.labelHeight(), coded.labelHeight(), 1e-9);
    }

    @Test
    void measuresIconsInEdgeLabels() {
        double icon = layout("flowchart LR\n  A -->|fa:fa-ban no| B").edges().get(0).labelWidth();
        double text = layout("flowchart LR\n  A -->|no| B").edges().get(0).labelWidth();
        assertTrue(icon > text);
    }

    private static double onPath(EdgeRoute e) {
        double best = Double.MAX_VALUE;
        for (int i = 1; i < e.points().size(); i++) {
            Point p = e.points().get(i - 1);
            Point q = e.points().get(i);
            double dx = q.x() - p.x();
            double dy = q.y() - p.y();
            double length = dx * dx + dy * dy;
            double t = length == 0 ? 0 : ((e.label().x() - p.x()) * dx + (e.label().y() - p.y()) * dy) / length;
            t = Math.max(0, Math.min(1, t));
            best = Math.min(best, Math.hypot(p.x() + t * dx - e.label().x(), p.y() + t * dy - e.label().y()));
        }
        return best;
    }

    /** The free space between a label box and a box around (cx, cy); negative when they intersect. */
    private static double clearance(EdgeRoute e, double cx, double cy, double width, double height) {
        return Math.max(Math.abs(e.label().x() - cx) - (e.labelWidth() + width) / 2,
                Math.abs(e.label().y() - cy) - (e.labelHeight() + height) / 2);
    }

    private static void assertLabelsApart(String source) {
        Layout l = layout(source);
        for (EdgeRoute e : l.edges()) {
            assertTrue(onPath(e) <= 1, "label off its route: " + e);
            for (EdgeRoute other : l.edges()) {
                if (other.index() > e.index()) {
                    double free = clearance(e, other.label().x(), other.label().y(), other.labelWidth(),
                            other.labelHeight());
                    assertTrue(free >= 4, "labels too close: " + e + " and " + other);
                }
            }
            for (NodeBox n : l.nodes()) {
                assertTrue(clearance(e, n.cx(), n.cy(), n.width(), n.height()) >= 0, "label on node " + n.id());
            }
            assertTrue(e.label().x() - e.labelWidth() / 2 >= l.x()
                    && e.label().x() + e.labelWidth() / 2 <= l.x() + l.width()
                    && e.label().y() - e.labelHeight() / 2 >= l.y()
                    && e.label().y() + e.labelHeight() / 2 <= l.y() + l.height(), "label outside: " + e);
        }
    }

    @Test
    void labelledLongEdgesGoAroundNodes() {
        for (String direction : new String[] {"TB", "BT", "LR", "RL"}) {
            for (String edges : new String[] {
                    "A-->B-->C; A-->|skip|C",
                    "A{ok?}-->|yes|B-->C; A-->|no|C",
                    "A-->B-->C-->D; A-->|skip|D",
                    "A-->B-->C; C-->|retry|A",
                    // a short label wider than its lower node, beside the lane
                    "A-->|a label that is much wider than its node|B-->C; A-->|skip|C",
                    "A-->B-->C; A-->|the first way round|C; A-->|the second way round|C"}) {
                String source = "flowchart " + direction + "; " + edges;
                assertEdgesAroundNodes(source, direction.equals("LR") || direction.equals("RL") ? 0.51 : 0.01);
            }
        }
    }

    private static void assertEdgesAroundNodes(String source, double off) {
        Flowchart chart = FlowchartParser.parse(source);
        Layout l = NaiveLayout.layout(chart);
        for (EdgeRoute e : l.edges()) {
            FlowEdge edge = chart.edges().get(e.index());
            for (NodeBox n : l.nodes()) {
                for (int i = 1; i < e.points().size(); i++) {
                    Point p = e.points().get(i - 1);
                    Point q = e.points().get(i);
                    boolean apart = Math.max(p.x(), q.x()) <= n.cx() - n.width() / 2
                            || Math.min(p.x(), q.x()) >= n.cx() + n.width() / 2
                            || Math.max(p.y(), q.y()) <= n.cy() - n.height() / 2
                            || Math.min(p.y(), q.y()) >= n.cy() + n.height() / 2;
                    assertTrue(apart || n.id().equals(edge.from()) || n.id().equals(edge.to()),
                            source + ": edge " + e.index() + " crosses " + n.id());
                }
                assertTrue(e.labelWidth() == 0 || clearance(e, n.cx(), n.cy(), n.width(), n.height()) >= 0,
                        source + ": label of edge " + e.index() + " on " + n.id());
            }
            if (e.labelWidth() > 0) {
                assertTrue(onPath(e) <= off, source + ": label off its route: " + e);
                for (EdgeRoute o : l.edges()) {
                    assertTrue(o.index() <= e.index() || o.labelWidth() == 0
                            || clearance(e, o.label().x(), o.label().y(), o.labelWidth(), o.labelHeight()) >= 0,
                            source + ": labels " + e.index() + " and " + o.index());
                }
            }
        }
    }

    @Test
    void keepsLabelsOfOppositeEdgesApartLeftToRight() {
        assertLabelsApart("flowchart LR\nA[x] -- go --> B[y]\nB -- back --> A");
    }

    @Test
    void keepsLabelsOfOppositeEdgesApartTopToBottom() {
        assertLabelsApart("flowchart TB\nA[x] -- go --> B[y]\nB -- back --> A");
    }

    @Test
    void keepsLabelsOfThreeParallelEdgesApartLeftToRight() {
        assertLabelsApart("flowchart LR\nA[x] -- first label --> B[y]\nA -- second label --> B\n"
                + "A -- third label --> B");
    }

    @Test
    void keepsLabelsOfThreeParallelEdgesApartRightToLeft() {
        assertLabelsApart("flowchart RL\nA[x] -- first label --> B[y]\nA -- second label --> B\n"
                + "A -- third label --> B");
    }

    @Test
    void keepsLabelsOfParallelEdgesApartTopToBottom() {
        assertLabelsApart("flowchart TB\nA[x] -- first label --> B[y]\nA -- second label --> B");
    }

    @Test
    void keepsLabelsApartWhenTwoPairsShareTheirLowerNode() {
        assertLabelsApart("flowchart TB\nA -- a --> B\nA -- b --> B\nD -- c --> B\nD -- d --> B");
    }

    @Test
    void makesRoomForParallelLabelsNextToANeighbor() {
        assertLabelsApart("flowchart TB\nA -- a --> B\nA -- b --> B\nA -- c --> C");
    }

    @Test
    void spacesLabelsOfParallelEdgesByTheEdgeSpacing() {
        List<EdgeRoute> edges =
                layout("flowchart TB\nA[x] -- first label --> B[y]\nA -- second label --> B").edges();
        EdgeRoute first = edges.get(0);
        EdgeRoute second = edges.get(1);
        assertEquals(20, second.label().x() - first.label().x()
                - (first.labelWidth() + second.labelWidth()) / 2, 0.01);
    }

    @Test
    void labelsIntoTheSameNodeDoNotOverlap() {
        assertLabelsApart("flowchart LR\nN1-->|x|N3\nN5-->|skip|N3");
        assertLabelsApart("flowchart TB\nN1-->|a longer label here|N3\nN5-->|a longer label there|N3");
        assertLabelsApart("flowchart BT\nN1-->|a longer label here|N3\nN5-->|a longer label there|N3");
        assertLabelsApart("flowchart RL\nN1-->|x|N3\nN5-->|skip|N3\nN7-->|more|N3");
    }

    @Test
    void labelsThatFitKeepTheirPlace() {
        List<EdgeRoute> edges = layout("flowchart TB\nN1-->|x|N3\nN5-->|skip|N3").edges();
        assertEquals(162, edges.get(0).label().x(), 0.5);
        assertEquals(206, edges.get(1).label().x(), 0.5);
    }

    @Test
    void keepsRoutesWhenMovingTheLabelsWouldMakeTheLinesWorse() {
        // each move would gain a shared stretch, a crossing or a line through a label
        for (String source : new String[] {
                "flowchart TB\nN3-->|a longer label there|N9\nN8-->|a longer label here|N9\nN1-->N9\nN4-->N7",
                "flowchart RL\nN2-->N7\nN2-->|yes|N7\nN1-->|a longer label there|N7",
                "flowchart LR\nN1-->|a longer label here|N8\nN5-->|y|N8\nN5-->N8\nN3-->N8"}) {
            boolean vertical = source.startsWith("flowchart TB");
            for (EdgeRoute e : layout(source).edges()) {
                Point end = e.points().get(e.points().size() - 1);
                if (e.labelWidth() > 0) {
                    assertEquals(vertical ? end.x() : end.y() - 0.5, vertical ? e.label().x() : e.label().y(), 0.01,
                            source);
                }
            }
        }
    }
}
