// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
    void readsSectionLookLayoutAndTheme() {
        for (String object : new String[] {"flowchart", "config"}) {
            InitDirective.Settings s = settings(
                    "%%{init: {'" + object + "': {'look': 'classic', 'layout': 'dagre', 'theme': 'dark'}}}%%");

            assertEquals("classic", s.sectionLook(), object);
            assertEquals("dagre", s.sectionLayout(), object);
            assertEquals("dark", s.sectionTheme(), object);
            assertEquals("dark", s.toConfig().theme(), object);
        }
    }

    @Test
    void ignoresOtherKeys() {
        InitDirective.Settings s = settings(
                "%%{init: {'themeVariables': {'a': [1, -2.5e3, null]}, 'logLevel': 1, 'theme': 'dark'}}%%");

        assertEquals("dark", s.theme());
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
        "100, 100", "100.0, 100", "0, 0", "-1, null", "-0.5, null", "1.5, null", "1e999, null",
        "-Infinity, null", "1000000000000, 10000", "1e300, 10000", "'\"100\"', null", "true, null", "1x, null"})
    void readsSpacingsFromFlowchartAndConfig(String value, Integer expected) {
        for (String object : new String[] {"flowchart", "config"}) {
            InitDirective.Settings s = settings("%%{init: {\"theme\": \"dark\", \"" + object
                    + "\": {\"nodeSpacing\": " + value + ", \"rankSpacing\": " + value + "}}}%%");

            assertEquals(expected, s.nodeSpacing(), object);
            assertEquals(expected, s.rankSpacing(), object);
            assertEquals("dark", s.theme());
        }
    }

    @Test
    void readsDiagramPadding() {
        assertEquals(12.5, settings("%%{init: {'flowchart': {'diagramPadding': 12.5}}}%%").diagramPadding());
        assertEquals(0, settings("%%{init: {'config': {'diagramPadding': 0}}}%%").toConfig().diagramPadding());
        assertEquals(-5, settings("%%{init: {'flowchart': {'diagramPadding': -5}}}%%").diagramPadding());
        assertEquals(10_000, settings("%%{init: {'flowchart': {'diagramPadding': 1e99}}}%%").diagramPadding());
        assertEquals(20, settings("%%{init: {'flowchart': {'diagramPadding': '20'}}}%%").diagramPadding());
        assertEquals(10_000, settings("%%{init: {'flowchart': {'diagramPadding': '1e99'}}}%%").diagramPadding());
        for (String value : new String[] {"null", "true", "1e999", "''", "'20px'", "'20d'", "' 20'", "'NaN'"}) {
            InitDirective.Settings s = settings("%%{init: {'flowchart': {'diagramPadding': " + value + "}}}%%");
            assertEquals(8, s.toConfig().diagramPadding(), value);
        }
    }

    @Test
    void readsCurve() {
        for (String object : new String[] {"flowchart", "config"}) {
            InitDirective.Settings s = settings("%%{init: {'" + object + "': {'curve': 'linear'}}}%%");

            assertEquals("linear", s.toConfig().curve(), object);
        }
        assertEquals("basis", settings("%%{init: {'flowchart': {'curve': 'wavy'}}}%%").toConfig().curve());
        assertEquals("basis", settings("%%{init: {'flowchart': {'curve': 1}}}%%").toConfig().curve());
    }

    @Test
    void usesDefaultSpacingForZeroAndKeepsItOverEarlierDirective() {
        InitDirective.Settings s = settings("%%{init: {'flowchart': {'nodeSpacing': 100, 'rankSpacing': 120}}}%%\n"
                + "%%{init: {'flowchart': {'nodeSpacing': 0}}}%%");

        assertEquals(50, s.toConfig().nodeSpacing());
        assertEquals(120, s.toConfig().rankSpacing());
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
