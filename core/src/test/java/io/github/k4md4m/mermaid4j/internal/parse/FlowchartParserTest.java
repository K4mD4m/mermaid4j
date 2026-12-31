// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.FlowchartConfig;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import java.util.stream.Stream;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.api.Test;

class FlowchartParserTest {

    @ParameterizedTest
    @CsvSource({"TB,TB", "TD,TB", "BT,BT", "LR,LR", "RL,RL"})
    void parsesEveryDirection(String keyword, Direction expected) {
        assertEquals(expected, FlowchartParser.parse("flowchart " + keyword).direction());
        assertEquals(expected, FlowchartParser.parse("graph " + keyword + ";").direction());
    }

    @Test
    void defaultsToTopToBottomWithoutDirection() {
        assertEquals(Direction.TB, FlowchartParser.parse("graph").direction());
        assertEquals(Direction.TB, FlowchartParser.parse("flowchart\n  A").direction());
    }

    @Test
    void headerDirectionBrIsTopToBottom() {
        for (String header : List.of("flowchart BR", "graph BR;")) {
            Flowchart chart = FlowchartParser.parse(header + "\n  A-->B");
            assertEquals(Direction.TB, chart.direction());
            assertEquals(List.of("A", "B"), chart.nodes().stream().map(FlowNode::id).toList());
        }
        assertThrows(ParseException.class,
                () -> FlowchartParser.parse("flowchart TB\nsubgraph s\n  direction BR\nend"));
    }

