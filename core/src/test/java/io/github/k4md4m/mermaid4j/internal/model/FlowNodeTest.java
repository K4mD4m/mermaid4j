// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class FlowNodeTest {

    @Test
    void rejectsEmptyId() {
        assertThrows(IllegalArgumentException.class, () -> new FlowNode(""));
    }

    @Test
    void rejectsNullId() {
        assertThrows(NullPointerException.class, () -> new FlowNode(null));
    }
}
