// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.MermaidLimitException;
import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.model.Stroke;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StatementParserTest {

    private static FlowEdge edge(String operator) {
        List<FlowEdge> edges = FlowchartParser.parse("graph TD\n  A " + operator + " B").edges();
        assertEquals(1, edges.size());
        return edges.get(0);
    }

    @ParameterizedTest
    @CsvSource({
        "-->,NORMAL,NONE,POINT,1", "--->,NORMAL,NONE,POINT,2", "---,NORMAL,NONE,NONE,1",
        "----,NORMAL,NONE,NONE,2", "==>,THICK,NONE,POINT,1", "===>,THICK,NONE,POINT,2",
        "===,THICK,NONE,NONE,1", "-.->,DOTTED,NONE,POINT,1", "-..->,DOTTED,NONE,POINT,2",
        "-.-,DOTTED,NONE,NONE,1", "~~~,INVISIBLE,NONE,NONE,1", "~~~~,INVISIBLE,NONE,NONE,2",
        "--o,NORMAL,NONE,CIRCLE,1", "--x,NORMAL,NONE,CROSS,1", "<-->,NORMAL,POINT,POINT,1",
        "o--o,NORMAL,CIRCLE,CIRCLE,1", "x--x,NORMAL,CROSS,CROSS,1", "<==>,THICK,POINT,POINT,1",
        "<-.->,DOTTED,POINT,POINT,1", "<---->,NORMAL,POINT,POINT,3"})
    void parsesEveryEdgeType(String operator, Stroke stroke, ArrowHead start, ArrowHead end, int length) {
        assertEquals(new FlowEdge("L_A_B_0", "A", "B", stroke, start, end, length, ""), edge(operator));
    }

    @Test
    void parsesEdgeWithoutSpaces() {
        assertEquals(new FlowEdge("L_A_B_0", "A", "B", Stroke.NORMAL, ArrowHead.NONE, ArrowHead.POINT, 1, ""),
                FlowchartParser.parse("graph TD\nA-->B").edges().get(0));
        assertEquals(List.of(new FlowNode("A"), new FlowNode("B").withDomNumber(1)),
                FlowchartParser.parse("graph TD\nA-->B").nodes());
    }

    @Test
    void parsesPipeLabel() {
        assertEquals("yes", edge("-->|yes|").label());
        assertEquals("two words", edge("==>| \"two words\" |").label());
        assertEquals(Stroke.DOTTED, edge("-.->|x|").stroke());
    }

    @Test
    void readsPipeInsideQuotedEdgeLabel() {
        assertEquals("q | r", edge("-->|\"q | r\"|").label());
        assertEquals(LabelType.STRING, edge("-->| \"q | r\" |").labelType());
        FlowEdge markdown = edge("-->|\"`a | b`\"|");
        assertEquals("a | b", markdown.label());
        assertEquals(LabelType.MARKDOWN, markdown.labelType());
        assertEquals(List.of("a | b", "c"), labels("A-->|\"a | b\"|B -->|c| D"));
        assertEquals("|x|", edge("--|x|-->").label());
        assertThrows(ParseException.class, () -> FlowchartParser.parse("flowchart TD\nA -->|\"a | b| C"));
    }

    @Test
    void readsOperatorInsideQuotedEdgeText() {
        assertEquals("a --> b", edge("-- \"a --> b\" -->").label());
        assertEquals("a ==> b", edge("== \"a ==> b\" ==>").label());
        assertEquals("a .-> b", edge("-. \"a .-> b\" .->").label());
        assertEquals("a --> b", edge("-- \"`a --> b`\" -->").label());
        assertEquals(List.of("a --> b", "c ==> d"),
                labels("A -- \"a --> b\" --> B -- \"c ==> d\" --> D"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("flowchart TD\nA -- \"a --> b --> C"));
    }

    @Test
    void readsManyQuotedLabelsOnOneLineQuickly() {
        String source = "flowchart TD\nA" + " -->|\"a|b\"| A -- \"c --> d\" --> A".repeat(200);
        assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> assertEquals(400, FlowchartParser.parse(source).edges().size()));
    }

    private static List<String> labels(String statement) {
        return FlowchartParser.parse("flowchart TD\n" + statement).edges().stream().map(FlowEdge::label).toList();
    }

    @Test
    void trimsEdgeLabels() {
        assertEquals("", edge("-->|\" \"|").label());
        assertEquals("", edge("--\" \"-->").label());
        assertEquals("yes", edge("-->|\" yes \"|").label());
        FlowEdge markdown = edge("-->|\"` **a** `\"|");
        assertEquals("**a**", markdown.label());
        assertEquals(LabelType.MARKDOWN, markdown.labelType());
        assertEquals("x", edge("-->|\"\u00a0x\u00a0\"|").label());
        assertEquals("x", edge("-- \u00a0x\u00a0 -->").label());
        assertEquals("&nbsp;", edge("-->|\"&nbsp;\"|").label());
    }

    @Test
    void parsesInlineLabels() {
        assertEquals("some text", edge("-- some text -->").label());
        assertEquals(new FlowEdge("L_A_B_0", "A", "B", Stroke.NORMAL, ArrowHead.NONE, ArrowHead.NONE, 1, "text"),
                edge("-- text ---"));
        assertEquals(Stroke.THICK, edge("== text ==>").stroke());
        assertEquals(Stroke.DOTTED, edge("-. text .->").stroke());
        assertEquals(ArrowHead.CROSS, edge("-- text --x").endHead());
        FlowEdge both = edge("x-- text --x");
        assertEquals(ArrowHead.CROSS, both.startHead());
        assertEquals(ArrowHead.CROSS, both.endHead());
    }

    @Test
    void rejectsMismatchedInlineOperators() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\nA == text --> B"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\nA -- text"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\nA -->|text B"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\nA -->"));
    }

    @Test
    void acceptsPunctuationInNodeIds() {
        for (String id : List.of("src/main.ts", "A#b", "A*", "A'b", "A+b!", "A?", "A$x", "A\\b", "A:b", "A,b")) {
            var chart = FlowchartParser.parse("graph TD\n" + id + "-->C");
            assertEquals(List.of(new FlowNode(id), new FlowNode("C").withDomNumber(1)), chart.nodes(), id);
            assertEquals("L_" + id + "_C_0", chart.edges().get(0).id());
        }
        assertEquals("C%y", FlowchartParser.parse("graph TD\nA$x-->C%y").edges().get(0).to());
        var classed = FlowchartParser.parse("graph TD\nA:::k-->B");
        assertEquals(List.of("A", "B"), classed.nodes().stream().map(FlowNode::id).toList());
        assertEquals(List.of("k"), classed.nodes().get(0).classes());
        assertEquals(List.of("L_A_C_0", "L_B_C_0"),
                FlowchartParser.parse("graph TD\nA & B --> C").edges().stream().map(FlowEdge::id).toList());
        assertEquals(ArrowHead.CROSS, edge("--x").endHead());
        for (String op : List.of("--x", "-.->", "==>")) {
            assertEquals("L_A_B_0", FlowchartParser.parse("graph TD\nA" + op + "B").edges().get(0).id(), op);
        }
        assertEquals(List.of(new FlowNode("A"), new FlowNode("B").withDomNumber(1)),
                FlowchartParser.parse("graph TD\nA-->B %% note").nodes());
    }

    @Test
    void ignoresTopLevelDirection() {
        var chart = FlowchartParser.parse("flowchart TB\ndirection LR");
        assertEquals(Direction.TB, chart.direction());
        assertEquals(List.of(), chart.nodes());
        assertThrows(ParseException.class, () -> FlowchartParser.parse("flowchart TB\ndirection XY"));
        assertEquals("direction", FlowchartParser.parse("flowchart TB\ndirection --> B").edges().get(0).from());
    }

    @Test
    void rendersPunctuatedIdsAsWellFormedXml() throws Exception {
        String svg = Mermaid.render("flowchart TB\nA'b/c --> D");
        var document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(svg.getBytes(StandardCharsets.UTF_8)));
        assertEquals("svg", document.getDocumentElement().getTagName());
    }

    @Test
    void parsesChains() {
        var chart = FlowchartParser.parse("graph LR\nA --> B -.-> C ==> D");
        assertEquals(List.of("L_A_B_0", "L_B_C_0", "L_C_D_0"), chart.edges().stream().map(FlowEdge::id).toList());
        assertEquals(Stroke.DOTTED, chart.edges().get(1).stroke());
        assertEquals(4, chart.nodes().size());
    }

    @Test
    void parsesAmpersandGroups() {
        var chart = FlowchartParser.parse("graph TD\nA & B --> C & D");
        assertEquals(List.of("L_A_C_0", "L_A_D_0", "L_B_C_0", "L_B_D_0"),
                chart.edges().stream().map(FlowEdge::id).toList());
        assertEquals(List.of(new FlowNode("A"), new FlowNode("B").withDomNumber(1), new FlowNode("C").withDomNumber(2),
                new FlowNode("D").withDomNumber(3)), chart.nodes());
    }

    @Test
    void numbersRepeatedEdgesLikeMermaid() {
        var chart = FlowchartParser.parse("graph TD\nA --> B\nA --> B\nA --> B; B --> A");
        assertEquals(List.of("L_A_B_0", "L_A_B_2", "L_A_B_3", "L_B_A_0"),
                chart.edges().stream().map(FlowEdge::id).toList());
    }

    @Test
    void keepsDashesAndDotsInsideIds() {
        var chart = FlowchartParser.parse("graph TD\nnode-1 --> a.b");
        assertEquals("L_node-1_a.b_0", chart.edges().get(0).id());
    }

    @Test
    void capsLengthAtTen() {
        assertEquals(10, edge("-".repeat(30) + ">").length());
    }

    @Test
    void enforcesEdgeLimit() {
        StringBuilder sb = new StringBuilder("graph TD\n");
        for (int i = 0; i <= ParseLimits.DEFAULTS.maxEdges(); i++) {
            sb.append("A --> B\n");
        }
        assertThrows(ParseException.class, () -> FlowchartParser.parse(sb.toString()));
    }

    @Test
    void scansLongOperatorRunsInInlineTextQuickly() {
        String source = "graph TD\nA -. " + ".".repeat(40_000) + " B";
        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> assertThrows(ParseException.class, () -> FlowchartParser.parse(source)));
    }

    @Test
    void readsMetadataAfterClassName() {
        for (String statement : List.of("A:::k@{ shape: circle } --> B", "A:::k @{ shape: circle } --> B")) {
            Flowchart chart = FlowchartParser.parse("flowchart LR\n" + statement);
            FlowNode a = chart.nodes().get(0);
            assertEquals(NodeShape.CIRCLE, a.shape());
            assertEquals("A", a.label());
            assertEquals(List.of("k"), a.classes());
            assertEquals(List.of("L_A_B_0"), chart.edges().stream().map(FlowEdge::id).toList());
        }

        FlowNode bracketed = FlowchartParser.parse("flowchart LR\nA[x]:::k@{ shape: circle }").nodes().get(0);
        assertEquals(NodeShape.CIRCLE, bracketed.shape());
        assertEquals("x", bracketed.label());
        assertEquals(List.of("k"), bracketed.classes());

        Flowchart group = FlowchartParser.parse("flowchart LR\nA --> B:::k@{ label: \"q\" } & C");
        FlowNode b = group.nodes().get(1);
        assertEquals(NodeShape.RECT, b.shape());
        assertEquals("q", b.label());
        assertEquals(List.of("k"), b.classes());
        assertEquals(List.of("L_A_B_0", "L_A_C_0"), group.edges().stream().map(FlowEdge::id).toList());
    }

    @Test
    void rejectsBracketsAfterClassName() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("flowchart LR\nA:::k[x]"));
    }

    private static FlowSubgraph sub(Flowchart chart, String id) {
        return chart.subgraphs().stream().filter(g -> g.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void routesMetadataToDeclaredSubgraph() {
        Flowchart chart = FlowchartParser.parse("""
                flowchart TB
                  subgraph one
                    a1-->a2
                  end
                  one@{ view: collapsed }
                  one@{ view: expanded, shape: rect }
                """);
        assertEquals(1, chart.subgraphs().size());
        assertEquals(true, sub(chart, "one").collapsed());
        assertEquals("rect", sub(chart, "one").metadata().get("shape"));
        assertEquals(List.of("a1", "a2"), chart.nodes().stream().map(n -> n.id()).toList());
    }

    @Test
    void metadataBeforeSubgraphDeclarationStaysOnNode() {
        Flowchart chart = FlowchartParser.parse("""
                flowchart TB
                  one@{ shape: rect }
                  subgraph one
                    a1
                  end
                """);
        assertEquals(false, sub(chart, "one").collapsed());
        assertEquals(true, sub(chart, "one").metadata().isEmpty());
    }

    @Test
    void parsesSubgraphWithTitle() {
        Flowchart chart = FlowchartParser.parse("""
                flowchart TB
                  subgraph ide1 [one]
                    a1-->a2
                  end
                  subgraph "Two words"
                    b1
                  end
                  subgraph plain
                    c1
                  end
                """);
        assertEquals(new FlowSubgraph("ide1", "one", List.of("a1", "a2"), Optional.empty()),
                chart.subgraphs().get(0));
        assertEquals(new FlowSubgraph("subGraph1", "Two words", List.of("b1"), Optional.empty(),
                Map.of(), LabelType.STRING),
                chart.subgraphs().get(1));
        assertEquals("plain", chart.subgraphs().get(2).title());
    }

    @Test
    void parsesNestedSubgraphsWithDirection() {
        Flowchart chart = FlowchartParser.parse("""
                flowchart LR
                  subgraph TOP
                    direction TB
                    subgraph B1
                      direction RL
                      i1 --> f1
                    end
                    x
                  end
                """);
        assertEquals(List.of("B1", "TOP"), chart.subgraphs().stream().map(FlowSubgraph::id).toList());
        assertEquals(Optional.of(Direction.RL), sub(chart, "B1").direction());
        assertEquals(Optional.of(Direction.TB), sub(chart, "TOP").direction());
        assertEquals(List.of("B1", "x"), sub(chart, "TOP").members());
    }

    @Test
    void subgraphIdAsEdgeEndpointIsNotANode() {
        Flowchart chart = FlowchartParser.parse("""
                flowchart TB
                  A --> one --> B
                  subgraph one
                    a1
                  end
                """);
        assertEquals(List.of("A", "B", "a1"), chart.nodes().stream().map(FlowNode::id).toList());
        assertEquals(List.of("L_A_one_0", "L_one_B_0"), chart.edges().stream().map(FlowEdge::id).toList());
    }

    @Test
    void keepsNodeInFirstSubgraph() {
        Flowchart chart = FlowchartParser.parse("""
                flowchart TB
                  subgraph one
                    a --> b
                  end
                  subgraph two
                    b --> c
                  end
                """);
        assertEquals(List.of("a", "b"), sub(chart, "one").members());
        assertEquals(List.of("c"), sub(chart, "two").members());
    }

    @Test
    void rejectsUnmatchedEndAndUnterminatedSubgraph() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("flowchart TB\n  A\n  end"));
        assertThrows(ParseException.class, () -> FlowchartParser.parse("flowchart TB\n  subgraph s\n  A"));
    }

    @Test
    void anonymousSubgraphIdCountsEveryClosedSubgraph() {
        Flowchart chart = FlowchartParser.parse("""
                flowchart TB
                  subgraph "a b"
                    x
                  end
                  subgraph named
                    y
                  end
                  subgraph "c d"
                    z
                  end
                """);
        assertEquals(List.of("subGraph0", "named", "subGraph2"),
                chart.subgraphs().stream().map(FlowSubgraph::id).toList());
    }

    @Test
    void nodeInParentAndChildBelongsToChild() {
        Flowchart chart = FlowchartParser.parse("""
                flowchart TB
                  subgraph outer
                    n
                    subgraph inner
                      n
                      m
                    end
                  end
                """);
        assertEquals(List.of("n", "m"), sub(chart, "inner").members());
        assertEquals(List.of("inner"), sub(chart, "outer").members());
    }

    @Test
    void rejectsTooDeepNestingAndTooManySubgraphs() {
        String deep = "flowchart TB\n" + "subgraph s\n".repeat(ParseLimits.DEFAULTS.maxSubgraphDepth() + 1);
        assertThrows(ParseException.class, () -> FlowchartParser.parse(deep));
        String many = "flowchart TB\n" + "subgraph s\nend\n".repeat(FlowchartParser.MAX_SUBGRAPHS + 1);
        assertThrows(ParseException.class, () -> FlowchartParser.parse(many));
    }

    /** A chain of {@code depth} subgraphs built by reopening, never more than two open at once. */
    private static String reopenedChain(int depth) {
        StringBuilder source = new StringBuilder("flowchart TB\n");
        for (int i = 1; i < depth; i++) {
            source.append("subgraph s").append(i + 1).append("\nsubgraph s").append(i).append("\nend\nend\n");
        }
        return source.toString();
    }

    @Test
    void countsReopenedSubgraphsTowardsDepthLimit() {
        int max = ParseLimits.DEFAULTS.maxSubgraphDepth();
        LimitException e = assertThrows(LimitException.class,
                () -> FlowchartParser.parse(reopenedChain(max + 1)));
        assertEquals("subgraph depth", e.limit());
        assertEquals(max + 1, e.found());
        assertDoesNotThrow(() -> Mermaid.render(reopenedChain(max)));
    }

    @Test
    void rejectsVeryDeepContainmentOnSmallStack() throws InterruptedException {
        StringBuilder source = new StringBuilder("flowchart TB\nsubgraph s0\nA\nend\n");
        for (int i = 1; i < 950; i++) {
            source.append("subgraph s").append(i).append("\ns").append(i - 1).append("\nend\n");
        }
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread thread = new Thread(null, () -> {
            try {
                Mermaid.render(source.toString());
            } catch (Throwable t) {
                thrown.set(t);
            }
        }, "small-stack", 512 * 1024);
        thread.start();
        thread.join();
        assertInstanceOf(MermaidLimitException.class, thrown.get());
        assertEquals("subgraph depth", ((MermaidLimitException) thrown.get()).limit());
    }

    @Test
    void parsesUserDefinedEdgeId() {
        FlowEdge e = FlowchartParser.parse("graph TD\nA e1@--> B").edges().get(0);
        assertEquals("e1", e.id());
        assertEquals("B", e.to());
        assertEquals("e2", FlowchartParser.parse("graph TD\nA e2@-- text --> B").edges().get(0).id());
        assertEquals("text", FlowchartParser.parse("graph TD\nA e2@-- text --> B").edges().get(0).label());
        assertEquals("e3", FlowchartParser.parse("graph TD\nA e3@-->|yes| B").edges().get(0).id());
    }

    @Test
    void duplicateUserEdgeIdFallsBackToGeneratedId() {
        List<FlowEdge> edges = FlowchartParser.parse("graph TD\nA e1@--> B\nB e1@--> C").edges();
        assertEquals("e1", edges.get(0).id());
        assertEquals("L_B_C_0", edges.get(1).id());
    }

    @Test
    void edgeIdGoesToLastSourceAndFirstTarget() {
        Flowchart chart = FlowchartParser.parse(
                "flowchart LR\nA & B e1@--> C & D\ne1@{ animate: true }\nclass e1 hot");
        assertEquals(List.of("L_A_C_0", "L_A_D_0", "e1", "L_B_D_0"),
                chart.edges().stream().map(FlowEdge::id).toList());
        FlowEdge bc = chart.edges().get(2);
        assertEquals("B", bc.from());
        assertEquals("C", bc.to());
        assertEquals("true", bc.metadata().get("animate"));
        assertEquals(List.of("hot"), bc.classes());
        assertEquals(List.of("e1", "L_A_C_2", "L_A_C_3", "L_A_C_4"),
                FlowchartParser.parse("flowchart LR\nA & A e1@--> C & C").edges().stream()
                        .map(FlowEdge::id).toList());
        assertEquals(List.of("e1", "L_B_C_0"),
                FlowchartParser.parse("flowchart LR\nA e1@--> B\nB e1@--> C").edges().stream()
                        .map(FlowEdge::id).toList());
    }

    @Test
    void unquotesSubgraphId() {
        Flowchart chart = FlowchartParser.parse(
                "flowchart LR\nsubgraph \"one\"[\"Title\"]\nA\nend\none --> C");
        assertEquals("one", sub(chart, "one").id());
        assertEquals("Title", sub(chart, "one").title());
        assertEquals(List.of("A", "C"), chart.nodes().stream().map(FlowNode::id).toList());
        Flowchart spaced = FlowchartParser.parse(
                "flowchart LR\nsubgraph \"one two\"[\"one two\"]\nA\nend");
        assertEquals("one two", spaced.subgraphs().get(0).id());
        Flowchart bare = FlowchartParser.parse("flowchart LR\nsubgraph \"p q\"\nA\nend");
        assertEquals("subGraph0", bare.subgraphs().get(0).id());
    }

    @Test
    void parsesEdgeMetadata() {
        FlowEdge e = FlowchartParser.parse("graph TD\nA e1@--> B\ne1@{ animate: true, curve: \"linear\" }")
                .edges().get(0);
        assertEquals("true", e.metadata().get("animate"));
        assertEquals("linear", e.metadata().get("curve"));
        assertEquals(Map.of(), edge("-->").metadata());
    }

    @Test
    void singleQuotedMetadataValues() {
        Flowchart view = FlowchartParser.parse("graph TD\nsubgraph S\nA\nend\nS@{ view: 'collapsed' }");
        assertEquals(true, sub(view, "S").collapsed());
        Flowchart animate = FlowchartParser.parse("graph TD\nA e1@--> B\ne1@{ animate: 'true' }");
        assertEquals(true, animate.edges().get(0).animated(animate.classDefs()));
        assertEquals("slow", edgeMetadata("animation: 'slow'").get("animation"));
        assertEquals(Map.of("curve", "a, b: c", "animate", "true"),
                edgeMetadata("curve: 'a, b: c', animate: true"));
        assertEquals(Map.of("curve", "it's"), edgeMetadata("curve: 'it''s'"));
        assertEquals(Map.of("curve", "it's", "animate", "true"), edgeMetadata("curve: it's, animate: true"));
        assertEquals(Map.of("a", "x, 'y'", "b", "say \"hi\", ok", "c", "it's, so", "d", "z"),
                edgeMetadata("a: \"x, 'y'\", b: 'say \"hi\", ok', c: \"it's, so\", d: z"));
        assertEquals(Map.of("a", "", "b", "'"), edgeMetadata("a: '', b: ''''"));
    }

    private static Map<String, String> edgeMetadata(String body) {
        return FlowchartParser.parse("graph TD\nA e1@--> B\ne1@{ " + body + " }").edges().get(0).metadata();
    }

    @Test
    void classStatementAppliesToEdgeById() {
        Flowchart chart = FlowchartParser.parse("graph TD\nA e1@--> B\nclass e1 animate");
        assertEquals(List.of("animate"), chart.edges().get(0).classes());
    }

    @Test
    void classStatementAppliesToSubgraph() {
        Flowchart chart = FlowchartParser.parse("graph TD\nsubgraph one\nA\nend\nclass one hot");
        assertEquals(List.of("hot"), sub(chart, "one").classes());
    }

    @Test
    void edgeAnimatedByMetadataOrClassStyle() {
        Flowchart plain = FlowchartParser.parse("graph TD\nA e1@--> B");
        assertEquals(false, plain.edges().get(0).animated(plain.classDefs()));
        Flowchart meta = FlowchartParser.parse("graph TD\nA e1@--> B\ne1@{ animate: true }");
        assertEquals(true, meta.edges().get(0).animated(meta.classDefs()));
        Flowchart anim = FlowchartParser.parse("graph TD\nA e1@--> B\ne1@{ animation: fast }");
        assertEquals(true, anim.edges().get(0).animated(anim.classDefs()));
        Flowchart cls = FlowchartParser.parse(
                "graph TD\nA e1@--> B\nclassDef fx animation: dash 1s linear infinite\nclass e1 fx");
        assertEquals(true, cls.edges().get(0).animated(cls.classDefs()));
    }

    private static List<List<String>> linkStyles(String statements) {
        return FlowchartParser.parse("graph TD\nA-->B-->C-->D\n" + statements).edges().stream()
                .map(FlowEdge::styles).toList();
    }

    @Test
    void parsesLinkStyleForIndexAndList() {
        assertEquals(List.of(List.of(), List.of("stroke:#333", "stroke-width:4px", "fill:none"), List.of()),
                linkStyles("linkStyle 1 stroke:#333,stroke-width:4px;"));
        List<String> red = List.of("stroke:red", "fill:none");
        assertEquals(List.of(red, List.of(), red), linkStyles("linkStyle 0,2 stroke:red"));
    }

    @Test
    void addsFillNoneAsMermaidDoes() {
        assertEquals(List.of("stroke:red", "fill:blue"), linkStyles("linkStyle 0 stroke:red,fill:blue").get(0));
        assertEquals(List.of("stroke:red", "fill:blue", "fill:none"),
                linkStyles("linkStyle 0 stroke:red, fill:blue").get(0));
    }

    @Test
    void putsDefaultLinkStyleBeforeOwnAlsoOnLaterEdges() {
        List<List<String>> styles = linkStyles("linkStyle 0 stroke:red\nlinkStyle default color:blue\nD-->E");
        assertEquals(List.of("color:blue", "stroke:red", "fill:none"), styles.get(0));
        assertEquals(List.of("color:blue"), styles.get(1));
        assertEquals(List.of("color:blue"), styles.get(3));
    }

    @Test
    void replacesEarlierLinkStyle() {
        assertEquals(List.of("stroke:blue", "fill:none"),
                linkStyles("linkStyle 0 stroke:red\nlinkStyle 0 stroke:blue").get(0));
        assertEquals(List.of("color:blue"),
                linkStyles("linkStyle default color:red\nlinkStyle default color:blue").get(0));
    }

    @Test
    void keepsStylesAroundInterpolate() {
        assertEquals(List.of("stroke:red", "fill:none"),
                linkStyles("linkStyle 0 interpolate basis stroke:red").get(0));
        assertEquals(List.of("stroke:red", "fill:none"),
                linkStyles("linkStyle 0 stroke:red\nlinkStyle 0 interpolate basis;").get(0));
        assertEquals(List.of("stroke:red"),
                linkStyles("linkStyle default stroke:red\nlinkStyle default interpolate cardinal").get(2));
    }

    private static List<String> curves(String statements) {
        return FlowchartParser.parse("graph TD\nA e1@-->B-->C-->D\n" + statements).edges().stream()
                .map(e -> e.metadata().getOrDefault("curve", "none")).toList();
    }

    @Test
    void linkStyleInterpolateSetsTheCurve() {
        assertEquals(List.of("linear", "none", "linear"), curves("linkStyle 0,2 interpolate linear"));
        assertEquals(List.of("none", "step", "none"), curves("linkStyle 1 interpolate step stroke:red;"));
        assertEquals(List.of("none", "none", "none"), curves("linkStyle 1 stroke:red"));
    }

    @Test
    void defaultInterpolateReachesEdgesWithoutACurve() {
        assertEquals(List.of("linear", "stepBefore", "stepBefore", "stepBefore"),
                curves("linkStyle 0 interpolate linear\nlinkStyle default interpolate stepBefore\nD-->E"));
        assertEquals(List.of("stepAfter", "basis", "basis"),
                curves("e1@{ curve: stepAfter }\nlinkStyle default interpolate basis stroke:red"));
    }

    @Test
    void laterCurveWins() {
        assertEquals("stepAfter", curves("linkStyle 0 interpolate linear\ne1@{ curve: stepAfter }").get(0));
        assertEquals("linear", curves("e1@{ curve: stepAfter }\nlinkStyle 0 interpolate linear").get(0));
        assertEquals("step", curves("linkStyle 0 interpolate linear\nlinkStyle 0 interpolate step").get(0));
    }

    @Test
    void setsTheCurveForALongRepeatedIndexListQuickly() {
        StringBuilder source = new StringBuilder("graph TD\nA e1@-->B\ne1@{ curve: basis");
        for (int k = 0; k < 3_500; k++) {
            source.append(',').append(Integer.toString(k, 36)).append(":1");
        }
        source.append(" }\nlinkStyle 0").append(",0".repeat(12_000)).append(" interpolate linear");
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertEquals("linear",
                FlowchartParser.parse(source.toString()).edges().get(0).metadata().get("curve")));
    }

    @Test
    void keepsLinkStyleWhenEdgeIsRebuilt() {
        FlowEdge edge = FlowchartParser.parse(
                "graph TD\nA e1@--> B\nlinkStyle 0 stroke:red\nclass e1 x\ne1@{ animate: true }").edges().get(0);
        assertEquals(List.of("stroke:red", "fill:none"), edge.styles());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "linkStyle 3 stroke:red", "linkStyle 0,3 stroke:red", "linkStyle 99999999999999999999 stroke:red",
        "linkStyle 3 interpolate basis", "linkStyle -1 stroke:red", "linkStyle 0, 1 stroke:red",
        "linkStyle 0,,1 stroke:red", "linkStyle 0", "linkStyle default", "linkStyle 0 interpolate",
        "linkStyle 0 ,"})
    void rejectsBadLinkStyle(String statement) {
        ParseException e = assertThrows(ParseException.class, () -> linkStyles(statement));
        assertEquals(true, e.getMessage().startsWith("Line 3: "), e.getMessage());
    }

    @Test
    void boundsLinkStyleDeclarations() {
        String styles = "a:b,".repeat(StatementParser.MAX_LINK_STYLES + 1);
        assertThrows(LimitException.class, () -> linkStyles("linkStyle default " + styles));
    }

    @Test
    void keepsSemicolonsInsideMetadata() {
        Flowchart quoted = FlowchartParser.parse("flowchart LR\nA@{ shape: rect, label: 'x; y' } --> B");
        assertEquals("x; y", quoted.nodes().get(0).label());
        assertEquals(List.of("A>B"), ends(quoted));

        Flowchart plain = FlowchartParser.parse("flowchart LR\nA@{ shape: rect, label: x;y } --> B; B --> C");
        assertEquals("x;y", plain.nodes().get(0).label());
        assertEquals(List.of("A>B", "B>C"), ends(plain));

        Flowchart escaped = FlowchartParser.parse(
                "flowchart LR\nA@{ shape: rect, label: \"a \\\"x; y\\\" b\" } --> B");
        assertEquals(List.of("A", "B"), escaped.nodes().stream().map(FlowNode::id).toList());
        assertEquals(List.of("A>B"), ends(escaped));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '^', value = {
        "A@{ shape: rect }; B",
        "A@{ shape: rect, label: 'a}b' }; B",
        "A@{ shape: rect, label: \"a}b\" }; B",
        "A:::c@{ shape: rect }; B",
        "A[\"@{\"]; B",
        "A[a@{b}]; B",
        "A>a@{b}]; B"})
    void separatesStatementsAfterMetadataOrItsLookalike(String statements) {
        assertEquals(List.of("A", "B"), FlowchartParser.parse("flowchart LR\n" + statements).nodes().stream()
                .map(FlowNode::id).toList());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '#', value = {
        "A -- a@{ --> B; C{c}", "A -->|a@{| B; C{c}", "A == a@{ ==> B; C{c}", "A -. a@{ .-> B; C{c}"})
    void doesNotReadMetadataInEdgeText(String statements) {
        Flowchart chart = FlowchartParser.parse("flowchart LR\n" + statements);
        assertEquals("a@{", chart.edges().get(0).label());
        assertEquals(List.of("A", "B", "C"), chart.nodes().stream().map(FlowNode::id).toList());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '^', value = {
        "A -->\\nB@{ label: 'x;y' }",
        "A\\n--> B@{ label: 'x;y' }",
        "A[\"m\\nn\"] --> B@{ label: 'x;y' }",
        "A@{ label: \"m\\nn\" } --> B@{ label: 'x;y' }",
        "A --> B@{ label: 'x;y' };"})
    void keepsSemicolonsInMetadataOfJoinedLines(String statements) {
        Flowchart chart = FlowchartParser.parse("flowchart LR\n" + statements.replace("\\n", "\n"));
        assertEquals("x;y", chart.nodes().get(1).label());
        assertEquals(List.of("A>B"), ends(chart));
    }

    @Test
    void keepsSemicolonsInEdgeAndSubgraphMetadata() {
        Flowchart edge = FlowchartParser.parse("flowchart LR\nA e1@--> B; e1@{ curve: 'a;b' }; C");
        assertEquals("a;b", edge.edges().get(0).metadata().get("curve"));
        assertEquals(3, edge.nodes().size());
        Flowchart sub = FlowchartParser.parse("flowchart LR\nsubgraph s\nA\nend\ns@{ view: 'a;b' }; B");
        assertEquals("a;b", sub.subgraphs().get(0).metadata().get("view"));
        assertEquals(2, sub.nodes().size());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '#', quoteCharacter = '^', value = {
        "A@{ label: Dates: '90s }; B # Dates: '90s # 2",
        "A@{ label: Note: 'tis the season }; B --> C # Note: 'tis the season # 3",
        "A@{ label: a:'b }; B %% c # a:'b # 2",
        "A@{ label: 'a''}; b' }; B # a'}; b # 2"})
    void opensQuotesInMetadataOnlyWhereAValueStarts(String statements, String label, int nodes) {
        Flowchart chart = FlowchartParser.parse("flowchart LR\n" + statements);
        assertEquals(label, chart.nodes().get(0).label());
        assertEquals(nodes, chart.nodes().size());
    }

    @Test
    void opensQuotesInEdgeMetadataOnlyWhereAValueStarts() {
        Flowchart chart = FlowchartParser.parse("flowchart LR\nA e1@--> B; e1@{ curve: x:'y }; C");
        assertEquals("x:'y", chart.edges().get(0).metadata().get("curve"));
        assertEquals(3, chart.nodes().size());
    }

    private static List<String> ends(Flowchart chart) {
        return chart.edges().stream().map(e -> e.from() + ">" + e.to()).toList();
    }

}
