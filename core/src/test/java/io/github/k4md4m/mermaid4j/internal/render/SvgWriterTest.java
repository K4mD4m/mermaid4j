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
    void dropsCharactersXmlCannotRepresent() {
        assertEquals("ab\t\n\r", SvgWriter.escape("a\u0000\u0001b\t\n\r\u001f\uFFFE\uFFFF"));
        assertEquals("xy", SvgWriter.escape("x\uD800y\uDC00"));
    }

    @Test
    void keepsSurrogatePairs() {
        assertEquals("a\uD83D\uDE00b", SvgWriter.escape("a\uD83D\uDE00b"));
    }

    @Test
    void formatsNumbersWithoutExponent() {
        assertEquals("12", SvgWriter.num(12.0));
        assertEquals("0.5", SvgWriter.num(0.5));
        assertEquals("0", SvgWriter.num(-0.0001));
        assertEquals("0", SvgWriter.num(0.00001));
        assertEquals("123456789", SvgWriter.num(123456789));
    }

    @Test
    void rejectsUnclosedElements() {
        SvgWriter w = new SvgWriter().start("g");
        assertThrows(IllegalStateException.class, w::finish);
    }
}
