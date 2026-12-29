// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class LabelTextTest {

    @Test
    void decodesNumericAndNamedEntityCodes() {
        assertEquals("I ♥ \"flow\" & more", LabelText.parse("I #9829; #quot;flow#quot; #amp; more").plainText());
        assertEquals("&bogus;", LabelText.decodeEntities("#bogus;"));
    }

    @Test
    void decodesHtmlNamesCaseSensitively() {
        assertEquals("\u03B1 \u0391 \u2713 \u2717", LabelText.decodeEntities("#alpha; #Alpha; #check; #cross;"));
        assertEquals("&ALPHA;", LabelText.decodeEntities("#ALPHA;"));
    }

    @Test
    void decodesAmpersandFormInOnePass() {
        assertEquals("& \u03B1", LabelText.parse("&amp; &alpha;").plainText());
        assertEquals("&lt;", LabelText.decodeEntities("#amp;lt;"));
        assertEquals("&lt;", LabelText.decodeEntities("&amp;lt;"));
    }

    @Test
    void keepsUnknownNamesAndBareAmpersands() {
        assertEquals("&bogus; a & b; c", LabelText.decodeEntities("&bogus; a & b; c"));
    }

    @Test
    void entityNameResourceHoldsOneCodePointPerName() throws IOException {
        Set<String> names = new HashSet<>();
        try (var in = LabelText.class.getResourceAsStream("html-entity-names.txt")) {
            for (String line : new String(in.readAllBytes(), StandardCharsets.US_ASCII).split("\n")) {
                if (line.startsWith("#")) {
                    continue;
                }
                assertTrue(line.matches("[A-Za-z0-9]+ [0-9A-F]+"), line);
                String[] parts = line.split(" ");
                int codePoint = Integer.parseInt(parts[1], 16);
                assertTrue(Character.isValidCodePoint(codePoint) && codePoint != 0, line);
                assertTrue(codePoint < Character.MIN_SURROGATE || codePoint > Character.MAX_SURROGATE, line);
                assertTrue(names.add(parts[0]), line);
                assertEquals(Character.toString(codePoint), LabelText.decodeEntities("&" + parts[0] + ";"), line);
            }
        }
        assertEquals(255, names.size());
    }

    @Test
    void extractsFontAwesomeIcons() {
        LabelText t = LabelText.parse("Car fa:fa-car now fab:fa-github-alt");
        assertEquals(
                List.of(
                        new LabelText.Text("Car "),
                        new LabelText.Icon("fa", "car"),
                        new LabelText.Text(" now "),
                        new LabelText.Icon("fab", "github-alt")),
                t.segments());
        assertEquals("Car  now ", t.plainText());
    }

    @Test
    void leavesPlainTextUnchanged() {
        LabelText t = LabelText.parse("Hello # world; x");
        assertEquals(List.of(new LabelText.Text("Hello # world; x")), t.segments());
        assertEquals("Hello # world; x", t.plainText());
    }

    @Test
    void displayTextMarksBrandNameUnderFaAsMissingGlyph() {
        assertEquals("" + LabelText.MISSING_ICON + " x", LabelText.parse("fa:fa-twitter x").displayText());
        assertEquals("" + LabelText.EMPTY_ICON, LabelText.parse("fab:fa-twitter").displayText());
        assertEquals("" + LabelText.EMPTY_ICON, LabelText.parse("fab:fa-nosuchicon").displayText());
        assertEquals("" + LabelText.EMPTY_ICON, LabelText.parse("fa:fa-ban").displayText());
    }

    @Test
    void mapsWindows1252NumericCodes() {
        assertEquals("\u20AC \u2013 \u0178", LabelText.decodeEntities("#128; #150; #159;"));
        assertEquals("\u0081\u008D\u008F\u0090\u009D", LabelText.decodeEntities("#129;#141;#143;#144;#157;"));
        assertEquals("\u007F\u00A0", LabelText.decodeEntities("#127;#160;"));
    }

    @Test
    void replacesInvalidNumericCodes() {
        for (String code : new String[] {"0", "55296", "57343", "1114112", "99999999999"}) {
            assertEquals("\uFFFD", LabelText.decodeEntities("#" + code + ";"), code);
        }
        assertEquals("\uD7FF\uE000", LabelText.decodeEntities("#55295;#57344;"));
        assertEquals(Character.toString(0x10FFFF), LabelText.decodeEntities("#1114111;"));
    }

    @Test
    void decodesAngleBracketNamesLikeHtml5() {
        assertEquals("\u27E8x\u27E9 \u27E8\u27E9", LabelText.decodeEntities("#lang;x#rang; &lang;&rang;"));
    }

    @Test
    void readsLineBreakTags() {
        for (String source : new String[] {"a<br>b", "a<br/>b", "a<BR />b", "a\\nb"}) {
            assertEquals("a\nb", LabelText.parse(source).plainText(), source);
        }
        assertEquals("<br>", LabelText.parse("#lt;br#gt;").plainText());
    }

    @Test
    @Timeout(value = 3, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void removesFormattingTags() {
        Map<String, String> cases = Map.of(
                "<b>Bold</b> and <i>it</i>", "Bold and it",
                "<B>up</B>", "up",
                "<span style='color:red'>red</span> x", "red x",
                "<strong>a</strong><br/><sub >b</sub><font/>", "a\nb",
                "<b>open", "open",
                "stray</b>", "stray",
                "a < b > c", "a < b > c",
                "List<String> <script> <img src=x> <pre> <bold>",
                "List<String> <script> <img src=x> <pre> <bold>",
                "#lt;b#gt;", "<b>");
        cases.forEach((source, text) -> assertEquals(text, LabelText.parse(source).plainText(), source));
        for (String source : new String[] {"<b ".repeat(30_000), "<b " + "a".repeat(100_000)}) {
            assertEquals(source, LabelText.parse(source).plainText());
        }
    }

    @Test
    void readsMalformedAndAttributedLineBreakTags() {
        for (String tag : new String[] {"</br>", "</BR >", "<br clear='all'>", "<br class='x'/>"}) {
            assertEquals("a\nb", LabelText.parse("a" + tag + "b").plainText(), tag);
        }
        for (String source : new String[] {"a<break>b", "a<brx>b"}) {
            assertEquals(source, LabelText.parse(source).plainText());
        }
    }

    @Test
    @Timeout(value = 3, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void readsUnclosedLineBreakTagsInLinearTime() {
        for (String source : new String[] {"<br " + "a".repeat(100_000), "<br ".repeat(25_000)}) {
            assertEquals(source, LabelText.parse(source).plainText());
        }
    }

    @Test
    void removesLinkTags() {
        Map<String, String> cases = Map.of(
                "see <a href='https://example.com' target='_blank'>docs</a> now", "see docs now",
                "<A HREF=\"javascript:alert(1)\">x</A>", "x",
                "&lt;a&gt; #lt;/a#gt;", "<a> </a>",
                "<abbr>x", "<abbr>x");
        cases.forEach((source, text) -> assertEquals(text, LabelText.parse(source).plainText(), source));
    }

    @Test
    @Timeout(value = 3, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void readsBlockTagsAsLineBreaks() {
        Map<String, String> cases = Map.ofEntries(
                Map.entry("<p>Para one</p>", "Para one"),
                Map.entry("one<p>two</p>three", "one\ntwo\nthree"),
                Map.entry("<p>a</p><p>b</p>", "a\nb"),
                Map.entry("<P class='x'>a</P> <div>b</DIV>", "a\nb"),
                Map.entry("<p>One</p>two", "One\ntwo"),
                Map.entry("x<br/><p>y</p>", "x\ny"),
                Map.entry("a</p><br><p>b", "a\n\nb"),
                Map.entry("<p></p>z", "z"),
                Map.entry("<div>one two</div>", "one two"),
                Map.entry("&lt;p&gt;a", "<p>a"),
                Map.entry("a<pre>b", "a<pre>b"));
        cases.forEach((source, text) -> assertEquals(text, LabelText.parse(source).plainText(), source));
        for (String source : new String[] {"<p ".repeat(30_000), "<p " + "a".repeat(100_000)}) {
            assertEquals(source, LabelText.parse(source).plainText());
        }
    }
}
