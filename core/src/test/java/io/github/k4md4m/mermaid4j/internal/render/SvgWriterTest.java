// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SvgWriterTest {

    @Test
    void escapesTextAndAttributes() {
        String xml = new SvgWriter()
                .start("a", "title", "x\"y'<&>")
                .text("1 < 2 & 3 > 'q' \"r\"")
                .end()
                .finish();
        assertEquals(
                "<a title=\"x&quot;y&apos;&lt;&amp;&gt;\">1 &lt; 2 &amp; 3 &gt; &apos;q&apos; &quot;r&quot;</a>", xml);
    }

    @Test
    void rejectsUnclosedElements() {
        SvgWriter w = new SvgWriter().start("g");
        assertThrows(IllegalStateException.class, w::finish);
    }
}
