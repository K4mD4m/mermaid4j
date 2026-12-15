// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SubgraphBoundariesTest {

    private static Map<String, Boolean> classify(String source) {
        return SubgraphBoundaries.crossed(FlowchartParser.parse(source));
    }

    @Test
    void classifiesDocs099() {
        Map<String, Boolean> result = classify("""
                flowchart TB
                    c1-->a2
                    subgraph one
                    a1-->a2
                    end
                    subgraph two
                    b1-->b2
                    end
                    subgraph three
                    c1-->c2
                    end
                """);
        assertEquals(Map.of("one", true, "two", false, "three", true), result);
    }

    @Test
    void classifiesDocs100() {
        Map<String, Boolean> result = classify("""
                flowchart TB
                    c1-->a2
                    subgraph ide1 [one]
                    a1-->a2
                    end
                """);
        assertEquals(Map.of("ide1", true), result);
    }

    @Test
    void ignoresEdgesEndingAtTheSubgraphItselfDocs101() {
        Map<String, Boolean> result = classify("""
                flowchart TB
                    c1-->a2
                    subgraph one
                    a1-->a2
                    end
                    subgraph two
                    b1-->b2
                    end
                    subgraph three
                    c1-->c2
                    end
                    one --> two
                    three --> two
                    two --> c2
                """);
        assertEquals(Map.of("one", true, "two", false, "three", true), result);
    }

    @Test
    void classifiesNestedSubgraphsDocs102() {
        Map<String, Boolean> result = classify("""
                flowchart LR
                  subgraph TOP
                    direction TB
                    subgraph B1
                        direction RL
                        i1 -->f1
                    end
                    subgraph B2
                        direction BT
                        i2 -->f2
                    end
                  end
                  A --> TOP --> B
                  B1 --> B2
                """);
        assertEquals(Map.of("TOP", false, "B1", false, "B2", false), result);
    }

    @Test
    void classifiesQuotedTitlesDocs105() {
        Map<String, Boolean> result = classify("""
                ---
                config:
                  htmlLabels: false
                ---
                flowchart LR
                subgraph "One"
                  a("`The **cat**
                  in the hat`") -- "edge label" --> b{{"`The **dog** in the hog`"}}
                end
                subgraph "`**Two**`"
                  c("`The **cat**
                  in the hat`") -- "`Bold **edge label**`" --> d("The dog in the hog")
                end
                """);
        assertEquals(2, result.size());
        assertEquals(false, result.values().stream().anyMatch(b -> b));
    }
}
