// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.parity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.parity.SvgModel.EdgeInfo;
import io.github.k4md4m.mermaid4j.parity.SvgModel.NodeInfo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class SvgModelTest {

    private static final String SMALL = """
            <svg id="d" xmlns="http://www.w3.org/2000/svg" viewBox="10 20 200 100">
              <g class="root">
                <g class="edges edgePaths">
                  <path id="d-L_A_B_0" data-edge="true" data-id="L_A_B_0" d="M50,70L150,70"
                        class="edge-thickness-normal edge-pattern-dotted flowchart-link" marker-end="url(#d_flowchart-v2-pointEnd)"/>
                </g>
                <g class="edgeLabels">
                  <g class="edgeLabel" transform="translate(100, 70)">
                    <g class="label" data-id="L_A_B_0" transform="translate(-10, -5)"><text>yes</text></g>
                  </g>
                </g>
                <g class="nodes">
                  <g class="node default" id="d-flowchart-A-0" transform="translate(30, 70)">
                    <rect class="basic label-container" x="-20" y="-10" width="40" height="20"/>
                    <g class="label"><text>Start</text></g>
                  </g>
                  <g class="node default" id="d-flowchart-B-1" transform="translate(170, 70)">
                    <polygon class="label-container" points="0,-10 10,0 0,10 -10,0"/>
                    <g class="label"><text>  End  </text></g>
                  </g>
                </g>
              </g>
            </svg>
            """;

    @Test
    void extractsNodesEdgesAndLabels() {
        SvgModel model = SvgModel.parse(SMALL);
        assertEquals(200, model.width());
        NodeInfo a = model.nodes().get("A");
        assertEquals("rect", a.shape());
        assertEquals("Start", a.label());
        assertEquals(20, a.cx(), 1e-9);
        assertEquals(50, a.cy(), 1e-9);
        assertEquals(40, a.width(), 1e-9);
        assertEquals("polygon/4", model.nodes().get("B").shape());
        assertEquals("End", model.nodes().get("B").label());

        EdgeInfo edge = model.edges().get("L_A_B_0");
        assertEquals("A", edge.from());
        assertEquals("B", edge.to());
        assertEquals("dotted", edge.pattern());
        assertEquals("flowchart-v2-pointEnd", edge.markerEnd());
        assertEquals("yes", edge.label());
        assertEquals(90, edge.labelPosition().x(), 1e-9);
        assertEquals(List.of(new SvgModel.Point(40, 50), new SvgModel.Point(140, 50)), edge.points());
    }

    @Test
    void rejectsMalformedSvg() {
        assertThrows(IllegalArgumentException.class, () -> SvgModel.parse("<svg"));
    }

    @Test
    void rejectsDoctype() {
        String svg = "<!DOCTYPE svg [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><svg>&x;</svg>";
        assertThrows(IllegalArgumentException.class, () -> SvgModel.parse(svg));
    }

    @Test
    void identicalModelsMatchOnEveryLevel() {
        SvgModel model = SvgModel.parse(SMALL);
        assertTrue(ModelComparator.structure(model, model).isEmpty());
        assertTrue(ModelComparator.geometry(model, model).isEmpty());
    }

    @Test
    void movedNodeFailsGeometryButNotStructure() {
        SvgModel expected = SvgModel.parse(SMALL);
        SvgModel actual = SvgModel.parse(SMALL.replace("translate(30, 70)", "translate(60, 70)"));
        assertTrue(ModelComparator.structure(expected, actual).isEmpty());
        assertTrue(ModelComparator.geometry(expected, actual).orElseThrow().startsWith("node A center"));
    }

    @Test
    void changedLabelFailsStructure() {
        SvgModel expected = SvgModel.parse(SMALL);
        SvgModel actual = SvgModel.parse(SMALL.replace("Start", "Begin"));
        assertTrue(ModelComparator.structure(expected, actual).orElseThrow().contains("label"));
    }

    @Test
    void readsARealReferenceSvg() throws IOException {
        Path golden = Path.of("..", "goldens", "flowchart", "docs-007.svg");
        SvgModel model = SvgModel.parse(Files.readString(golden));
        assertEquals(6, model.nodes().size());
        assertEquals(6, model.edges().size());
        assertEquals(3, model.clusters().size());
        EdgeInfo token = model.edges().get("L_Auth_UI_0");
        assertEquals("Auth", token.from());
        assertEquals("UI", token.to());
        assertEquals("dotted", token.pattern());
        assertEquals("token", token.label());
        assertEquals("Orders DB", model.nodes().get("DB").label());
        assertEquals("Services", model.clusters().get("Services").label());
        assertTrue(ModelComparator.structure(model, model).isEmpty());
    }
}
