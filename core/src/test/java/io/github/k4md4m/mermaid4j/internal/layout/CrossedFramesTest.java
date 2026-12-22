// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    void differingDirectionTakesFallback() {
        CrossedFrames result = frames("""
                flowchart TB
                    subgraph one
                    direction LR
                    a1-->a2
                    end
                    x-->a1
                """);
        assertTrue(result.blocks().isEmpty());
    }

    @Test
    void titleWiderThanFrameTakesFallback() {
        CrossedFrames result = frames("""
                flowchart TB
                    c1-->a2
                    subgraph one [A very very long subgraph title that is much wider than nodes]
                    a1-->a2
                    end
                """);
        assertTrue(result.blocks().isEmpty());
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
