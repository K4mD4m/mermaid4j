// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class RenderOptionsTest {

    private static String chain(int edges) {
        StringBuilder sb = new StringBuilder("flowchart TD\n");
        for (int i = 0; i < edges; i++) {
            sb.append("n").append(i).append(" --> n").append(i + 1).append('\n');
        }
        return sb.toString();
    }

    private static String nested(int depth) {
        StringBuilder sb = new StringBuilder("flowchart TD\n");
        for (int i = 0; i < depth; i++) {
            sb.append("subgraph s").append(i).append('\n');
        }
        sb.append("A\n").append("end\n".repeat(depth));
        return sb.toString();
    }

    @Test
    void defaultsFollowMermaid() {
        RenderOptions d = RenderOptions.defaults();
        assertEquals(50_000, d.maxTextSize());
        assertEquals(500, d.maxEdges());
        assertEquals(2_000, d.maxNodes());
        assertEquals(50, d.maxSubgraphDepth());
        assertEquals(16_777_216, d.maxPngPixels());
    }

    @Test
    void withMaxPngPixelsReturnsCopyAndRejectsNegative() {
        RenderOptions o = RenderOptions.defaults().withMaxPngPixels(10);
        assertEquals(10, o.maxPngPixels());
        assertEquals(500, o.maxEdges());
        assertEquals(16_777_216, RenderOptions.defaults().maxPngPixels());
        assertThrows(IllegalArgumentException.class, () -> o.withMaxPngPixels(-1));
    }

    @Test
    void rejectsNegativeLimit() {
        assertThrows(IllegalArgumentException.class, () -> RenderOptions.defaults().withMaxEdges(-1));
    }

    @Test
    void textSizeLimitIsReportedWithFoundValue() {
        String text = "flowchart TD\nA --> B\n" + " ".repeat(50_000);
        MermaidLimitException e = assertThrows(MermaidLimitException.class, () -> Mermaid.render(text));
        assertEquals("text size", e.limit());
        assertEquals(50_000, e.maximum());
        assertEquals(text.length(), e.found());
        assertTrue(e.getMessage().contains("50000"));
    }

    @Test
    void textOfExactlyTheLimitRendersQuickly() {
        String text = "flowchart TD\nA --> B\n" + " ".repeat(50_000 - 21);
        assertEquals(50_000, text.length());
        assertTimeout(Duration.ofSeconds(2), () -> Mermaid.render(text));
    }

    @Test
    void edgeLimitHitAndNotHit() {
        assertTimeout(Duration.ofSeconds(2), () -> Mermaid.render(chain(500)));
        MermaidLimitException e = assertThrows(MermaidLimitException.class,
                () -> Mermaid.render(chain(501)));
        assertEquals("edges", e.limit());
        assertEquals(500, e.maximum());
        assertEquals(501, e.found());
    }

    @Test
    void nodeLimitHitAndNotHit() {
        RenderOptions two = RenderOptions.defaults().withMaxNodes(2);
        Mermaid.render("flowchart TD\nA --> B", two);
        MermaidLimitException e = assertThrows(MermaidLimitException.class,
                () -> Mermaid.render("flowchart TD\nA --> B --> C", two));
        assertEquals("nodes", e.limit());
        assertEquals(3, e.found());
    }

    @Test
    void subgraphDepthLimitHitAndNotHit() {
        Mermaid.render(nested(50));
        MermaidLimitException e = assertThrows(MermaidLimitException.class,
                () -> Mermaid.render(nested(51)));
        assertEquals("subgraph depth", e.limit());
        assertEquals(51, e.found());
    }

    @Test
    void limitsCanBeRaised() {
        Mermaid.render(chain(501), RenderOptions.defaults().withMaxEdges(600));
        Mermaid.render(nested(51), RenderOptions.defaults().withMaxSubgraphDepth(60));
        assertThrows(MermaidLimitException.class,
                () -> Mermaid.render(chain(3), RenderOptions.defaults().withMaxEdges(2)));
    }

    @Test
    void limitExceptionIsASyntaxException() {
        assertThrows(MermaidSyntaxException.class, () -> Mermaid.render(chain(501)));
    }
}
