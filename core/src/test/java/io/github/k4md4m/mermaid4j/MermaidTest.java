// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MermaidTest {

    @Test
    void rejectsNullDefinition() {
        assertThrows(NullPointerException.class, () -> Mermaid.render(null));
    }

    @Test
    void rendersFlowchartWithNodeAndEdge() {
        String svg = Mermaid.render("flowchart LR\n  A[Start] --> B[End]");
        assertTrue(svg.startsWith("<svg id=\"my-svg\""));
        assertTrue(svg.contains("id=\"my-svg-flowchart-A-0\""));
        assertTrue(svg.contains("id=\"my-svg-flowchart-B-1\""));
        assertTrue(svg.contains("data-id=\"L_A_B_0\""));
        assertTrue(svg.contains(">Start</p>"));
        assertFalse(svg.contains("<script"));
    }

    @Test
    void rejectsInvalidDiagram() {
        assertThrows(MermaidSyntaxException.class, () -> Mermaid.render("this is not a diagram"));
        assertThrows(IllegalArgumentException.class, () -> Mermaid.render(""));
    }
}
