// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.MermaidSyntaxException;
import org.junit.jupiter.api.Test;

class ParseExceptionTest {

    @Test
    void keepsShortMessages() {
        String longest = "a".repeat(300);

        assertEquals("Line 1: unknown direction 'XY'",
                new ParseException("Line 1: unknown direction 'XY'").getMessage());
        assertEquals(longest, new ParseException(longest).getMessage());
    }

    @Test
    void cutsLongMessages() {
        String source = "flowchart LR\nA" + "<".repeat(48_000);

        MermaidSyntaxException e =
                assertThrows(MermaidSyntaxException.class, () -> Mermaid.render(source));

        assertTrue(e.getMessage().length() <= 303, () -> "length " + e.getMessage().length());
        assertTrue(e.getMessage().startsWith("Line 2:"), e.getMessage());
        assertTrue(e.getMessage().endsWith("..."), e.getMessage());
    }

    @Test
    void replacesControlCharacters() {
        String source = "flowchart LR\nA[x\n\ty]] zz";

        MermaidSyntaxException e =
                assertThrows(MermaidSyntaxException.class, () -> Mermaid.render(source));

        assertTrue(e.getMessage().startsWith("Line 2:"), e.getMessage());
        assertTrue(e.getMessage().contains("A[x  y]] zz"), e.getMessage());
        assertTrue(e.getMessage().chars().noneMatch(Character::isISOControl), e.getMessage());
        assertEquals("a b c d e",
                new ParseException("a\rb\u0085c\u2028d\u2029e").getMessage());
    }

    @Test
    void doesNotSplitSurrogatePairs() {
        String pair = "\uD83D\uDE00";

        assertEquals("a".repeat(299) + "...",
                new ParseException("a".repeat(299) + pair + "tail").getMessage());
        assertEquals("a".repeat(298) + pair + "...",
                new ParseException("a".repeat(298) + pair + "tail").getMessage());
    }
}
