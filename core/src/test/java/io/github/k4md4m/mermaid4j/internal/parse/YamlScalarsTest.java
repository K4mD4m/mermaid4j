// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class YamlScalarsTest {

    private static String doubleQuoted(String inner) {
        return YamlScalars.decode(inner, '"');
    }

    @Test
    void decodesEverySimpleEscape() {
        Map<String, String> escapes = Map.ofEntries(
                Map.entry("\\0", "\0"),
                Map.entry("\\a", "\u0007"),
                Map.entry("\\b", "\b"),
                Map.entry("\\t", "\t"),
                Map.entry("\\\t", "\t"),
                Map.entry("\\n", "\n"),
                Map.entry("\\v", "\u000B"),
                Map.entry("\\f", "\f"),
                Map.entry("\\r", "\r"),
                Map.entry("\\e", "\u001B"),
                Map.entry("\\ ", " "),
                Map.entry("\\\"", "\""),
                Map.entry("\\/", "/"),
                Map.entry("\\\\", "\\"),
                Map.entry("\\N", "\u0085"),
                Map.entry("\\_", "\u00A0"),
                Map.entry("\\L", "\u2028"),
                Map.entry("\\P", "\u2029"));
        escapes.forEach((source, decoded) ->
                assertEquals("x" + decoded + "y", doubleQuoted("x" + source + "y"), source));
    }

    @Test
    void decodesHexEscapes() {
        assertEquals("A", doubleQuoted("\\x41"));
        assertEquals("\u00e9", doubleQuoted("\\u00e9"));
        assertEquals("\uD83D\uDE00", doubleQuoted("\\U0001F600"));
        assertEquals("\uD83D\uDE00", doubleQuoted("\\uD83D\\uDE00"));
    }

    @Test
    void keepsUnknownAndIncompleteEscapes() {
        // \uff14 is a fullwidth digit four, which Character.digit alone would accept.
        for (String source : List.of("a\\qb", "\\x4", "\\u00e", "\\U0001F60", "\\u00g9",
                "\\x\uff141", "\\U00110000", "a\\")) {
            assertEquals(source, doubleQuoted(source), source);
        }
    }

    @Test
    void onlyFoldsDoubledQuotesInSingleQuotedScalars() {
        assertEquals("it's a\\nb \\", YamlScalars.decode("it''s a\\nb \\", '\''));
    }
}
