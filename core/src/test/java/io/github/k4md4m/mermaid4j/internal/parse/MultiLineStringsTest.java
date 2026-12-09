// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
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
}
