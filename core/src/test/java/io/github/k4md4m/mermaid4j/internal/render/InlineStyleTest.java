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
        "fill:url(#a)", "fill:red;x:y", "fill:red\"", "fill:red'", "fill:expression(x)",
        "fill:\\75rl", "fill:#ff", "fill:#ggg", "fill:", "stroke-width:4em", "stroke-width:-1", "opacity:-x", "opacity:--1", "stroke-dasharray:5 -1", "stroke-width:.",
        "stroke-dasharray:5,,5", "stroke-dasharray:5, ,5", "stroke-dasharray:5,", "stroke-dasharray:5 x", "background:red", "nocolon"
    })
    void dropsEverythingOutsideTheAllowList(String declaration) {
        assertEquals("", of(declaration).shape());
        assertEquals("", of(declaration).label());
    }

    @Test
    void keepsDashListWithCommaAndSpace() {
        assertEquals("stroke-dasharray:5,5 !important", of("stroke-dasharray:5, 5").shape());
        assertEquals("stroke-dasharray:5px,3,2 1 !important", of("stroke-dasharray:5px , 3 ,2  1").shape());
    }

    @Test
    void keepsDashListWithTab() {
        assertEquals("stroke-dasharray:5 5 !important", of("stroke-dasharray:5\t5").shape());
        assertEquals("stroke-dasharray:5,5 !important", of("stroke-dasharray:5,\t5").shape());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "fill:rgb(255,0,0) | fill:rgb(255,0,0)",
        "fill:RGB( 100% , 0% , 0% ) !important | fill:rgb(100%,0%,0%)",
        "stroke:rgba(255,0,0,.5) | stroke:rgba(255,0,0,.5)",
        "stroke:rgb(0 0 255) | stroke:rgb(0,0,255)"
    })
    void keepsRgbAndRgbaColours(String declaration, String written) {
        assertEquals(written + " !important", of(declaration).shape());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "url(x)", "url(1,2,3)", "rgb(1,2,3);x", "hsl(1,2,3)", "rgb (1,2,3)", "rgb(1,2)", "rgb(1,2,3,4,5)",
        "rgb(1,,2,3)", "rgb(1,2,3", "rgb(1,2,x)", "rgb(-1,2,3)", "rgb((1),2,3)", "rgb(1,2,url(x))",
        "rgb(1,2,3))", "rgb(1,2,\"3\")", "rgb(1,2,3%%)", "rgb()"
    })
    void rejectsOtherColourFunctions(String value) {
        assertEquals("", of("fill:" + value, "stroke:" + value, "color:" + value).shape());
        assertEquals("", of("color:" + value).label());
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

    @Test
    void keepsPointWidthsAndPercentOpacities() {
        assertEquals("stroke-width:2pt !important", of("stroke-width:2pt").shape());
        assertEquals("stroke-width:1.5pt !important", of("stroke-width:1.5PT !important").outline());
        assertEquals("opacity:50% !important;fill-opacity:.5% !important;stroke-opacity:100% !important",
                of("opacity:50%", "fill-opacity:.5%", "stroke-opacity:100%").shape());
        assertEquals("opacity:0 !important", of("opacity:-50%").shape());
    }

    @ParameterizedTest
    @ValueSource(strings = {"stroke-width:pt", "stroke-width:-2pt", "stroke-width:2 pt", "stroke-width:2ptpx",
        "stroke-width:2pxpt", "stroke-width:2%", "stroke-width:0000000000001pt", "stroke-dasharray:5pt",
        "stroke-dasharray:5%"})
    void rejectsOtherUnits(String declaration) {
        assertEquals("", of(declaration).shape());
    }

    @Test
    void keepsFillOpacity() {
        String expected = "fill-opacity:0.2 !important";
        FlowNode node = new FlowNode("A", NodeShape.RECT, "A", List.of(), List.of("fill-opacity:0.2"));
        assertEquals(expected, InlineStyle.of(Map.of(), node).shape());
        assertEquals("", InlineStyle.of(Map.of(), node).outline());
        assertEquals("", InlineStyle.of(Map.of(), node).label());
        FlowSubgraph subgraph = new FlowSubgraph("s", "s", List.of(), Optional.empty(),
                Map.of(), LabelType.TEXT, List.of(), List.of("fill-opacity:0.2"));
        assertEquals(expected, InlineStyle.of(Map.of(), subgraph).shape());
        assertEquals(expected, of(Map.of("c", def("c", "fill-opacity:0.2")), List.of("c")).shape());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.5px", "url(x)", "0.5;fill:red", ""})
    void rejectsInvalidFillOpacity(String value) {
        assertEquals("", of("fill-opacity:" + value).shape());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.5px", "-0.5px", "- 1", "url(x)", "0.5;fill:red", "", "+1", "1e3", "0000000000001",
        "%", "-%", "50%%", "50 %", "+50%", "1e1%", "0000000000001%", "50%;fill:red", "50pt"})
    void rejectsInvalidOpacity(String value) {
        assertEquals("", of("opacity:" + value, "stroke-opacity:" + value).shape());
    }

    @Test
    void writesCornerRadiiOnTheShapeOnly() {
        InlineStyle style = of("rx:20", "ry:20px");
        assertEquals("rx:20 !important;ry:20px !important", style.shape());
        assertEquals("", style.label());
        assertEquals("", style.svgLabel());
        assertEquals("rx:0 !important;ry:1.5px !important", of("rx:0", "ry:1.5PX !IMPORTANT").shape());
    }

    @Test
    void replacesEarlierCornerRadius() {
        Map<String, ClassDef> defs = Map.of("c", def("c", "rx:8", "ry:8"));
        assertEquals("rx:0 !important;ry:8 !important", of(defs, List.of("c"), "rx:0").shape());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "50%", "1em", "2pt", "url(#a)", "1;fill:red", "1 2", "1\"", "px", "",
        "calc(1px)", "0000000000001"})
    void rejectsInvalidCornerRadius(String value) {
        assertEquals("", of("rx:" + value, "ry:" + value).shape());
    }

    @Test
    void invalidValueDoesNotReplaceEarlierValidOne() {
        assertEquals("fill:red !important", of("fill:red", "fill:url(x)").shape());
    }

    @Test
    void writesFontStylesOnTheLabelOnly() {
        InlineStyle style = of("fill:red", "font-weight:BOLD", "color:blue", "font-style:italic",
                "text-decoration:line-through !important");
        assertEquals("font-weight:bold !important;color:blue !important;font-style:italic !important;"
                + "text-decoration:line-through !important", style.label());
        assertEquals("fill:red !important", style.shape());
        assertEquals("", style.outline());
        assertEquals("fill:blue !important", style.svgLabel());
        assertEquals("font-weight:900 !important", of("font-weight:900").label());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "font-weight:950", "font-weight:650", "font-weight:bold;fill:url(x)", "font-weight:bold x",
        "font-style:oblique 10deg", "font-style:expression(1)", "text-decoration:underline overline",
        "text-decoration:blink", "font-size:30px", "font-family:serif", "font-weight:"
    })
    void dropsUnknownFontValues(String declaration) {
        InlineStyle style = of(declaration);
        assertEquals("", style.label());
        assertEquals("", style.shape());
    }
}
