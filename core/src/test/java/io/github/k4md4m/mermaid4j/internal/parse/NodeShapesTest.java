// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.MermaidSyntaxException;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;

class NodeShapesTest {

    @Test
    void parsesShapeMetadata() {
        List<FlowNode> nodes = FlowchartParser.parse(
                "flowchart LR\n  A@{ shape: tri, label: \"Extract, now\" } --> B@{shape: odd,label: x}").nodes();
        assertEquals(new FlowNode("A", NodeShape.TRIANGLE, "Extract, now", List.of(), List.of(),
                Optional.empty(), Optional.empty(), Map.of(), LabelType.MARKDOWN), nodes.get(0));
        assertEquals(new FlowNode("B", NodeShape.ASYMMETRIC, "x", List.of(), List.of(),
                Optional.empty(), Optional.empty(), Map.of(), LabelType.MARKDOWN, 2), nodes.get(1));
    }

    @Test
    void metadataLabelKeepsBackticksAndIsMarkdown() {
        FlowNode node = FlowchartParser.parse("flowchart LR\n  A@{ label: \"`**b**`\" }").nodes().get(0);
        assertEquals("`**b**`", node.label());
        assertEquals(LabelType.MARKDOWN, node.labelType());
        FlowNode br = FlowchartParser.parse("flowchart LR\n  A@{ label: \"a<br>b\" }").nodes().get(0);
        assertEquals("a<br>b", br.label());
        assertEquals(LabelType.MARKDOWN, br.labelType());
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
                    "cross-circ", "tag-doc", "tag-rect", "flag", "lin-doc", "icon", "icon-square",
                    "icon-circle", "icon-rounded", "image")) {
                found |= NodeShapes.lookup(name) == shape;
            }
            assertEquals(true, found, shape.name());
        }
        assertEquals(58, NodeShape.values().length);
    }

    @Test
    void rejectsUnknownOrUpperCaseShape() {
        assertThrows(ParseException.class, () -> NodeShapes.lookup("Rect"));
        assertThrows(ParseException.class, () -> NodeShapes.lookup("lean_right"));
        assertThrows(ParseException.class, () -> NodeShapes.lookup("nope"));
        assertThrows(ParseException.class,
                () -> FlowchartParser.parse("flowchart LR\n  A@{ shape: Tri, label: \"x\" }"));
        assertNull(NodeShapes.match("@{ shape: tri", 0));
    }

    private static FlowNode only(String body) {
        return FlowchartParser.parse("flowchart TD\n  " + body).nodes().get(0);
    }

    private static void assertMatch(String source, NodeShape shape, String label) {
        NodeShapes.Match match = NodeShapes.match(source, 1);
        assertEquals(shape, match.shape(), source);
        assertEquals(label, match.label(), source);
        assertEquals(source.lastIndexOf('}') + 1, match.end(), source);
    }

    @Test
    void readsMetadataAfterSpaceOrShape() {
        assertMatch("A @{ shape: circle } --> B", NodeShape.CIRCLE, null);
        assertMatch("A[x]@{ shape: circle }", NodeShape.CIRCLE, "x");
        assertMatch("A[x] @{ shape: circle } --> B", NodeShape.CIRCLE, "x");
        assertMatch("A[x]@{ label: \"y\" }", NodeShape.RECT, "y");
        assertEquals(new FlowNode("A", NodeShape.CIRCLE, "x"), only("A[x] \t@{ shape: circle } --> B"));
        assertEquals(4, NodeShapes.match("A[x] --> B", 1).end());
    }

    @Test
    void readsQuotedMetadataKeysAndValues() {
        assertMatch("A@{ shape: 'circle' }", NodeShape.CIRCLE, null);
        assertMatch("A@{ shape: rounded, label: 'x y' }", NodeShape.ROUND, "x y");
        assertMatch("A@{ \"shape\": \"circle\" }", NodeShape.CIRCLE, null);
    }

    @Test
    void closesMetadataQuotesOnTheSameQuoteOnly() {
        assertMatch("A@{ label: 'x, y' }", null, "x, y");
        assertMatch("A@{ label: 'x}y' }", null, "x}y");
        assertMatch("A@{ label: '5\" pipe' }", null, "5\" pipe");
        assertMatch("A@{ label: it's, shape: circle }", NodeShape.CIRCLE, "it's");
    }

    @Test
    void decodesEscapesInQuotedMetadata() {
        assertMatch("A@{ label: \"say \\\"hi\\\" \\\\ now\" }", null, "say \"hi\" \\ now");
        assertMatch("A@{ label: \"a\\/b\\tc\" }", null, "a/b\tc");
        assertMatch("A@{ label: \"caf\\u00e9 \\x41\" }", null, "caf\u00e9 A");
        assertMatch("A@{ label: \"one\\ntwo\" }", null, "one\ntwo");
        assertMatch("A@{ label: 'it''s ok' }", null, "it's ok");
        assertMatch("A@{ label: 'a'', }b' }", null, "a', }b");
        assertEquals("say \"hi\"", only("A@{ shape: rect, label: \"say \\\"hi\\\"\" }").label());
        String svg = Mermaid.render("flowchart LR\n  A@{ label: \"one\\ntwo\" }");
        assertTrue(svg.contains("<p>one<br/>two</p>"), svg);
    }

    @Test
    void decodesEveryYamlEscapeInMetadata() {
        assertMatch("A@{ label: \"a\\U0001F600b\" }", null, "a\uD83D\uDE00b");
        assertMatch("A@{ label: \"a\\_b\\eb\" }", null, "a\u00a0b\u001bb");
    }

    @Test
    void rendersDecodedControlCharactersAsValidXml() {
        String svg = Mermaid.render("flowchart LR\n  A@{ label: \"x\\ey\" }");
        assertEquals(-1, svg.indexOf('\u001b'));
        assertDoesNotThrow(() -> DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void keepsUnknownEscapes() {
        assertMatch("A@{ label: \"a\\qb\" }", null, "a\\qb");
        assertMatch("A@{ label: \"\\x4\" }", null, "\\x4");
        assertMatch("A@{ label: \"\\u00g9\" }", null, "\\u00g9");
        assertMatch("A@{ label: \"\\u\" }", null, "\\u");
        assertMatch("A@{ label: 'a\\nb' }", null, "a\\nb");
        assertMatch("A@{ label: a\\tb }", null, "a\\tb");
    }

    @Test
    void ignoresBracesAndCommasAfterAnEscapedQuote() {
        assertMatch("A@{ label: \"a\\\"}, b\", shape: circle }", NodeShape.CIRCLE, "a\"}, b");
        assertMatch("A@{ label: \"a\\\\\", shape: circle }", NodeShape.CIRCLE, "a\\");
        assertEquals("\"x\"; }y", only("A@{ label: \"\\\"x\\\"; }y\" } --> B").label());
    }

    @Test
    void acceptsDoublecircle() {
        assertMatch("A@{ shape: doublecircle, label: \"Stop\" }", NodeShape.DOUBLE_CIRCLE, "Stop");
    }

    @Test
    void keepsEdgeAndSubgraphMetadata() {
        var diagram = FlowchartParser.parse("flowchart TD\n  subgraph s\n  C\n  end\n  A e1@--> B\n"
                + "  e1@{ animate: true }\n  s@{ view: collapsed }");
        assertEquals(Map.of("animate", "true"), diagram.edges().get(0).metadata());
        assertEquals(Map.of("view", "collapsed"), diagram.subgraphs().get(0).metadata());
        assertEquals(3, diagram.nodes().size());
    }

    @Test
    void parsesIconMetadataWithoutShape() {
        FlowNode node = only("A@{ icon: \"fa:user\", form: \"square\", label: \"User\", pos: \"t\", h: 60 }");
        assertEquals(NodeShape.ICON_SQUARE, node.shape());
        assertEquals("User", node.label());
        assertEquals(java.util.Map.of("icon", "fa:user", "form", "square", "pos", "t", "h", "60"),
                node.metadata());
        assertEquals("", only("A@{ icon: \"fa:user\" }").label());
        assertEquals(NodeShape.ICON, only("A@{ icon: \"fa:user\" }").shape());
        assertEquals(NodeShape.ICON_CIRCLE, only("A@{ icon: x, form: circle }").shape());
    }

    @Test
    void parsesImageMetadataWithoutShape() {
        FlowNode node = only("A@{ img: \"https://x.y/a.svg\", label: \"Pic\", constraint: \"on\" }");
        assertEquals(NodeShape.IMAGE_SQUARE, node.shape());
        assertEquals("Pic", node.label());
        assertEquals("on", node.metadata().get("constraint"));
        assertEquals("", only("A@{ img: \"u\" }").label());
    }

    @Test
    void keepsShapeWhenMetadataHasOnlyLabel() {
        FlowNode node = FlowchartParser.parse("flowchart TD\n  A{x}\n  A@{ label: \"Q\" }").nodes().get(0);
        assertEquals(new FlowNode("A", NodeShape.DIAMOND, "Q", List.of(), List.of(), Optional.empty(),
                Optional.empty(), Map.of(), LabelType.MARKDOWN), node);
    }

    @Test
    void keepsLabelWhenMetadataHasOnlyShape() {
        FlowNode node = FlowchartParser.parse("flowchart TD\n  A[Hello]\n  A@{ shape: tri }").nodes().get(0);
        assertEquals(new FlowNode("A", NodeShape.TRIANGLE, "Hello"), node);
        assertEquals(new FlowNode("B", NodeShape.TRIANGLE, "B"), only("B@{ shape: tri }"));
    }

    @Test
    void readsBlankLabels() {
        Map<String, NodeShape> forms = Map.ofEntries(
                Map.entry("A[ ]", NodeShape.RECT),
                Map.entry("A( )", NodeShape.ROUND),
                Map.entry("A{ }", NodeShape.DIAMOND),
                Map.entry("A>  ]", NodeShape.ASYMMETRIC),
                Map.entry("A((  ))", NodeShape.CIRCLE),
                Map.entry("A{{ }}", NodeShape.HEXAGON),
                Map.entry("A([ ])", NodeShape.STADIUM),
                Map.entry("A[[ ]]", NodeShape.SUBROUTINE),
                Map.entry("A[( )]", NodeShape.CYLINDER),
                Map.entry("A[/ /]", NodeShape.PARALLELOGRAM),
                Map.entry("A((( )))", NodeShape.DOUBLE_CIRCLE));
        forms.forEach((source, shape) -> {
            FlowNode node = only(source);
            assertEquals(shape, node.shape(), source);
            assertEquals("", node.label(), source);
        });
        assertEquals("", only("A[ ]:::c --> B").label());
    }

    @Test
    void rejectsEmptyBrackets() {
        assertThrows(MermaidSyntaxException.class, () -> Mermaid.render("flowchart TD\n  A[]"));
    }

    @Test
    void rejectsEmptyMultiCharacterBrackets() {
        for (String node : List.of("A(())", "A[[]]", "A((()))", "A([])", "A[()]", "A{{}}")) {
            assertThrows(MermaidSyntaxException.class,
                    () -> Mermaid.render("flowchart TD\n" + node), node);
        }
    }

    @Test
    void readsRectangleWithProperty() {
        assertEquals(new FlowNode("A", NodeShape.RECT, "text"), only("A[|borders:lt|text] --> B"));
        assertEquals("q | r", only("A[|a:b|\"q | r\"]").label());
        for (String node : List.of("A[|a:b|]", "A[|a|text]")) {
            assertThrows(MermaidSyntaxException.class,
                    () -> Mermaid.render("flowchart TD\n" + node), node);
        }
    }

    @Test
    void rendersBlankLabels() {
        String source = "flowchart TD\nA[ ] --> B((  ))";
        assertDoesNotThrow(() -> Mermaid.render(source));
        assertDoesNotThrow(() -> Mermaid.renderPng(source));
    }
}
