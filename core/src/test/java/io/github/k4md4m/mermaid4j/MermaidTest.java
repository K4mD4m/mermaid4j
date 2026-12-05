// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MermaidTest {

    @Test
    void rejectsNullDefinition() {
        assertThrows(NullPointerException.class, () -> Mermaid.render(null));
    }

    @Test
    void renderingIsNotImplementedYet() {
        assertThrows(UnsupportedOperationException.class, () -> Mermaid.render("flowchart LR\n  A --> B"));
    }
}
