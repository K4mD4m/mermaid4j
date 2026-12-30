// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.MermaidSyntaxException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

class SvgInjectionTest {

    private static final Pattern SCRIPT_URL =
            Pattern.compile("(javascript|vbscript|data)\\s*:", Pattern.CASE_INSENSITIVE);

    /**
     * Renders a definition that must be accepted. The SVG has to be well-formed and free of script
     * elements, event attributes and script URLs; the parsed document is returned for further checks.
     */
    private static Document renderSafe(String definition) {
        String svg = assertDoesNotThrow(() -> Mermaid.render(definition), "must render: " + definition);
        assertFalse(svg.toLowerCase(Locale.ROOT).contains("<script"), "script element in: " + svg);
        Document doc = assertDoesNotThrow(() -> parse(svg), "not well-formed: " + svg);
        assertEquals("svg", doc.getDocumentElement().getLocalName());
        checkNode(doc.getDocumentElement(), svg);
        return doc;
    }

    private static String renderRaw(String definition) {
        renderSafe(definition);
        return Mermaid.render(definition);
    }

    private static void assertRejected(String definition) {
        assertThrows(MermaidSyntaxException.class, () -> Mermaid.render(definition), definition);
    }

    private static void checkNode(Element e, String svg) {
        assertFalse(e.getLocalName().equalsIgnoreCase("script"), "script element in: " + svg);
        NamedNodeMap attrs = e.getAttributes();
        for (int i = 0; i < attrs.getLength(); i++) {
            Node a = attrs.item(i);
            String name = a.getNodeName().toLowerCase(Locale.ROOT);
            assertFalse(name.matches("on[a-z]+"), "event attribute " + name + " in: " + svg);
            assertFalse(SCRIPT_URL.matcher(a.getNodeValue()).find(), "script URL in " + name + ": " + svg);
            assertFalse(a.getNodeValue().toLowerCase(Locale.ROOT).contains("expression("), "expression() in: " + svg);
        }
        if (e.getLocalName().equals("style")) {
            String css = e.getTextContent().toLowerCase(Locale.ROOT);
            assertFalse(SCRIPT_URL.matcher(css).find() || css.contains("expression("), "script in CSS: " + svg);
        }
        for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling()) {
            if (c instanceof Element child) {
                checkNode(child, svg);
            }
        }
    }

    private static Document parse(String xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    /** Text content of the diagram, without the embedded stylesheet. */
    private static String text(Document doc) {
        StringBuilder b = new StringBuilder();
        collectText(doc.getDocumentElement(), b);
        return b.toString();
    }

    private static void collectText(Node n, StringBuilder b) {
        for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
            if (c instanceof Element e) {
                if (!e.getLocalName().equals("style")) {
                    collectText(e, b);
                }
            } else if (c.getNodeType() == Node.TEXT_NODE) {
                b.append(c.getNodeValue());
            }
        }
    }

    private static List<Element> elements(Document doc, String localName) {
        List<Element> out = new ArrayList<>();
        var all = doc.getElementsByTagNameNS("*", localName);
        for (int i = 0; i < all.getLength(); i++) {
            out.add((Element) all.item(i));
        }
        return out;
    }

    private static String flow(String... lines) {
        return "flowchart TD\n  " + String.join("\n  ", lines);
    }

    // ---- labels: accepted, text survives as escaped character data ----

    @ParameterizedTest
    @ValueSource(strings = {
        "<script>alert(1)</script>",
        "</text></svg><script>x</script>"
    })
    void scriptLabelsAreEscapedText(String label) {
        String def = flow("A[\"" + label + "\"] --> B");
        String svg = renderRaw(def);
        assertTrue(svg.contains("&lt;script&gt;"), "escaped script tag missing in: " + svg);
        assertTrue(text(renderSafe(def)).contains("<script>"), "label text lost");
    }

    @Test
    void decodedTitleEscapesStayWellFormed() {
        String svg = Mermaid.render("---\ntitle: \"\\u003cscript\\u003e \\0 \\x01 ^@\"\n---\nflowchart LR\n A --> B");

        assertFalse(svg.toLowerCase(Locale.ROOT).contains("<script"), svg);
        assertDoesNotThrow(() -> parse(svg), svg);
    }

    @Test
    void edgeAndSubgraphLabelsAreEscapedText() {
        for (String def : List.of(
                flow("A -->|\"<script>x</script> onclick=y\"| B"),
                flow("subgraph S[\"<script>x</script> onclick=y\"]", "  A", "end"))) {
            assertTrue(renderRaw(def).contains("&lt;script&gt;x&lt;/script&gt; onclick=y"), def);
            assertTrue(text(renderSafe(def)).contains("<script>x</script> onclick=y"), def);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"<script>alert(1)</script>", "<img src=x onerror=alert(1)>"})
    void markupInBoldTextAndAfterLineBreaksIsEscaped(String label) {
        String bold = flow("A[\"`**" + label + "**`\"] -->|\"`**" + label + "**`\"| B");
        String broken = flow("A[\"x\n" + label + "\"] -->|\"x\n" + label + "\"| B");
        for (String def : List.of(bold, broken)) {
            String svg = renderRaw(def);
            assertFalse(svg.contains("<img"), "img markup in: " + svg);
            Document doc = renderSafe(def);
            assertTrue(text(doc).contains(label), "label text lost: " + svg);
            assertFalse(elements(doc, def.equals(bold) ? "strong" : "br").isEmpty(), svg);
        }
    }

    @Test
    void decodedMetadataEscapesAreEscapedText() {
        String def = flow("A@{ label: \"\\x3cscript>\\u0000\\uD800\" } --> B");
        String svg = renderRaw(def);
        assertTrue(svg.contains("&lt;script&gt;"), "escaped script tag missing in: " + svg);
        assertTrue(text(renderSafe(def)).contains("<script>"), "label text lost");
    }

    @Test
    void cdataEndAndAmpersandSurviveEscaped() {
        String def = flow("A[\"a ]]> b & c\"] --> B");
        String svg = renderRaw(def);
        assertTrue(svg.contains("a ]]&gt; b &amp; c"), "label not escaped in: " + svg);
        assertTrue(text(renderSafe(def)).contains("a ]]> b & c"));
    }

    @Test
    void entityLikeTextIsNotDecodedIntoMarkup() {
        String def = flow("A[\"a & b &amp; &#60;script&#62;\"] --> B");
        String svg = renderRaw(def);
        assertFalse(svg.contains("<script"), svg);
        assertTrue(svg.contains("a &amp; b"), "ampersand not escaped in: " + svg);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "<img src=x onerror=alert(1)>",
        "<a href='javascript:alert(1)'>x</a>"
    })
    void htmlInLabelsNeverBecomesElements(String label) {
        Document doc = renderSafe(flow("A[\"" + label + "\"] --> B"));
        assertTrue(elements(doc, "img").isEmpty(), "img element emitted");
        assertTrue(elements(doc, "a").isEmpty(), "anchor emitted from label");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "A[\"say \\\"hi\\\" and 'bye'\"] --> B",
        "A[\"x\" onmouseover=\"alert(1)\"] --> B",
        "A[\"x\"] onmouseover=\"alert(1)\" --> B"
    })
    void unbalancedQuotesInLabelsAreRejected(String statement) {
        assertRejected(flow(statement));
    }

    // ---- click statements ----

    @Test
    void httpsLinkIsStillRendered() {
        Document doc = renderSafe(flow("A --> B", "click A \"https://example.com\" \"tip\" _blank"));
        List<Element> anchors = elements(doc, "a");
        assertEquals(1, anchors.size());
        assertEquals("https://example.com", anchors.get(0).getAttribute("xlink:href"));
        assertEquals("_blank", anchors.get(0).getAttribute("target"));
    }

    @Test
    void httpLinkIsRenderedAndAttributeIsEscaped() {
        String svg = renderRaw(flow("A --> B", "click A href \"http://example.com/?a=1&b=2\""));
        assertTrue(svg.contains("xlink:href=\"http://example.com/?a=1&amp;b=2\""), svg);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "click A \"javascript:alert(1)\"",
        "click A \"data:text/html,<script>x</script>\" \"tip\" _blank",
        "click A \"vbscript:msgbox(1)\"",
        "click A href \"JaVaScRiPt:alert(1)\"",
        "click A href \" javascript:alert(1)\"",
        "click A href \"\tjavascript:alert(1)\"",
        "click A \"java\tscript:alert(1)\"",
        "click A \"java\nscript:alert(1)\"",
        "click A \"//example.com/x\"",
        "click A \"/relative\"",
        "click A callback",
        "click A call callback() \"<script>x</script>\"",
        "click A call alert(\"1\")"
    })
    void hostileOrNonHttpLinksAreDropped(String click) {
        Document doc = renderSafe(flow("A --> B", click));
        assertTrue(elements(doc, "a").isEmpty(), "link emitted for: " + click);
        String svg = renderRaw(flow("A --> B", click));
        assertFalse(svg.contains("href"), "href emitted for: " + click);
        assertTrue(text(doc).contains("A"), "node label missing");
    }

    @Test
    void hostileTooltipIsEscapedInAttribute() {
        String def = flow("A --> B", "click A \"https://example.com\" \"<script>x</script>\" _self");
        String svg = renderRaw(def);
        assertTrue(svg.contains("title=\"&lt;script&gt;x&lt;/script&gt;\""), svg);
        assertEquals(1, elements(renderSafe(def), "a").size());
    }

    @Test
    void unknownTargetKeywordIsRejectedRatherThanEmitted() {
        assertRejected(flow("A --> B", "click A \"https://example.com\" \"t\" _evil"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "click A href \"https://example.com/\\\" onload=\\\"x\" \"t\" _blank",
        "click A \"https://example.com\" \"<script>\" \"_blank onclick=x\""
    })
    void malformedClickTargetsAreRejected(String click) {
        assertRejected(flow("A --> B", click));
    }

    @Test
    void clickOnUnknownNodeIsIgnored() {
        Document doc = renderSafe(flow("A --> B", "click a<b \"https://example.com\""));
        assertTrue(elements(doc, "a").isEmpty());
    }

    // ---- style, classDef, class ----

    @ParameterizedTest
    @ValueSource(strings = {
        "style A fill:red\" onload=\"alert(1),stroke:#000",
        "style A fill:url(javascript:alert(1))",
        "style A width:expression(alert(1))",
        "classDef c fill:url(javascript:x),stroke:expression(x)\n  class A c",
        "linkStyle 0 stroke:red\" onclick=\"x",
        "linkStyle 0 stroke:url(javascript:x),fill:expression(x)",
        "linkStyle default stroke:url(data:image/svg+xml,<svg onload=x>)"
    })
    void hostileStyleValuesAreNotEmitted(String statement) {
        String svg = renderRaw(flow("A --> B", statement));
        assertFalse(svg.contains("alert(1)"), svg);
        assertFalse(svg.toLowerCase(Locale.ROOT).contains("javascript"), svg);
        assertFalse(svg.contains("expression("), svg);
        assertTrue(elements(renderSafe(flow("A --> B", statement)), "rect").size() >= 2, "nodes missing");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "style A fill:url(#x),stroke:url(http://evil.example/a),color:expression(x)",
        "style A fill:\"red;evil\",stroke:red\"evil\",color:'evil'",
        "classDef c fill:url(#x),stroke:\"red;evil:1\",color:expression(x)\n  A:::c",
        "classDef default fill:url(#x),stroke:\"evil\",color:red}evil"
    })
    void hostileStyleValuesReachNoStyleAttribute(String statement) {
        Document doc = renderSafe(flow("A{a} --> B([b])", statement));
        for (Element e : elements(doc, "*")) {
            String style = e.getAttribute("style");
            for (String bad : List.of("url", "evil", "expression", "\"", "'", "}")) {
                assertFalse(style.contains(bad), bad + " in style: " + style);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "style A fill:red,stroke:#000",
        "classDef c fill:red\n  class A c",
        "classDef c fill:red\n  A:::c",
        // As in Mermaid, the part after ';' declares a node "color:expression" labelled "x".
        "classDef c background:url(vbscript:x);color:expression(x)\n  A:::c"
    })
    void validStyleStatementsRender(String statement) {
        Document doc = renderSafe(flow("A --> B", statement));
        assertTrue(text(doc).contains("A") && text(doc).contains("B"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "classDef c fill:red\"/><script>x</script>,stroke:url(javascript:x)\n  class A c",
        "style A fill:url(data:text/html;base64,AAAA)"
    })
    void malformedOrUnsupportedStyleStatementsAreRejected(String statement) {
        assertRejected(flow("A --> B", statement));
    }

    // ---- ids ----

    @Test
    void subgraphIdsWithMarkupCharactersAreEscapedInAttributes() {
        String def = flow("subgraph s<1>", "  A", "end");
        assertTrue(renderRaw(def).contains("id=\"my-svg-s&lt;1&gt;\""));
        assertEquals(1, elements(renderSafe(def), "g").stream()
                .filter(g -> g.getAttribute("id").equals("my-svg-s<1>")).count());
    }

    @Test
    void subgraphIdsWithQuotesCannotBreakOutOfAttribute() {
        String def = flow("subgraph \"s\"onload=\"x\"", "  A", "end");
        String svg = renderRaw(def);
        assertTrue(svg.contains("id=\"my-svg-s&quot;onload=&quot;x\""), svg);
        assertEquals(1, elements(renderSafe(def), "g").stream()
                .filter(g -> g.getAttribute("id").equals("my-svg-s\"onload=\"x")).count());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a<b --> c>d",
        "a\"b --> c'd",
        "A[\"x\"]:::a\"b --> B",
        "<script> --> B"
    })
    void nodeIdsWithMarkupCharactersAreRejected(String statement) {
        assertRejected(flow(statement));
    }

    @Test
    void apostropheInReferencedSubgraphIdIsEscapedInAttributes() {
        Document doc = renderSafe(flow("subgraph s'1[\"t\"]", "  A", "end", "s'1 --> B"));
        assertEquals(1, elements(doc, "g").stream()
                .filter(g -> g.getAttribute("id").equals("my-svg-s'1")).count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"stroke:\"red\"", "stroke:<b>", "stroke:url(http://x/a)", "color:\"><script>\""})
    void dropsHostileLinkStyleValues(String declaration) {
        String svg = renderRaw("flowchart LR\n  A-->|x|B\n  linkStyle 0 " + declaration);
        assertFalse(svg.contains("url(http"), svg);
        assertFalse(svg.contains("<b>"), svg);
        assertFalse(svg.contains("&quot;red"), svg);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "font-weight:\"><script>\"", "font-style:italic}*{fill:url(http://x/a)", "font-weight:url(http://x/a)",
        "text-decoration:underline url(http://x/a)", "text-decoration:<b>"
    })
    void fontStylesCannotInject(String declaration) {
        String svg = renderRaw("flowchart LR\n  subgraph s\n  A-->|x|B\n  end\n  style A " + declaration
                + "\n  style s " + declaration + "\n  linkStyle 0 " + declaration);
        assertFalse(svg.contains("url(http"), svg);
        assertFalse(svg.contains("<b>"), svg);
        assertFalse(svg.contains("font-weight"), svg);
        assertFalse(svg.contains("text-decoration:underline url"), svg);
    }
}
