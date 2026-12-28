// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

class FlowchartThemeTest {

    @Test
    void unknownNameGivesTheStandardColours() {
        FlowchartTheme standard = FlowchartTheme.of("redux-color");
        assertSame(standard, FlowchartTheme.of("no-such-theme"));
        assertSame(standard, FlowchartTheme.of("Dark"));
        assertFalse(standard.defaultStyle());
        assertEquals("#ffffff", standard.nodeFill().css());
        assertEquals("#28253D", standard.nodeBorder().css());
    }
}
