// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
    void rejectsUnknownDirection() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("flowchart XY"));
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
        assertEquals(List.of(new FlowNode("A"), new FlowNode("B")), chart.nodes());
    }

    @Test
    void parsesPlainNodesInDeclarationOrderWithoutDuplicates() {
        Flowchart chart = FlowchartParser.parse("flowchart LR\n  A\n  B; C\n  A\r\n  node_1");
        assertEquals(
                List.of(new FlowNode("A"), new FlowNode("B"), new FlowNode("C"), new FlowNode("node_1")),
                chart.nodes());
    }

    @Test
    void acceptsNodesOnHeaderLine() {
        assertEquals(List.of(new FlowNode("A"), new FlowNode("B")), FlowchartParser.parse("graph TD; A; B").nodes());
    }

    @Test
    void rejectsUnsupportedStatements() {
        assertThrows(ParseException.class, () -> FlowchartParser.parse("graph TD\n  A[Label]"));
    }

    @Test
    void enforcesInputLimit() {
        String big = "graph TD\n" + "A".repeat(FlowchartParser.MAX_INPUT_LENGTH);
        assertThrows(ParseException.class, () -> FlowchartParser.parse(big));
    }

    @Test
    void enforcesNodeLimit() {
        StringBuilder sb = new StringBuilder("graph TD\n");
        for (int i = 0; i <= FlowchartParser.MAX_NODES; i++) {
            sb.append('n').append(i).append('\n');
        }
        assertThrows(ParseException.class, () -> FlowchartParser.parse(sb.toString()));
    }

    @Test
    void modelIsImmutable() {
        Flowchart chart = FlowchartParser.parse("graph TD\n A");
        assertThrows(UnsupportedOperationException.class, () -> chart.nodes().add(new FlowNode("B")));
    }
}
