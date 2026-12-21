// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SubgraphFeedbackEdgesTest {

    private static List<String> flagged(String source) {
        Flowchart chart = FlowchartParser.parse(source);
        boolean[] flags = SubgraphFeedbackEdges.find(chart);
        assertEquals(chart.edges().size(), flags.length);
        List<String> result = new ArrayList<>();
        for (int i = 0; i < flags.length; i++) {
            if (flags[i]) {
                result.add(chart.edges().get(i).from() + ">" + chart.edges().get(i).to());
            }
        }
        return result;
    }

    private static List<String> corpus(String name) throws IOException {
        Path file = Path.of("..", "corpus", "flowchart", name + ".mmd");
        return flagged(Files.readString(file));
    }

    @Test
    void docs101FlagsOnlyTwoToC2() throws IOException {
        assertEquals(List.of("two>c2"), corpus("docs-101"));
    }

    @Test
    void docs007FlagsOnlyAuthToUi() throws IOException {
        assertEquals(List.of("Auth>UI"), corpus("docs-007"));
    }

    @Test
    void docs099AndDocs100FlagNothing() throws IOException {
        assertEquals(List.of(), corpus("docs-099"));
        assertEquals(List.of(), corpus("docs-100"));
    }

    @Test
    void plainCycleIsLeftAlone() {
        assertEquals(List.of(), flagged("flowchart TB\n A-->B\n B-->A\n"));
    }

    @Test
    void reentryIntoSubgraphIsFlagged() {
        assertEquals(List.of("X>C"), flagged("""
                flowchart TB
                    S-->A
                    subgraph G
                    A-->B
                    C
                    end
                    B-->X
                    X-->C
                """));
    }

    @Test
    void cycleInsideOneSubgraphIsLeftAlone() {
        assertEquals(List.of(), flagged("flowchart TB\n subgraph G\n A-->B\n B-->A\n end\n"));
    }

    @Test
    void edgeBetweenSubgraphAndItsMemberIsIgnored() {
        assertEquals(List.of(), flagged("flowchart TB\n subgraph G\n A\n end\n G-->A\n A-->G\n"));
    }
}
