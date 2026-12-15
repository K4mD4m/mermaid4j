// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Keeps the usage example of the README compiling and working. */
class ReadmeExampleTest {

    @Test
    void readmeExampleRendersSvg() {
        String svg = Mermaid.render("""
            flowchart LR
              Client[Client] --> API{API}
              API -->|read| DB[(Database)]
              API -->|log| Log[Log]
            """);
        assertTrue(svg.startsWith("<svg"));
    }
}
