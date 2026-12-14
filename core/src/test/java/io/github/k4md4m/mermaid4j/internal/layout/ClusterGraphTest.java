// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ClusterGraphTest {

    private static Map<String, Integer> rank(String source) {
        return ClusterGraph.rank(FlowchartParser.parse(source));
    }

    @Test
    void ranksClustersInDeclaredChain() {
        Map<String, Integer> ranks = rank("""
                flowchart LR
                  subgraph Client
                    UI[Web app]
                    Cache[(Local cache)]
                  end
                  subgraph Services
                    API[API gateway]
                    Auth[Auth service]
                    Orders[Order service]
                  end
                  subgraph Storage
                    DB[(Orders DB)]
                  end
                  UI --> API
                  UI --> Cache
                  API --> Auth
                  API --> Orders
                  Orders --> DB
                  Auth -. token .-> UI
                """);
        assertEquals(Map.of("Client", 0, "Services", 1, "Storage", 2), ranks);
    }

    @Test
    void ignoresBackEdgeBetweenClusters() {
        Map<String, Integer> ranks = rank("""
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
        assertEquals(Map.of("three", 0, "one", 1, "two", 2), ranks);
    }

    @Test
    void keepsUnconnectedClusterInFirstRank() {
        Map<String, Integer> ranks = rank("""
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
        assertEquals(Map.of("three", 0, "one", 1, "two", 0), ranks);
    }
}
