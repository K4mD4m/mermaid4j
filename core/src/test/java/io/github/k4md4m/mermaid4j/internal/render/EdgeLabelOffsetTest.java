// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import org.junit.jupiter.api.Test;

class EdgeLabelOffsetTest {

    @Test
    void lrLabelSitsHalfPixelAboveEdgeLine() {
        String svg = Mermaid.render("flowchart LR\n A-. text .-> B");
        assertTrue(svg.contains("class=\"edgeLabel\" transform=\"translate(219, 34)\""), svg);
    }

    @Test
    void tdLabelStaysOnEdgeLine() {
        String svg = Mermaid.render("flowchart TD\n A-. text .-> B");
        assertTrue(svg.contains("class=\"edgeLabel\" transform=\"translate(88, 107.5)\""), svg);
    }
}
