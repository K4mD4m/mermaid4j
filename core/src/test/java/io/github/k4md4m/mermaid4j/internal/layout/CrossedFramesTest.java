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
