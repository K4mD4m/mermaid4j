// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.List;
import org.junit.jupiter.api.Test;

class NodeShapesTest {

    @Test
    void parsesShapeMetadata() {
        List<FlowNode> nodes = FlowchartParser.parse(
                "flowchart LR\n  A@{ shape: tri, label: \"Extract, now\" } --> B@{shape: odd,label: x}").nodes();
        assertEquals(new FlowNode("A", NodeShape.TRIANGLE, "Extract, now"), nodes.get(0));
        assertEquals(new FlowNode("B", NodeShape.ASYMMETRIC, "x"), nodes.get(1));
    }

    @Test
    void resolvesEveryMermaidShapeNameAndAlias() {
        assertEquals(NodeShape.SUBROUTINE, NodeShapes.lookup("subproc"));
        assertEquals(NodeShape.TRAPEZOID, NodeShapes.lookup("trapezoid"));
        assertEquals(NodeShape.TRIANGLE, NodeShapes.lookup("extract"));
        assertEquals(NodeShape.STACKED_RECT, NodeShapes.lookup("processes"));
        assertEquals(NodeShape.FORK, NodeShapes.lookup("join"));
        for (NodeShape shape : NodeShape.values()) {
            boolean found = false;
            for (String name : List.of("rect", "rounded", "stadium", "fr-rect", "cyl", "circle", "dbl-circ",
                    "odd", "diam", "hex", "lean-r", "lean-l", "trap-b", "trap-t", "datastore", "folder",
                    "bucket", "console", "browser", "person", "bang", "cloud", "text", "notch-rect",
                    "lin-rect", "sm-circ", "fr-circ", "fork", "hourglass", "brace", "brace-r", "braces",
                    "bolt", "doc", "delay", "h-cyl", "lin-cyl", "curv-trap", "div-rect", "tri", "win-pane",
                    "f-circ", "notch-pent", "flip-tri", "sl-rect", "docs", "st-rect", "bow-rect",
                    "cross-circ", "tag-doc", "tag-rect", "flag", "lin-doc")) {
                found |= NodeShapes.lookup(name) == shape;
            }
            assertEquals(true, found, shape.name());
        }
        assertEquals(53, NodeShape.values().length);
    }

    @Test
    void rejectsUnknownOrUpperCaseShape() {
        assertThrows(ParseException.class, () -> NodeShapes.lookup("Rect"));
        assertThrows(ParseException.class, () -> NodeShapes.lookup("lean_right"));
        assertThrows(ParseException.class, () -> NodeShapes.lookup("nope"));
        assertThrows(ParseException.class,
                () -> FlowchartParser.parse("flowchart LR\n  A@{ shape: Tri, label: \"x\" }"));
        assertNull(NodeShapes.match("@{ shape: tri }", 0));
    }
}
