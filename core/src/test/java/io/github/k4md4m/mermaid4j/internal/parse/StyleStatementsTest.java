// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.k4md4m.mermaid4j.internal.model.ClassDef;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.List;
import org.junit.jupiter.api.Test;

class StyleStatementsTest {

    private static Flowchart parse(String body) {
        return FlowchartParser.parse("flowchart TD\n" + body);
    }

    @Test
    void parsesClassDefWithSeveralStyles() {
        Flowchart chart = parse("classDef big fill:#f9f,stroke:#333,stroke-width:4px\nA");
        ClassDef def = chart.classDefs().get("big");
        assertEquals(List.of("fill:#f9f", "stroke:#333", "stroke-width:4px"), def.styles());
        assertEquals(List.of(), def.textStyles());
    }

    @Test
    void classDefDerivesTextStyles() {
        ClassDef def = parse("classDef c fill:#fff,color:#000\nA").classDefs().get("c");
        assertEquals(List.of("color:#000"), def.textStyles());
    }

    @Test
    void classDefAcceptsSeveralNamesAndEscapedCommas() {
        Flowchart chart = parse("classDef a,b stroke-dasharray:5\\,5,fill:red");
        assertEquals(List.of("stroke-dasharray:5,5", "fill:red"), chart.classDefs().get("b").styles());
        assertEquals(chart.classDefs().get("a").styles(), chart.classDefs().get("b").styles());
    }

    @Test
    void repeatedClassDefAppends() {
        Flowchart chart = parse("classDef a fill:red\nclassDef a stroke:blue");
        assertEquals(List.of("fill:red", "stroke:blue"), chart.classDefs().get("a").styles());
    }

    @Test
    void stylesSubgraphBeforeAndAfterItsDeclaration() {
        Flowchart chart = parse("style s fill:#f00\nsubgraph s\nA\nend\nstyle s stroke:#0f0,color:#00f");
        assertEquals(List.of("fill:#f00", "stroke:#0f0", "color:#00f"), chart.subgraphs().get(0).styles());
        assertEquals(List.of("A"), chart.nodes().stream().map(FlowNode::id).toList());
    }

    @Test
    void stylesOnlyTheNamedNestedSubgraphEvenWhenReopened() {
        Flowchart chart = parse("subgraph o\nsubgraph i\nA\nend\nend\nstyle i fill:red\nsubgraph i\nB\nend");
        for (FlowSubgraph sub : chart.subgraphs()) {
            assertEquals("i".equals(sub.id()) ? List.of("fill:red") : List.of(), sub.styles());
        }
    }

    @Test
    void classStatementAppliesToListedNodes() {
        Flowchart chart = parse("A-->B\nB-->C\nclass A,C hot\nclass B cold");
        assertEquals(List.of("hot"), chart.nodes().get(0).classes());
        assertEquals(List.of("cold"), chart.nodes().get(1).classes());
        assertEquals(List.of("hot"), chart.nodes().get(2).classes());
    }

    @Test
    void classStatementIgnoresUnknownNodes() {
        assertEquals(List.of(new FlowNode("A")), parse("A\nclass Z hot").nodes());
    }

    @Test
    void tripleColonAppliesClassToShapedNode() {
        Flowchart chart = parse("A[Start]:::go --> B:::stop & C");
        assertEquals(new FlowNode("A", NodeShape.RECT, "Start", List.of("go"), List.of()),
                chart.nodes().get(0));
        assertEquals(List.of("stop"), chart.nodes().get(1).classes());
        assertEquals(List.of(), chart.nodes().get(2).classes());
        assertEquals(2, chart.edges().size());
    }

    @Test
    void styleStatementAddsInlineStylesAndKeepsThemOnRedeclaration() {
        Flowchart chart = parse("A\nstyle A fill:#f9f,stroke:#333\nA[Text]");
        FlowNode node = chart.nodes().get(0);
        assertEquals("Text", node.label());
        assertEquals(List.of("fill:#f9f", "stroke:#333"), node.styles());
    }

    @Test
    void styleStatementCreatesUnknownNode() {
        assertEquals(List.of("fill:red"), parse("style X fill:red").nodes().get(0).styles());
    }

    @Test
    void nodeNamesStartingWithKeywordsAreStillNodes() {
        assertEquals(List.of("classy", "styled"),
                parse("classy --> styled").nodes().stream().map(FlowNode::id).toList());
    }

    @Test
    void malformedStatementsAreRejected() {
        assertThrows(ParseException.class, () -> parse("classDef a"));
        assertThrows(ParseException.class, () -> parse("A\nclass A"));
        assertThrows(ParseException.class, () -> parse("style A"));
        assertThrows(ParseException.class, () -> parse("A:::"));
    }
}
