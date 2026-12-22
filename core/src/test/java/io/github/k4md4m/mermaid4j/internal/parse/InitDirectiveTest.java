// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InitDirectiveTest {

    private static InitDirective.Settings settings(String source) {
        return InitDirective.read(source).settings();
    }

    @Test
    void readsLookLayoutAndThemeWithSingleQuotes() {
        InitDirective.Settings s = settings("%%{init: {'look':'classic', 'layout':'dagre', 'theme':'default'}}%%");

        assertEquals(new InitDirective.Settings("classic", "dagre", "default", null, null), s);
    }

    @Test
    void readsHtmlLabelsWithDoubleQuotes() {
        assertEquals(Boolean.FALSE, settings("%%{initialize: {\"htmlLabels\": false}}%%").htmlLabels());
        assertEquals(Boolean.FALSE,
                settings("%%{init: {\"flowchart\": {\"htmlLabels\": false}}}%%").flowchartHtmlLabels());
    }

    @Test
    void movesNestedConfigToFlowchart() {
        InitDirective.Settings s = settings(
                "%%{init: {'flowchart': {'htmlLabels': true}, 'config': {'htmlLabels': false}}}%%");

        assertEquals(Boolean.FALSE, s.flowchartHtmlLabels());
    }

    @Test
    void ignoresOtherKeys() {
        InitDirective.Settings s = settings(
                "%%{init: {'themeVariables': {'a': [1, -2.5e3, null]}, 'logLevel': 1, 'theme': 'dark'}}%%");

        assertEquals("dark", s.theme());
    }

    @Test
    void readsMultiLineDirectiveAndKeepsLineCount() {
        InitDirective.Result r = InitDirective.read("%%{\n  init: {\n    'theme': 'dark'\n  }\n}%%\ngraph TD");

        assertEquals("dark", r.settings().theme());
        assertEquals("\n\n\n\n\ngraph TD", r.text());
    }

    @Test
    void laterDirectiveWins() {
        InitDirective.Settings s = settings(
                "%%{init: {'theme':'dark', 'look':'neo'}}%%\n%%{init: {'theme':'forest'}}%%");

        assertEquals("forest", s.theme());
        assertEquals("neo", s.look());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "%%{init: {'theme': }}%%", "%%{init: {theme: 'dark'}}%%", "%%{init: {'theme':'dark',}}%%",
        "%%{init: {'theme':'dark'} x}%%", "%%{init: 'dark'}%%", "%%{init: {'a':'\\q'}}%%",
        "%%{init: {'a':'\\uzzzz'}}%%", "%%{init}%%", "%%{wrap}%%", "%%{init: {'theme':'dark'}",
    })
    void setsNothingForMalformedOrOtherDirectives(String source) {
        assertEquals(InitDirective.Settings.NONE, settings(source));
    }

    @Test
    void ignoresDirectiveNestedTooDeeply() {
        int depth = InitDirective.MAX_DEPTH;
        String deep = "%%{init: {'theme':'dark', 'a':" + "[".repeat(depth) + "]".repeat(depth) + "}}%%";

        assertEquals(InitDirective.Settings.NONE, settings(deep));
    }

    @Test
    void leavesUnclosedMarkerBeforeADirectiveAlone() {
        InitDirective.Result r = InitDirective.read("%%{ note\n%%{init: {'theme':'dark'}}%%");

        assertEquals("%%{ note\n", r.text());
        assertEquals("dark", r.settings().theme());
    }
}