    @Test
    void rejectsUnknownDirection() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("flowchart XY"));
    }

    @ParameterizedTest
    @CsvSource({">, LR", "<, RL", "^, BT", "v, TB"})
    void readsSymbolDirections(String symbol, Direction expected) {
        for (String keyword : List.of("flowchart", "graph")) {
            Flowchart chart = FlowchartParser.parse(keyword + " " + symbol + "\n  A-->B");
            assertEquals(expected, chart.direction());
            assertEquals(List.of("A", "B"), chart.nodes().stream().map(FlowNode::id).toList());
            assertEquals(expected, FlowchartParser.parse(keyword + " " + symbol + ";").direction());
        }
    }

    @Test
    void readsFlowchartElkHeader() {
        Flowchart chart = FlowchartParser.parse(
                "---\nconfig:\n  layout: dagre\n---\nflowchart-elk LR\n  A-->B");
        assertEquals(Direction.LR, chart.direction());
        assertEquals("elk", chart.config().layout());
        assertEquals(List.of("A", "B"), chart.nodes().stream().map(FlowNode::id).toList());
    }

    @ParameterizedTest
    @CsvSource({"flowchart XY", "flowchart-foo TD", "flowchartelk TD", "flowchart-elkx TD"})
    void rejectsMalformedHeaderNamingLineOne(String header) {
        ParseException e = assertThrows(ParseException.class, () -> FlowchartParser.parse(header));
        assertTrue(e.getMessage().contains("Line 1:"), e.getMessage());
    }

    @Test
    void rejectsMissingHeader() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("  \n%% only a comment"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("sequenceDiagram"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("flowchartX LR"));
    }

    @Test
    void parsesFrontMatterTitle() {
        Flowchart chart = FlowchartParser.parse("---\ntitle: My chart\n---\nflowchart LR\n  A");
        assertEquals(Optional.of("My chart"), chart.title());
        assertEquals(Direction.LR, chart.direction());
    }

    @Test
    void unquotesFrontMatterTitle() {
        assertEquals(Optional.of("Quoted"), FlowchartParser.parse("---\ntitle: \"Quoted\"\n---\ngraph TD").title());
    }

    @Test
    void titleIsEmptyWithoutFrontMatterTitle() {
        assertTrue(FlowchartParser.parse("graph TD").title().isEmpty());
        assertTrue(FlowchartParser.parse("---\nconfig: x\n---\ngraph TD").title().isEmpty());
    }

    @Test
    void rejectsUnterminatedFrontMatter() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("---\ntitle: x\ngraph TD"));
    }

    @Test
    void ignoresCommentsAnywhere() {
        Flowchart chart = FlowchartParser.parse("%% leading\nflowchart TD %% trailing\n  %% full line\n  A %% after node\n  B");
        assertEquals(List.of(new FlowNode("A"), new FlowNode("B").withDomNumber(1)), chart.nodes());
    }

    @Test
    void parsesPlainNodesInDeclarationOrderWithoutDuplicates() {
        Flowchart chart = FlowchartParser.parse("flowchart LR\n  A\n  B; C\n  A\r\n  node_1");
        assertEquals(
                List.of(new FlowNode("A"), new FlowNode("B").withDomNumber(1), new FlowNode("C").withDomNumber(2),
                        new FlowNode("node_1").withDomNumber(4)),
                chart.nodes());
    }

    @Test
    void acceptsNodesOnHeaderLine() {
        assertEquals(List.of(new FlowNode("A"), new FlowNode("B").withDomNumber(1)),
                FlowchartParser.parse("graph TD; A; B").nodes());
    }

    @Test
    void rejectsUnsupportedStatements() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n  A -->"));
    }

    @Test
    void enforcesInputLimit() {
        String big = "graph TD\n" + "A".repeat(ParseLimits.DEFAULTS.maxTextSize());
        assertThrows(ParseException.class, () -> FlowchartParser.parse(big));
    }

    @Test
    void enforcesNodeLimit() {
        StringBuilder sb = new StringBuilder("graph TD\n");
        for (int i = 0; i <= ParseLimits.DEFAULTS.maxNodes(); i++) {
            sb.append('n').append(i).append('\n');
        }
        assertThrows(ParseException.class, () -> FlowchartParser.parse(sb.toString()));
    }

    @Test
    void modelIsImmutable() {
        Flowchart chart = FlowchartParser.parse("graph TD\n A");
        assertThrows(UnsupportedOperationException.class, () -> chart.nodes().add(new FlowNode("B")));
    }

    static Stream<Arguments> shapes() {
        return Stream.of(
                Arguments.of("A[text]", NodeShape.RECT),
                Arguments.of("A(text)", NodeShape.ROUND),
                Arguments.of("A([text])", NodeShape.STADIUM),
                Arguments.of("A[[text]]", NodeShape.SUBROUTINE),
                Arguments.of("A[(text)]", NodeShape.CYLINDER),
                Arguments.of("A((text))", NodeShape.CIRCLE),
                Arguments.of("A(((text)))", NodeShape.DOUBLE_CIRCLE),
                Arguments.of("A>text]", NodeShape.ASYMMETRIC),
                Arguments.of("A{text}", NodeShape.DIAMOND),
                Arguments.of("A{{text}}", NodeShape.HEXAGON),
                Arguments.of("A[/text/]", NodeShape.PARALLELOGRAM),
                Arguments.of("A[\\text\\]", NodeShape.PARALLELOGRAM_ALT),
                Arguments.of("A[/text\\]", NodeShape.TRAPEZOID),
                Arguments.of("A[\\text/]", NodeShape.INV_TRAPEZOID));
    }

    @ParameterizedTest
    @MethodSource("shapes")
    void parsesUnquotedShape(String decl, NodeShape shape) {
        FlowNode node = FlowchartParser.parse("flowchart TD\n  " + decl).nodes().get(0);
        assertEquals(new FlowNode("A", shape, "text"), node);
    }

    @ParameterizedTest
    @MethodSource("shapes")
    void parsesQuotedShapeLabel(String decl, NodeShape shape) {
        String quoted = decl.replace("text", "\"a ; b (c) %% d\"");
        FlowNode node = FlowchartParser.parse("flowchart TD\n  " + quoted).nodes().get(0);
        assertEquals(new FlowNode("A", shape, "a ; b (c) %% d", List.of(), List.of(), Optional.empty(),
                Optional.empty(), Map.of(), LabelType.STRING), node);
    }

    @Test
    void keepsInnerBracketsInUnquotedLabel() {
        assertEquals("f(x) [1]", FlowchartParser.parse("graph TD\n A[f(x) [1]]").nodes().get(0).label());
    }

    @Test
    void plainNodeIsRectLabelledWithId() {
        assertEquals(new FlowNode("A", NodeShape.RECT, "A"), FlowchartParser.parse("graph TD\n A").nodes().get(0));
    }

    @Test
    void laterShapedDeclarationRedefinesNodeButBareOneDoesNot() {
        Flowchart chart = FlowchartParser.parse("graph TD\n A\n A{Q}\n A\n B[x]");
        assertEquals(List.of(new FlowNode("A", NodeShape.DIAMOND, "Q"), new FlowNode("B", NodeShape.RECT, "x").withDomNumber(3)),
                chart.nodes());
    }

    @Test
    void rejectsMalformedShapes() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n A[text"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n A[]"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n A((x)"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n A(((x))"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n >text]"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n [text]"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n A(text]"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n A[\"x\"y\"]"));
    }

    @Test
    void allowsEmptyQuotedLabel() {
        assertEquals(new FlowNode("A", NodeShape.RECT, "", List.of(), List.of(), Optional.empty(),
                Optional.empty(), Map.of(), LabelType.STRING),
                FlowchartParser.parse("graph TD\n A[\"\"]").nodes().get(0));
    }

    @Test
    void parsesShapedNodesSeparatedBySemicolon() {
        assertEquals(List.of(new FlowNode("A", NodeShape.RECT, "x"), new FlowNode("B", NodeShape.ROUND, "y").withDomNumber(1)),
                FlowchartParser.parse("graph TD\n A[x];B(y)").nodes());
    }

    @Test
    void parsesShapedNodesInsideEdges() {
        Flowchart chart = FlowchartParser.parse("graph TD\n A[Start] -->|go| B{Is it?}; B --> C");
        assertEquals(List.of(new FlowNode("A", NodeShape.RECT, "Start"),
                new FlowNode("B", NodeShape.DIAMOND, "Is it?").withDomNumber(1),
                new FlowNode("C").withDomNumber(3)), chart.nodes());
        assertEquals(2, chart.edges().size());
        assertEquals("go", chart.edges().get(0).label());
    }

    @Test
    void readsLookLayoutThemeFromFrontMatterConfig() {
        var c = FlowchartParser.parse(
                "---\nconfig:\n  theme: dark\n  look: classic\n  layout: dagre\n  other: x\n---\nflowchart LR\n  A-->B")
                .config();
        assertEquals("classic", c.look());
        assertEquals("dagre", c.layout());
        assertEquals("dark", c.theme());
        assertTrue(c.htmlLabels());
    }

    @Test
    void readsFrontMatterConfigWithCommentsAndQuotedKeys() {
        for (String head : List.of("config:\n  layout: dagre # x", "config:\n  \"layout\": dagre",
                "config: # settings\n  layout: dagre", "\"config\":  \t# settings\n  'layout' : 'dagre'#x")) {
            var c = FlowchartParser.parse("---\n" + head + "\n---\nflowchart LR\nA[x]").config();

            assertEquals("dagre", c.layout(), head);
        }
    }

    @Test
    void readsQuotedLookAndNestedHtmlLabelsFollowedByComments() {
        var c = FlowchartParser.parse("---\nconfig:\n  look: \"classic\" # old look\n"
                + "  flowchart:  # options\n    htmlLabels: false # svg text\n---\nflowchart LR\nA[x]").config();

        assertEquals("classic", c.look());
        assertEquals(false, c.htmlLabels());
    }

    @Test
    void readsConfigAsFlowMapping() {
        for (String head : List.of("config: {theme: dark, look: classic, layout: dagre, htmlLabels: false}",
                "\"config\": { 'theme' : 'dark', \"look\":\"classic\", layout: dagre, htmlLabels: \"false\", } # x",
                "config: {other: [a, {b: c}], x, y: , theme: dark, look: classic, layout: dagre, htmlLabels: false}")) {
            assertEquals(new FlowchartConfig("classic", "dagre", "dark", false), frontMatterConfig(head), head);
        }
    }

    @Test
    void readsNestedFlowchartFlowMapping() {
        for (String head : List.of("config: {flowchart: {htmlLabels: false}}",
                "config:\n  flowchart: {htmlLabels: false} # svg text",
                "config: {other: {htmlLabels: true}, flowchart: {curve: basis, htmlLabels: false}}")) {
            assertEquals(false, frontMatterConfig(head).htmlLabels(), head);
        }
        assertTrue(frontMatterConfig("config: {htmlLabels: true, flowchart: {htmlLabels: false}}").htmlLabels());
        assertEquals("dagre", frontMatterConfig("config:\n  flowchart: {htmlLabels: false}\n  layout: dagre").layout());
    }

    @Test
    void flowMappingKeepsQuotedCommas() {
        var c = frontMatterConfig("config: {title: \"a, b: {c} # d\", 'x,}': ']', theme: 'dark, layout: elk', "
                + "layout: dagre}");

        assertEquals("dark, layout: elk", c.theme());
        assertEquals("dagre", c.layout());
    }

    @Test
    void ignoresMalformedFlowMapping() {
        for (String head : List.of("config: {layout: dagre", "config: {layout: dagre} x", "config: {layout: dagre}# x",
                "config: {layout: \"dagre}", "config: {layout: dagre,, look: classic}", "config: {layout: {a: b}",
                "config: {layout: dagre # }", "config: {layout:dagre}", "config: {\n  layout: dagre\n}",
                "config:\n  flowchart: {htmlLabels: false",
                "config: {layout: dagre, x: " + "[".repeat(20_000) + "}",
                "config: {layout: dagre, x: " + "{a: ".repeat(16) + "b" + "}".repeat(17))) {
            assertEquals(FlowchartConfig.defaults(), frontMatterConfig(head), head);
        }
    }

    @Test
    void readsSpacingsFromFrontMatter() {
        for (String head : List.of("config:\n  flowchart:\n    nodeSpacing: 200 # x\n    rankSpacing: 100",
                "config:\n  flowchart: {nodeSpacing: 200, rankSpacing: 100}",
                "config: {flowchart: {nodeSpacing: 200, rankSpacing: 100}}")) {
            FlowchartConfig config = frontMatterConfig(head);

            assertEquals(200, config.nodeSpacing(), head);
            assertEquals(100, config.rankSpacing(), head);
        }
    }

    @Test
    void readsDiagramPaddingFromFrontMatter() {
        for (String head : List.of("config:\n  flowchart:\n    diagramPadding: 12.5 # x",
                "config:\n  flowchart: {diagramPadding: 12.5}",
                "config: {flowchart: {diagramPadding: 12.5}}",
                "config:\n  flowchart:\n    diagramPadding: \"12.5\"",
                "config:\n  flowchart: {diagramPadding: '12.5'}",
                "config: {flowchart: {diagramPadding: \"12.5\"}}")) {
            assertEquals(12.5, frontMatterConfig(head).diagramPadding(), head);
        }
        assertEquals(10_000, frontMatterConfig("config:\n  flowchart:\n    diagramPadding: 1e99").diagramPadding());
        assertEquals(10_000, frontMatterConfig("config: {flowchart: {diagramPadding: 1e99}}").diagramPadding());
        assertEquals(8, frontMatterConfig("config:\n  flowchart:\n    diagramPadding: \"20px\"").diagramPadding());
        assertEquals(8, frontMatterConfig("config: {flowchart: {diagramPadding: 20d}}").diagramPadding());
    }

    @Test
    void directiveDiagramPaddingOverridesFrontMatter() {
        FlowchartConfig config = FlowchartParser.parse("---\nconfig:\n  flowchart:\n    diagramPadding: 40\n---\n"
                + "%%{init: {'flowchart': {'diagramPadding': 0}}}%%\nflowchart LR\n A-->B").config();
        assertEquals(0, config.diagramPadding());
    }

    @Test
    void elkKeywordKeepsDiagramPadding() {
        FlowchartConfig config = FlowchartParser.parse(
                "%%{init: {'flowchart': {'diagramPadding': 40}}}%%\nflowchart-elk LR\n A-->B").config();
        assertEquals(40, config.diagramPadding());
    }

    @Test
    void directiveSpacingOverridesFrontMatter() {
        FlowchartConfig config = FlowchartParser.parse("---\nconfig:\n  flowchart:\n    nodeSpacing: 200\n"
                + "    rankSpacing: 100\n---\n%%{init: {'flowchart': {'nodeSpacing': 70}}}%%\nflowchart LR\n A-->B")
                .config();

        assertEquals(70, config.nodeSpacing());
        assertEquals(100, config.rankSpacing());
    }

    @Test
    void ignoresInvalidFrontMatterSpacing() {
        for (String value : List.of("-1", "1.5", "wide", "200d", "1e400", "\"200\"", "'200'", "0", "")) {
            for (String head : List.of("config:\n  flowchart:\n    nodeSpacing: " + value,
                    "config:\n  flowchart: {nodeSpacing: " + value + "}",
                    "config: {flowchart: {nodeSpacing: " + value + "}}")) {
                assertEquals(50, frontMatterConfig(head).nodeSpacing(), head);
            }
        }
        assertEquals(10_000, frontMatterConfig("config:\n  flowchart:\n    rankSpacing: 99999999999").rankSpacing());
        assertEquals(10_000, frontMatterConfig("config: {flowchart: {rankSpacing: 99999999999}}").rankSpacing());
    }

    @Test
    void readsCurve() {
        for (String head : List.of("config:\n  flowchart:\n    curve: stepBefore # x",
                "config:\n  flowchart:\n    curve: \"stepBefore\"",
                "config:\n  flowchart: {curve: stepBefore}",
                "config: {flowchart: {curve: 'stepBefore'}}")) {
            assertEquals("stepBefore", frontMatterConfig(head).curve(), head);
        }
        for (String head : List.of("config:\n  flowchart:\n    curve: wavy",
                "config:\n  flowchart: {curve: wavy}", "config:\n  look: neo")) {
            assertEquals("basis", frontMatterConfig(head).curve(), head);
        }
    }

    @Test
    void ignoresKeysOfOtherConfigSections() {
        for (String head : List.of(
                "config:\n  class:\n    htmlLabels: false\n  themeVariables:\n    theme: dark\n"
                        + "  sequence:\n    layout: dagre",
                "config:\n  flowchart:\n    extra:\n      nodeSpacing: 200\n      theme: dark",
                "config:\n  flowchart:\n    flowchart:\n      theme: dark")) {
            assertEquals(FlowchartConfig.defaults(), frontMatterConfig(head), head);
        }
        FlowchartConfig config = frontMatterConfig("config:\n    flowchart:\n        extra:\n            curve: a\n"
                + "        nodeSpacing: 200\n    class:\n        theme: forest\n    theme: dark");

        assertEquals(200, config.nodeSpacing());
        assertEquals("dark", config.theme());
    }

    @Test
    void flowchartSectionSetsLookLayoutAndTheme() {
        FlowchartConfig expected = new FlowchartConfig("classic", "dagre", "dark", true);
        String flow = "{look: classic, layout: dagre, theme: dark}";
        for (String head : List.of("config:\n  flowchart:\n    look: classic\n    layout: dagre\n    theme: dark",
                "config:\n  flowchart: " + flow, "config: {flowchart: " + flow + "}",
                "config:\n  flowchart: " + flow + "\n  look: neo\n  layout: elk\n  theme: forest")) {
            assertEquals(expected, frontMatterConfig(head), head);
        }
        String global = "%%{init: {'look': 'neo', 'layout': 'elk', 'theme': 'forest'}}%%";
        String section = "%%{init: {'flowchart': {'look': 'classic', 'layout': 'dagre', 'theme': 'dark'}}}%%";
        assertEquals(expected, frontMatterConfig("config:\n  flowchart: " + flow, global));
        assertEquals(expected, frontMatterConfig(
                "config:\n  flowchart: {look: neo, layout: elk, theme: forest}", section));
        assertEquals(new FlowchartConfig("classic", "elk", "forest", true), frontMatterConfig(
                "config:\n  look: classic\n  theme: forest\n  flowchart:\n    look: odd\n    theme: odd"));
    }

    private static FlowchartConfig frontMatterConfig(String head, String directive) {
        return FlowchartParser.parse("---\n" + head + "\n---\n" + directive + "\nflowchart LR\n A-->B").config();
    }

    private static FlowchartConfig frontMatterConfig(String head) {
        return FlowchartParser.parse("---\n" + head + "\n---\nflowchart LR\n A-->B").config();
    }

    @Test
    void readsFrontMatterTitleUpToItsComment() {
        assertTitle("My title", "\"My title\" # draft");
        assertTitle("My title", "My title # draft");
        assertTitle("C# notes", "C# notes");
        assertTitle("a # b", "\"a # b\"");
        assertTitle("it's", "'it''s' # x");
        assertTitle("say \"hi\"", "\"say \\\"hi\\\"\"");
        assertTitle("\"a\" b", "\"a\" b");
    }

    @Test
    void decodesDoubleQuotedTitle() {
        assertTitle("Caf\u00e9 \"au\" lait\tx \\ y", "\"Caf\\u00e9 \\\"au\\\" lait\\tx \\\\ y\"");
        assertTitle("A\u00e9\uD83D\uDE00", "\"\\x41\\u00e9\\U0001F600\"");
        assertTitle("\n\u0085\u00a0\u2028\u2029 /", "\"\\n\\N\\_\\L\\P\\ \\/\"");
    }

    @Test
    void decodesSingleQuotedTitle() {
        assertTitle("It's \\n here", "'It''s \\n here'");
    }

    @Test
    void keepsMalformedEscape() {
        assertTitle("a \\q b", "\"a \\q b\"");
        assertTitle("\\u12", "\"\\u12\"");
        assertTitle("\\UFFFFFFFF", "\"\\UFFFFFFFF\"");
    }

    @Test
    void decodesFlowMappingValue() {
        assertEquals("dark", frontMatterConfig("config: {theme: \"d\\u0061rk\"}").theme());
        assertEquals("it's", frontMatterConfig("config: {theme: 'it''s'}").theme());
    }

    private static void assertTitle(String expected, String written) {
        Flowchart chart = FlowchartParser.parse("---\ntitle: " + written + "\n---\nflowchart LR\nA[x]");

        assertEquals(Optional.of(expected), chart.title(), written);
    }

    @Test
    void tellsWrittenDefaultThemeFromNoTheme() {
        assertEquals("redux-color", FlowchartParser.parse("flowchart LR\n A-->B").config().theme());
        assertEquals("default", FlowchartParser.parse("---\nconfig:\n  theme: default\n---\nflowchart LR\n A-->B")
                .config().theme());
    }

    @Test
    void htmlLabelsPrefersTopLevelOverFlowchartKey() {
        String head = "---\nconfig:\n";
        assertEquals(false, FlowchartParser.parse(head + "  htmlLabels: false\n---\nflowchart LR\n A-->B")
                .config().htmlLabels());
        assertEquals(false, FlowchartParser.parse(head + "  flowchart:\n    htmlLabels: false\n---\nflowchart LR\n A-->B")
                .config().htmlLabels());
        assertEquals(true, FlowchartParser.parse(head + "  htmlLabels: true\n  flowchart:\n    htmlLabels: false\n---\nflowchart LR\n A-->B")
                .config().htmlLabels());
    }

    @Test
    void configDefaultsWhenFrontMatterHasNoConfig() {
        var expected = io.github.k4md4m.mermaid4j.internal.model.FlowchartConfig.defaults();
        assertEquals(expected, FlowchartParser.parse("flowchart LR\n A-->B").config());
        assertEquals(expected, FlowchartParser.parse("---\ntitle: T\n---\nflowchart LR\n A-->B").config());
        assertEquals("neo", expected.look());
        assertEquals("elk", expected.layout());
        assertTrue(expected.htmlLabels());
    }

    @Test
    void readsConfigFromInitDirective() {
        var c = FlowchartParser.parse("%%{init: {'look':'classic', \"layout\":\"dagre\", 'theme':'default',"
                + " 'flowchart': {'htmlLabels': false}}}%%\nflowchart LR\n A-->B").config();

        assertEquals(new FlowchartConfig("classic", "dagre", "default", false), c);
    }

    @Test
    void readsMultiLineDirectiveBeforeAndAfterHeader() {
        Flowchart chart = FlowchartParser.parse(
                "%%{init: {\n 'theme': 'dark'\n}}%%\nflowchart LR\n%%{init: {\n 'layout': 'dagre'\n}}%%\n A-->B");

        assertEquals("dark", chart.config().theme());
        assertEquals("dagre", chart.config().layout());
        assertEquals(1, chart.edges().size());
    }

    @Test
    void initDirectiveOverridesFrontMatter() {
        // Mermaid's preprocessDiagram merges with cleanAndMerge(frontMatter, directive): the directive wins.
        var c = FlowchartParser.parse("---\nconfig:\n  theme: forest\n  look: classic\n  flowchart:\n"
                + "    htmlLabels: true\n---\n"
                + "%%{init: {'theme':'dark', 'flowchart':{'htmlLabels':false}}}%%\nflowchart LR\n A-->B").config();

        assertEquals("dark", c.theme());
        assertEquals("classic", c.look());
        assertEquals(false, c.htmlLabels());
    }

    @Test
    void globalHtmlLabelsWinsOverDirectiveFlowchartKey() {
        var c = FlowchartParser.parse("---\nconfig:\n  htmlLabels: true\n---\n"
                + "%%{init: {'flowchart':{'htmlLabels':false}}}%%\nflowchart LR").config();

        assertTrue(c.htmlLabels());
    }

    @Test
    void keepsLineNumbersAfterMultiLineDirective() {
        ParseException e = assertThrows(ParseException.class, () -> FlowchartParser.parse(
                "%%{init: {\n 'theme': 'dark'\n}}%%\nflowchart LR\n A[\"x"));

        assertEquals("Line 5: unterminated string", e.getMessage());
    }

    @Test
    void ignoresMalformedMultiLineDirective() {
        Flowchart chart = FlowchartParser.parse("%%{init: {\n theme: \n}}%%\nflowchart LR\n A-->B");

        assertEquals(FlowchartConfig.defaults(), chart.config());
        assertEquals(1, chart.edges().size());
    }

    @Test
    void joinsLinesAtEdgeOperators() {
        assertEdges("flowchart TD\nA -->\n B", "A>B:");
        assertEdges("flowchart TD\nA[t]\n  -->|yes| B\n  --> C", "A>B:yes", "B>C:");
        assertEdges("flowchart TD\nA -- t -->\n B", "A>B:t");
        assertEdges("flowchart TD\nA\n-- t --> B", "A>B:t");
        assertEdges("flowchart TD\nA -->\n\n B", "A>B:");
        assertEdges("flowchart TD\nA -->\n%% note\n B", "A>B:");
        assertEdges("flowchart TD\nA --> %% note\n B", "A>B:");
        assertEdges("flowchart TD\nA ==>\nB\n-.->\nC", "A>B:", "B>C:");
        assertEdges("flowchart TD\nA-->B\n~~~ C", "A>B:", "B>C:");
        assertEdges("flowchart TD\nA e1@-->\nB", "A>B:");
        assertEdges("flowchart TD\nA --x\nB\n<--> C", "A>B:", "B>C:");
        assertEdges("flowchart TD; A\n--> B", "A>B:");
        assertEdges("flowchart TD\nC; A -->\nB[\"x;\ny\"]\n--> D", "A>B:", "B>D:");
        assertEdges("flowchart TD\nA\n--> B; C -->\nD; E\n--> F", "A>B:", "C>D:", "E>F:");
        // Mermaid reads x--> as an operator; here x stays a node id.
        assertEdges("flowchart TD\nA-->B\nx-->C", "A>B:", "x>C:");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '#', value = {
            "A-->B;\\n--> C # 3",
            "A -->;\\nB # 2",
            "A --> # 2",
            "A -->\\n\\n # 2",
            "--> B # 2",
            "subgraph s\\n--> B\\nend # 3",
            "subgraph s\\nA\\nend\\n--> B # 5",
            "classDef c fill:red\\n--> B # 3",
            "A\\nstyle A fill:red\\n--> B # 4",
            "A -->\\nsubgraph s\\nB\\nend # 2",
            "subgraph s\\nA -->\\nend # 3",
            "A\\n--> B; linkStyle 9 stroke:red # 3",
            "A -->\\nB; C -->\\n; # 3",
            "A\\n--> B; D[\\n--> E # 3",
    })
    void keepsErrorsForDanglingEdgeOperators(String body, int line) {
        String source = "flowchart TD\n" + body.replace("\\n", "\n");

        ParseException e = assertThrows(ParseException.class, () -> FlowchartParser.parse(source));

        assertTrue(e.getMessage().startsWith("Line " + line + ":"), e.getMessage());
    }

    private static void assertEdges(String source, String... expected) {
        assertEquals(List.of(expected), FlowchartParser.parse(source).edges().stream()
                .map(edge -> edge.from() + ">" + edge.to() + ":" + edge.label()).toList(), source);
    }

    @Test
    void keepsPercentSignsInLabels() {
        Flowchart chart = FlowchartParser.parse("flowchart TD\n subgraph S[t %% u]\n"
                + "  A[50%% off] --> B(1 %% 2)\n  B -->|a %% b| C{x %% y}\n end");
        assertEquals(List.of("50%% off", "1 %% 2", "x %% y"),
                chart.nodes().stream().map(FlowNode::label).toList());
        assertEquals("a %% b", chart.edges().get(1).label());
        assertEquals("t %% u", chart.subgraphs().get(0).title());
    }

    @Test
    void keepsPercentSignsInInlineEdgeText() {
        Flowchart chart = FlowchartParser.parse("flowchart TD\n A -- a %% b --> B");
        assertEquals("a %% b", chart.edges().get(0).label());
    }

    @Test
    void stillDropsTrailingComments() {
        Flowchart chart = FlowchartParser.parse("flowchart TD\n A[x %% y] --> B %% see C[\n"
                + " B --> C; %% \"open (\n D[one\n two] --> E %% {|\n E -->|t| F");
        assertEquals("x %% y", chart.nodes().get(0).label());
        assertEquals(6, chart.nodes().size());
        assertEquals(4, chart.edges().size());
    }
}
