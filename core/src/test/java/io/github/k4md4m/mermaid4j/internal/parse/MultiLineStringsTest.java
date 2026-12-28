// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.model.Stroke;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class MultiLineStringsTest {

    private static Flowchart parse(String body) {
        return FlowchartParser.parse("flowchart LR\n" + body);
    }

    @Test
    void joinsStringAcrossLines() {
        Flowchart chart = parse("A[\"one; %% two\n  three\"] --> B\nC");
        FlowNode a = chart.nodes().get(0);
        assertEquals("one; %% two\n  three", a.label());
        assertEquals(LabelType.STRING, a.labelType());
        assertEquals(3, chart.nodes().size());
        assertEquals(1, chart.edges().size());
    }

    @Test
    void parsesMarkdownNodeLabel() {
        FlowNode a = parse("A[\"`The **cat**\nin the hat`\"]").nodes().get(0);
        assertEquals("The **cat**\nin the hat", a.label());
        assertEquals(LabelType.MARKDOWN, a.labelType());
        assertEquals(LabelType.TEXT, parse("B[plain]").nodes().get(0).labelType());
    }

    @Test
    void parsesMarkdownEdgeLabel() {
        Flowchart chart = parse("A -- \"`Bold **x**`\" --> B\nA -->|\"`md`\"| C\nA -->|\"s\"| D");
        assertEquals("Bold **x**", chart.edges().get(0).label());
        assertEquals(LabelType.MARKDOWN, chart.edges().get(0).labelType());
        assertEquals(LabelType.MARKDOWN, chart.edges().get(1).labelType());
        assertEquals(LabelType.STRING, chart.edges().get(2).labelType());
    }

    @Test
    void parsesMarkdownSubgraphTitle() {
        Flowchart chart = parse("subgraph \"`**Two**`\"\n  a\nend\nsubgraph \"One\"\n  b\nend");
        assertEquals("**Two**", chart.subgraphs().get(0).id());
        assertEquals("**Two**", chart.subgraphs().get(0).title());
        assertEquals(LabelType.MARKDOWN, chart.subgraphs().get(0).titleType());
        assertEquals(LabelType.STRING, chart.subgraphs().get(1).titleType());
    }

    @Test
    void rejectsUnterminatedMultiLineString() {
        ParseException e = assertThrows(ParseException.class,
                () -> parse("A\nB[\"open\nstill open\nC"));
        assertTrue(e.getMessage().startsWith("Line 3:"), e.getMessage());
    }

    @Test
    void readsUnquotedNodeLabelOverLines() {
        String[][] shapes = {{"[", "]"}, {"(", ")"}, {"{", "}"}, {"((", "))"}, {"([", "])"}, {"[[", "]]"},
            {"[(", ")]"}, {"{{", "}}"}, {"[/", "/]"}, {"(((", ")))"}};
        for (String[] shape : shapes) {
            Flowchart chart = parse("A" + shape[0] + "a\nb" + shape[1] + " --> B");
            assertEquals("a\nb", chart.nodes().get(0).label(), shape[0]);
            assertEquals(1, chart.edges().size());
        }
        assertEquals("text", parse("A(\n  text\n)").nodes().get(0).label());
        assertEquals("a\nend\nb", parse("A[a\nend\nb]").nodes().get(0).label());
        assertEquals("a\nb", parse("A[a\n  %% c\nb]").nodes().get(0).label());
        assertEquals("a\n\nb", parse("A[a\n\nb]").nodes().get(0).label());
        assertEquals("a\nb", parse("subgraph s [a\nb]\nA\nend").subgraphs().get(0).title());
        assertEquals("a\nb", parse("subgraph \"s\" [a\nb]\nA\nend").subgraphs().get(0).title());
        assertEquals("a\nb", parse("X@{ shape: rect } --> A[a\nb]").nodes().get(1).label());
    }

    @Test
    void readsUnquotedPipeLabelOverLines() {
        Flowchart chart = parse("A{is it\nok?} -->|yes\n(sure| B");
        assertEquals("is it\nok?", chart.nodes().get(0).label());
        assertEquals("yes\n(sure", chart.edges().get(0).label());
        assertEquals("a\nb", parse("A -->\n|a\nb| B").edges().get(0).label());
    }

    @Test
    void joinsLabelLinesTogetherWithOperatorLines() {
        Flowchart chart = parse("A[a\nb]\n--> B[c\nd] -->\nC(e\nf)\n--> D");
        assertEquals(3, chart.edges().size());
        assertEquals("e\nf", chart.nodes().get(2).label());
    }

    @Test
    void rendersUnquotedLineBreakLikeQuotedOne() {
        String[] templates = {"A[%s]", "A{%s}", "A -->|%s| B", "subgraph s [%s]\nA\nend"};
        for (String template : templates) {
            assertEquals(Mermaid.render("flowchart LR\n" + template.formatted("\"Hello\n  world\"")),
                    Mermaid.render("flowchart LR\n" + template.formatted("Hello\n  world")), template);
        }
    }

    @Test
    void doesNotJoinAfterOpenersThatStartNoLabel() {
        String[] lines = {"A -- smile :( --> B", "A == [x ==> B", "A -. {x .-> B", "A -->|:(| B",
            "A[\"(\"] --> B", "subgraph Phase (1\nend", "A@{ label: a[ }", "A@{ label: 'a}[' }",
            "A --> B %% see A[", "A>x] --> B", "A>a|b]", "A>yes | no]", "A --> B>x|y] --> C",
            "v1.-- a[ --> B"};
        for (String line : lines) {
            Flowchart chart = parse(line + "\nZ");
            assertTrue(chart.nodes().stream().anyMatch(n -> n.id().equals("Z")), line);
        }
        for (String line : new String[] {"style A fill:url(", "classDef c fill:(", "class A c(",
            "A; linkStyle default stroke:("}) {
            assertTrue(parse("A --> B\n" + line + "\nZ").nodes().stream().anyMatch(n -> n.id().equals("Z")),
                    line);
        }
    }

    @Test
    void readsFlagLabelsAsOpaque() {
        assertEquals("x|y", parse("A>a|b]\nC[x|y]").nodes().get(1).label());
        assertEquals(3, parse("A --> B>x|y] --> C\nD[d]").nodes().stream()
                .filter(n -> !n.id().equals("D")).count());
        assertEquals("c\nd", parse("A>x--y] & B[c\nd]").nodes().get(1).label());
    }

    @Test
    void reportsStartLineOfUnclosedLabel() {
        for (String open : new String[] {"B[x", "B(x", "B{x", "B -->|x", "subgraph s [x"}) {
            assertLine(3, "A\n" + open + "\nC\nD");
        }
        assertLine(2, "A; B[x\n\nC");
    }

    @Test
    void reportsLineOfErrorsAfterJoinedLabels() {
        assertLine(2, "A[a\nb] ???");
        assertLine(4, "A[a\n\nb]; C ???");
        assertLine(3, "A[a\nb]; C ???");
        assertLine(3, "A[\"a\nb\"]; C ???");
        assertLine(4, "A[a\nb];\nC ???");
        assertLine(4, "A[a\nb]; C[c\nd]; E ???");
        assertLine(5, "A[a\n%% c\nb]\nC ???");
    }

    @Test
    void readsManyLinesAfterUnclosedBracketQuickly() {
        String source = "flowchart LR\nA[" + "\nx -->".repeat(50_000);
        ParseLimits limits = new ParseLimits(source.length(), 10, 10, 10);
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertThrows(ParseException.class, () -> FlowchartParser.parse(source, limits));
        });
    }

    @Test
    void readsInlineEdgeTextOverLines() {
        String[][] operators = {{"--", "-->"}, {"==", "==>"}, {"-.", ".->"}};
        Stroke[] strokes = {Stroke.NORMAL, Stroke.THICK, Stroke.DOTTED};
        for (int k = 0; k < operators.length; k++) {
            String source = "A " + operators[k][0] + " first\n%% c\nsecond " + operators[k][1] + " B\nC";
            Flowchart chart = parse(source);
            FlowEdge edge = chart.edges().get(0);
            assertEquals("first\nsecond", edge.label(), source);
            assertEquals(strokes[k], edge.stroke(), source);
            assertEquals(ArrowHead.POINT, edge.endHead(), source);
            assertEquals("A", edge.from());
            assertEquals("B", edge.to());
            assertEquals(3, chart.nodes().size(), source);
        }
        assertEquals("text", parse("A --\ntext\n--> B").edges().get(0).label());
        assertEquals("a\nb", parse("A\n-- a\nb --> B").edges().get(0).label());
    }

    @Test
    void readsFlagLabelOverLines() {
        Flowchart chart = parse("A>first\n%% c\nsecond] --> B");
        assertEquals("first\nsecond", chart.nodes().get(0).label());
        assertEquals(NodeShape.ASYMMETRIC, chart.nodes().get(0).shape());
        assertEquals(1, chart.edges().size());
    }

    @Test
    void reportsStartLineOfUnclosedEdgeText() {
        for (String open : new String[] {"B -- x", "B == x", "B -. x", "B --", "B>x"}) {
            assertLine(3, "A\n" + open + "\nC\nD");
        }
    }

    @Test
    void readsManyLinesAfterUnclosedEdgeTextQuickly() {
        String source = "flowchart LR\nA -- x" + "\ny ==>".repeat(50_000);
        ParseLimits limits = new ParseLimits(source.length(), 10, 10, 10);
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertThrows(ParseException.class, () -> FlowchartParser.parse(source, limits));
        });
    }

    private static void assertLine(int line, String body) {
        ParseException e = assertThrows(ParseException.class, () -> parse(body));
        assertTrue(e.getMessage().startsWith("Line " + line + ":"), e.getMessage());
    }
}
