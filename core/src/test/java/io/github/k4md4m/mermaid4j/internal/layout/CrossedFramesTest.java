// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CrossedFramesTest {

    private static CrossedFrames frames(String source) {
        Flowchart chart = FlowchartParser.parse(source);
        Map<String, double[]> sizes = new HashMap<>();
        for (var node : chart.nodes()) {
            sizes.put(node.id(), new double[] {60, 30});
        }
        return CrossedFrames.of(chart, sizes);
    }

    @Test
    void framesForARootAFeedbackEdgeThatStartsAtASubgraph() {
        Flowchart chart = FlowchartParser.parse("""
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
                """);
        Map<String, double[]> sizes = new HashMap<>();
        chart.nodes().forEach(n -> sizes.put(n.id(), new double[] {152, 45, 0, 0}));

        assertTrue(CrossedFrames.of(chart, sizes).blocks().isEmpty());
        assertEquals(Set.of("one", "three"), CrossedFrames.forRoot(chart, sizes).blocks().keySet());
    }

    @Test
    void framesCrossedSubgraphWithMarginOnPortSide() {
        CrossedFrames result = frames("""
                flowchart TB
                    c1-->a2
                    subgraph one
                    a1-->a2
                    end
                """);
        SubgraphBlocks.Block block = result.blocks().get("one");
        double[] frame = block.rects().get("one");
        assertEquals(10, frame[1]);
        assertEquals(frame[3] + 10, block.height());
        assertEquals(List.of("one"), result.edges().stream().map(e -> e.to()).toList());
        assertTrue(result.offsets().get(0)[1] != 0);
    }

    private static void assertRoute(String source, int edge, double... xy) {
        List<Point> points = NaiveLayout.layout(FlowchartParser.parse(source)).edges().get(edge).points();
        assertEquals(xy.length / 2, points.size(), points.toString());
        for (int i = 0; i < points.size(); i++) {
            assertEquals(xy[2 * i], points.get(i).x(), 1, points.toString());
            assertEquals(xy[2 * i + 1], points.get(i).y(), 1, points.toString());
        }
    }

    @Test
    void routesEdgesIntoCrossedFrameOnPortLine() {
        String source = """
                flowchart TB
                    c1-->a2
                    subgraph ide1 [one]
                    a1-->a2
                    end
                """;
        assertRoute(source, 0, 200, 57, 200, 97, 200, 230, 177.7, 230, 177.7, 260);
        assertRoute(source, 1, 112, 200, 112, 230, 134.3, 230, 134.3, 260);
    }

    @Test
    void routesEdgesBetweenCrossedFramesOnPortLines() {
        String source = """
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
                """;
        assertRoute(source, 0, 177.7, 105, 177.7, 135, 200, 135, 200, 244, 200, 284, 200, 417, 177.7, 417,
                177.7, 447);
        assertRoute(source, 3, 134.3, 105, 134.3, 135, 112, 135, 112, 165);
    }

    @Test
    void placesLabelOfCrossingEdgeOnItsRoute() {
        for (String direction : List.of("TB", "BT", "LR", "RL")) {
            Layout layout = NaiveLayout.layout(FlowchartParser.parse("flowchart " + direction + """

                        c1-->|go|a2
                        subgraph one
                        a1-->a2
                        end
                        subgraph three
                        c1-->c2
                        end
                    """));
            EdgeRoute route = layout.edges().get(0);
            boolean vertical = direction.equals("TB") || direction.equals("BT");
            // an LR or RL label sits 0.5 px above its line
            Point label = new Point(route.label().x(), route.label().y() + (vertical ? 0 : 0.5));
            boolean onRoute = false;
            for (int i = 1; i < route.points().size(); i++) {
                Point p = route.points().get(i - 1);
                Point q = route.points().get(i);
                onRoute |= label.x() >= Math.min(p.x(), q.x()) - 0.1 && label.x() <= Math.max(p.x(), q.x()) + 0.1
                        && label.y() >= Math.min(p.y(), q.y()) - 0.1 && label.y() <= Math.max(p.y(), q.y()) + 0.1;
            }
            assertTrue(onRoute, direction + " " + label + " " + route.points());
        }
    }

    @Test
    void routesThroughFrameBordersInEveryDirection() {
        for (String direction : List.of("TB", "BT", "LR", "RL")) {
            Layout layout = NaiveLayout.layout(FlowchartParser.parse("flowchart " + direction + """

                        c1-->a2
                        subgraph one
                        a1-->a2
                        end
                        subgraph three
                        c1-->c2
                        end
                    """));
            boolean vertical = direction.equals("TB") || direction.equals("BT");
            int sign = direction.equals("BT") || direction.equals("RL") ? -1 : 1;
            List<Point> points = layout.edges().get(0).points();
            for (int i = 1; i < points.size(); i++) {
                Point p = points.get(i - 1);
                Point q = points.get(i);
                assertTrue(Math.abs(p.x() - q.x()) < 0.01 || Math.abs(p.y() - q.y()) < 0.01,
                        direction + " " + points);
                assertTrue(sign * (vertical ? q.y() - p.y() : q.x() - p.x()) >= -0.01, direction + " " + points);
            }
            // 10 px beyond the frame it leaves and 10 px before the frame it enters
            for (ClusterBox frame : layout.clusters()) {
                double start = vertical ? frame.y() : frame.x();
                double end = start + (vertical ? frame.height() : frame.width());
                boolean leaving = frame.id().equals("three");
                double expected = (sign > 0) == leaving ? end + 10 : start - 10;
                assertTrue(points.stream().anyMatch(p -> Math.abs((vertical ? p.y() : p.x()) - expected) < 0.01),
                        direction + " " + frame.id() + " " + points);
            }
        }
    }

    @Test
    void liftsEdgesBetweenBlocksAndDropsEdgesWithinOne() {
        CrossedFrames result = frames("""
                flowchart LR
                    subgraph one
                    a1-->a2
                    end
                    subgraph two
                    b1
                    end
                    a2-->b1
                """);
        assertEquals(1, result.edges().size());
        assertEquals("one", result.edges().get(0).from());
        assertEquals("two", result.edges().get(0).to());
    }

    @Test
    void placesFramesAndReturnEdgeLikeTheReference() {
        Layout layout = NaiveLayout.layout(FlowchartParser.parse("""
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
                """));
        double[][] frames = {{12, 38.9, 404, 182.15}, {554, 32.07, 412, 212}, {1026, 12, 192, 157.15}};
        for (int i = 0; i < frames.length; i++) {
            ClusterBox c = layout.clusters().get(i);
            assertEquals(frames[i][0], c.x(), 1, c.toString());
            assertEquals(frames[i][1], c.y(), 1, c.toString());
            assertEquals(frames[i][2], c.width(), 1, c.toString());
            assertEquals(frames[i][3], c.height(), 1, c.toString());
        }
        double[][] centres = {{112, 154.47}, {320, 154.47}, {654, 106.47}, {866, 197.57}, {866, 102.57},
            {1122, 102.57}};
        for (int i = 0; i < centres.length; i++) {
            NodeBox node = layout.nodes().get(i);
            assertEquals(centres[i][0], node.cx(), 1, node.toString());
            assertEquals(centres[i][1], node.cy(), 1, node.toString());
        }
        EdgeRoute back = layout.edges().get(5);
        assertEquals(790, back.points().get(0).x(), 1);
        assertEquals(201.47, back.points().get(0).y(), 1);
        assertEquals(188, back.points().get(back.points().size() - 1).x(), 1);
        assertEquals(160.32, back.points().get(back.points().size() - 1).y(), 1);
        assertEquals(485, back.label().x(), 1);
    }

    @Test
    void routesLabelledFeedbackEdgeBackBetweenFramesInEveryDirection() {
        for (String direction : List.of("TB", "BT", "LR", "RL")) {
            Layout layout = NaiveLayout.layout(FlowchartParser.parse("flowchart " + direction + """

                        subgraph one
                        a1
                        a2
                        end
                        subgraph two
                        b1-->b2
                        end
                        a1-->b1
                        b2-->|go|a2
                    """));
            boolean vertical = direction.equals("TB") || direction.equals("BT");
            int sign = direction.equals("BT") || direction.equals("RL") ? -1 : 1;
            ClusterBox one = layout.clusters().get(0);
            ClusterBox two = layout.clusters().get(1);
            EdgeRoute back = layout.edges().get(2);
            List<Point> points = back.points();

            // {start, end} along the chart direction and on the cross axis
            double[] first = along(one, vertical, sign);
            double[] second = along(two, vertical, sign);
            double extent = vertical ? back.labelHeight() : back.labelWidth();
            assertEquals(100 + extent, second[0] - first[1], 0.01, direction);
            double label = sign * (vertical ? back.label().y() : back.label().x());
            assertTrue(label - extent / 2 > first[1] && label + extent / 2 < second[0], direction);

            for (int i = 1; i < points.size(); i++) {
                Point p = points.get(i - 1);
                Point q = points.get(i);
                assertTrue(Math.abs(p.x() - q.x()) < 0.01 || Math.abs(p.y() - q.y()) < 0.01,
                        direction + " " + points);
                assertTrue(sign * (vertical ? q.y() - p.y() : q.x() - p.x()) <= 0.01, direction + " " + points);
            }
            for (double expected : new double[] {first[1] + 10, second[0] - 10}) {
                assertTrue(points.stream().anyMatch(p -> Math.abs(sign * (vertical ? p.y() : p.x()) - expected)
                        < 0.01), direction + " " + points);
            }

            assertEquals(lineMidpoint(layout, first[1] + 10, vertical, sign),
                    lineMidpoint(layout, second[0] - 10, vertical, sign), 0.1, direction);

            double last = 0;
            for (NodeBox node : layout.nodes().subList(2, 4)) {
                last = Math.max(last, vertical ? node.cx() + node.width() / 2 : node.cy() + node.height() / 2);
            }
            assertEquals(last + 24, vertical ? two.x() + two.width() : two.y() + two.height(), 0.01, direction);
        }
    }

    /** {start, end} of a frame in the direction of the chart. */
    private static double[] along(ClusterBox frame, boolean vertical, int sign) {
        double start = vertical ? frame.y() : frame.x();
        double end = start + (vertical ? frame.height() : frame.width());
        return sign > 0 ? new double[] {start, end} : new double[] {-end, -start};
    }

    /** The middle of the two port lines that cross the main-axis position {@code at}. */
    private static double lineMidpoint(Layout layout, double at, boolean vertical, int sign) {
        double sum = 0;
        for (int edge = 1; edge <= 2; edge++) {
            for (Point p : layout.edges().get(edge).points()) {
                if (Math.abs(sign * (vertical ? p.y() : p.x()) - at) < 0.01) {
                    sum += vertical ? p.x() : p.y();
                    break;
                }
            }
        }
        return sum / 2;
    }

    @Test
    void feedbackEdgeSharingPortLineTakesFallback() {
        for (String direction : List.of("TB", "LR")) {
            String source = "flowchart " + direction + """

                        subgraph A
                        a1
                        end
                        subgraph B
                        b1
                        end
                        a1-->|req|b1
                        b1-->|resp|a1
                    """;
            assertTrue(frames(source).blocks().isEmpty(), direction);
            List<EdgeRoute> edges = NaiveLayout.layout(FlowchartParser.parse(source)).edges();
            Point req = edges.get(0).points().get(0);
            Point resp = edges.get(1).points().get(0);
            double apart = direction.equals("TB") ? req.x() - resp.x() : req.y() - resp.y();
            assertTrue(Math.abs(apart) > 1, direction + " " + req + " " + resp);
        }
    }

    @Test
    void feedbackEdgeToSubgraphTakesFallback() {
        CrossedFrames result = frames("""
                flowchart TB
                    subgraph one
                    a1
                    end
                    subgraph two
                    b1
                    end
                    a1-->b1
                    b1-->one
                """);
        assertTrue(result.blocks().isEmpty());
        assertEquals("one", result.edges().get(1).to());
    }

    @Test
    void feedbackEdgeTakesFallback() {
        CrossedFrames result = frames("""
                flowchart TB
                    subgraph one
                    a1
                    a2
                    end
                    a1-->x
                    x-->a2
                """);
        assertTrue(result.blocks().isEmpty());
        assertEquals(2, result.edges().size());
    }

    @Test
    void selfContainedChildTakesFallback() {
        CrossedFrames result = frames("""
                flowchart TB
                    subgraph outer
                    subgraph inner
                    b1
                    end
                    a1
                    end
                    x-->a1
                """);
        assertTrue(result.blocks().isEmpty());
    }

    @Test
    void ignoresOwnDirectionOfCrossedSubgraph() {
        String source = """
                flowchart %s
                    X --> C
                    subgraph one [Backend]
                    direction %s
                    C --> D
                    end
                    D --> Y
                """;
        for (String[] c : new String[][] {{"TD", "LR"}, {"TD", "BT"}, {"LR", "TB"}, {"RL", "TB"}}) {
            assertSameAsWithoutDirection(source.formatted(c[0], c[1]));
        }
        String svg = Mermaid.render(source.formatted("TD", "LR"));
        assertTrue(svg.contains(" 216 392\""), svg.substring(0, 300));
    }

    @Test
    void ignoresOwnDirectionUnderTitleWiderThanMembers() {
        assertSameAsWithoutDirection("""
                flowchart RL
                    X --> C
                    subgraph one [A very very long subgraph title that is much wider than nodes]
                    direction TB
                    C --> D
                    end
                """);
    }

    @Test
    void keepsOwnDirectionOfSelfContainedSubgraphBesideCrossedOne() {
        Layout layout = NaiveLayout.layout(FlowchartParser.parse("""
                flowchart TD
                    X --> C
                    subgraph one
                    direction LR
                    C --> D
                    end
                    subgraph two
                    direction LR
                    E --> F
                    end
                """));
        Map<String, NodeBox> nodes = new HashMap<>();
        layout.nodes().forEach(n -> nodes.put(n.id(), n));
        assertEquals(nodes.get("C").cx(), nodes.get("D").cx(), 1);
        assertEquals(nodes.get("E").cy(), nodes.get("F").cy(), 1);
    }

    @Test
    void crossedSubgraphWithNestedOneStillTakesFallback() {
        for (String edge : List.of("x-->a1", "x-->b1")) {
            CrossedFrames result = frames("""
                    flowchart TB
                        subgraph one
                        direction LR
                        subgraph two
                        direction BT
                        b1-->b2
                        end
                        a1
                        end
                        %s
                    """.formatted(edge));
            assertTrue(result.blocks().isEmpty(), edge);
        }
    }

    private static void assertSameAsWithoutDirection(String source) {
        Layout own = NaiveLayout.layout(FlowchartParser.parse(source));
        Layout plain = NaiveLayout.layout(FlowchartParser.parse(source.replaceAll("direction \\w+", "")));
        assertEquals(plain.nodes(), own.nodes(), source);
        assertEquals(plain.clusters(), own.clusters(), source);
    }

    @Test
    void titleWiderThanMembersWidensFrame() {
        CrossedFrames result = frames("""
                flowchart TB
                    c1-->a2
                    subgraph one [A very very long subgraph title that is much wider than nodes]
                    a1-->a2
                    end
                """);
        assertTrue(result.blocks().get("one").width() > 400);
    }

    @Test
    void crossedSubgraphInsideAnotherTakesFallback() {
        CrossedFrames result = frames("""
                flowchart TB
                    subgraph O
                    o0
                    subgraph s0
                    n0
                    end
                    subgraph s1
                    n1
                    end
                    end
                    n2
                    n0-->n1
                """);
        assertTrue(result.blocks().isEmpty());
        assertEquals(1, result.edges().size());
    }
}
