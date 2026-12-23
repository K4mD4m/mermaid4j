// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import io.github.k4md4m.mermaid4j.internal.model.ClassDef;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.model.Stroke;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class InlineStyleTest {

    private static InlineStyle of(Map<String, ClassDef> defs, List<String> classes, String... styles) {
        return InlineStyle.of(defs, new FlowNode("A", NodeShape.RECT, "A", classes, List.of(styles)));
    }

    private static InlineStyle of(String... styles) {
        return of(Map.of(), List.of(), styles);
    }

    private static ClassDef def(String id, String... styles) {
        return new ClassDef(id, List.of(styles), List.of());
    }

    @Test
    void splitsShapeAndLabelDeclarations() {
        InlineStyle style = of("fill:#f9f", "color:white", "stroke-width:4px", "stroke-dasharray:5 5");
        assertEquals("fill:#f9f !important;stroke-width:4px !important;stroke-dasharray:5 5 !important", style.shape());
        assertEquals("stroke-width:4px !important;stroke-dasharray:5 5 !important", style.outline());
        assertEquals("color:white !important", style.label());
        assertEquals("fill:white !important", style.svgLabel());
    }

    @Test
    void appliesDefaultThenClassesThenOwnStyles() {
        Map<String, ClassDef> defs = Map.of(
                "default", def("default", "fill:red", "stroke:red", "color:red"),
                "c", def("c", "stroke:green", "color:green"));
        InlineStyle style = of(defs, List.of("c", "missing"), "color:#000");
        assertEquals("fill:red !important;stroke:green !important", style.shape());
        assertEquals("color:#000 !important", style.label());
    }

    @Test
    void appliesOnlyOwnClassesToSubgraph() {
        Map<String, ClassDef> defs = Map.of("default", def("default", "stroke:red"), "c", def("c", "fill:red"));
        FlowSubgraph subgraph = new FlowSubgraph("s", "s", List.of(), Optional.empty(), Map.of(), LabelType.TEXT,
                List.of("c"));
        assertEquals("fill:red !important", InlineStyle.of(defs, subgraph).shape());
    }

    @Test
    void keepsOneImportantMarker() {
        assertEquals("fill:#f9f !important", of("fill:#f9f !important").shape());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "fill:#ff0000 !IMPORTANT | fill:#ff0000",
        "fill:NONE | fill:none",
        "opacity:-0.5 | opacity:0",
        "stroke-opacity:-2 !Important | stroke-opacity:0",
        "stroke-width:6PX | stroke-width:6px",
        "stroke-dasharray:5  5 | stroke-dasharray:5 5",
        "stroke-dasharray:5PX    3Px | stroke-dasharray:5px 3px",
        "stroke-dasharray:NONE | stroke-dasharray:none"
    })
    void writesValuesInNormalForm(String declaration, String written) {
        assertEquals(written + " !important", of(declaration).shape());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "fill:url(#a)", "fill:rgb(1,2,3)", "fill:red;x:y", "fill:red\"", "fill:red'", "fill:expression(x)",
        "fill:\\75rl", "fill:#ff", "fill:#ggg", "fill:", "stroke-width:4em", "stroke-width:-1", "opacity:-x", "opacity:--1", "stroke-dasharray:5 -1", "stroke-width:.",
        "stroke-dasharray:5 ,  5", "stroke-dasharray:5 x", "fill-opacity:0", "background:red", "nocolon"
    })
    void dropsEverythingOutsideTheAllowList(String declaration) {
        assertEquals("", of(declaration).shape());
        assertEquals("", of(declaration).label());
    }

    @Test
    void keepsOpacity() {
        String[] styles = {"opacity:0.3", "stroke-opacity:.5"};
        String expected = "opacity:0.3 !important;stroke-opacity:.5 !important";
        assertEquals(expected, of(styles).shape());
        FlowSubgraph subgraph = new FlowSubgraph("s", "s", List.of(), Optional.empty(),
                Map.of(), LabelType.TEXT, List.of(), List.of(styles));
        assertEquals(expected, InlineStyle.of(Map.of(), subgraph).shape());
        FlowEdge edge = new FlowEdge("L_A_B_0", "A", "B", Stroke.NORMAL, ArrowHead.NONE, ArrowHead.POINT, 1, "",
                Map.of(), LabelType.TEXT, List.of(), List.of(styles));
        assertEquals(expected, InlineStyle.of(Map.of(), edge).outline());
        assertEquals(expected, of(Map.of("c", def("c", styles)), List.of("c")).shape());
        assertEquals("", of(styles).label());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.5px", "-0.5px", "- 1", "url(x)", "0.5;fill:red", "", "+1", "50%", "1e3", "0000000000001"})
    void rejectsInvalidOpacity(String value) {
        assertEquals("", of("opacity:" + value, "stroke-opacity:" + value).shape());
    }

    @Test
    void invalidValueDoesNotReplaceEarlierValidOne() {
        assertEquals("fill:red !important", of("fill:red", "fill:url(x)").shape());
    }
}
