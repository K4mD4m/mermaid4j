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
}
