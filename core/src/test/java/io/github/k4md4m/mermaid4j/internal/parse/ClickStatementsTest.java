// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.NodeLink;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ClickStatementsTest {

    private static FlowNode node(String body, String id) {
        return FlowchartParser.parse("flowchart TD\n" + body).nodes().stream()
                .filter(n -> n.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void parsesBareUrlWithTooltip() {
        FlowNode n = node("A\nclick A \"https://x.org\" \"tip\"", "A");
        assertEquals(Optional.of("https://x.org"), n.link().orElseThrow().url());
        assertEquals(Optional.of("tip"), n.tooltip());
        assertEquals(Optional.empty(), n.link().orElseThrow().target());
    }

    @Test
    void parsesHrefWithTooltipAndTarget() {
        NodeLink l = node("A\nclick A href \"https://x.org\" \"tip\" _blank", "A").link().orElseThrow();
        assertEquals(Optional.of("https://x.org"), l.url());
        assertEquals(Optional.of("_blank"), l.target());
    }

    @Test
    void parsesUrlWithTargetOnly() {
        FlowNode n = node("A\nclick A \"https://x.org\" _self", "A");
        assertEquals(Optional.of("_self"), n.link().orElseThrow().target());
        assertEquals(Optional.empty(), n.tooltip());
    }

    @Test
    void parsesCallbackForms() {
        assertEquals(Optional.of("cb"), node("A\nclick A cb \"t\"", "A").link().orElseThrow().callback());
        assertEquals(Optional.of("t"), node("A\nclick A cb \"t\"", "A").tooltip());
        NodeLink l = node("A\nclick A call cb(1, \"x\") \"t\"", "A").link().orElseThrow();
        assertEquals(Optional.of("cb"), l.callback());
        assertEquals(List.of("1", "x"), l.callbackArgs());
        assertEquals(List.of(), node("A\nclick A call cb()", "A").link().orElseThrow().callbackArgs());
    }

    @Test
    void appliesToSeveralNodesAndIgnoresUnknown() {
        String body = "A\nB\nclick A,B,Z href \"https://x.org\"";
        assertTrue(node(body, "B").link().isPresent());
        assertEquals(2, FlowchartParser.parse("flowchart TD\n" + body).nodes().size());
    }

    @Test
    void clickSurvivesLaterRedeclarationAndStyle() {
        FlowNode n = node("A\nclick A \"https://x.org\"\nA[Text]\nstyle A fill:red\nclass A c", "A");
        assertTrue(n.link().isPresent());
        assertEquals("Text", n.label());
    }

    @Test
    void rejectsMalformedClick() {
        assertThrows(ParseException.class, () -> node("A\nclick A href https://x.org", "A"));
        assertThrows(ParseException.class, () -> node("A\nclick A \"u\" _nowhere", "A"));
        assertThrows(ParseException.class, () -> node("A\nclick A \"u", "A"));
    }

    @Test
    void nodeNamedClickPrefixIsNotAStatement() {
        assertEquals("clicker", node("clicker --> B", "clicker").id());
    }
}
