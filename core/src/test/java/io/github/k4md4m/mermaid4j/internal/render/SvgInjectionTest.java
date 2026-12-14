// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.MermaidSyntaxException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

class SvgInjectionTest {

    private static final Pattern EVENT_ATTRIBUTE = Pattern.compile("\\son[a-z]+=", Pattern.CASE_INSENSITIVE);
    private static final Pattern SCRIPT_URL =
            Pattern.compile("(javascript|vbscript|data)\\s*:", Pattern.CASE_INSENSITIVE);

    /**
     * Renders the definition. Rejecting it with a syntax error is a safe outcome; when SVG is produced it
     * must be well-formed and contain no script element, event attribute or script URL. Hostile text that
     * is merely escaped character data is harmless and not an error.
     */
    private static void assertSafe(String definition) {
        String svg;
        try {
            svg = Mermaid.render(definition);
        } catch (MermaidSyntaxException e) {
            return;
        }
        assertFalse(svg.toLowerCase(Locale.ROOT).contains("<script"), "script element in: " + svg);
        Document doc = assertDoesNotThrow(() -> parse(svg), "not well-formed: " + svg);
        checkNode(doc.getDocumentElement(), svg);
    }

    private static void checkNode(Element e, String svg) {
        assertFalse(e.getLocalName().equalsIgnoreCase("script"), "script element in: " + svg);
        NamedNodeMap attrs = e.getAttributes();
        for (int i = 0; i < attrs.getLength(); i++) {
            Node a = attrs.item(i);
            String name = a.getNodeName().toLowerCase(Locale.ROOT);
            assertFalse(EVENT_ATTRIBUTE.matcher(" " + name + "=").find(), "event attribute " + name + " in: " + svg);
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

    @ParameterizedTest
    @ValueSource(strings = {
        "flowchart TD\n  A[\"<script>alert(1)</script>\"] --> B",
        "flowchart TD\n  A[\"</text></svg><script>x</script>\"] --> B",
        "flowchart TD\n  A[\"a ]]> b\"] --> B",
        "flowchart TD\n  A[\"a & b &amp; &#60;script&#62;\"] --> B",
        "flowchart TD\n  A[\"say \\\"hi\\\" and 'bye'\"] --> B",
        "flowchart TD\n  A[\"<img src=x onerror=alert(1)>\"] --> B",
        "flowchart TD\n  A[\"x\" onmouseover=\"alert(1)\"] --> B",
        "flowchart TD\n  A -->|\"<script>x</script> onclick=y\"| B",
        "flowchart TD\n  subgraph S[\"<script>x</script>\"]\n    A\n  end",
        "flowchart TD\n  A[\"<a href='javascript:alert(1)'>x</a>\"] --> B"
    })
    void hostileLabelsAreEscaped(String definition) {
        assertSafe(definition);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "flowchart TD\n  A --> B\n  click A \"javascript:alert(1)\"",
        "flowchart TD\n  A --> B\n  click A \"data:text/html,<script>x</script>\" \"tip\" _blank",
        "flowchart TD\n  A --> B\n  click A \"vbscript:msgbox(1)\"",
        "flowchart TD\n  A --> B\n  click A href \"JaVaScRiPt:alert(1)\"",
        "flowchart TD\n  A --> B\n  click A href \" javascript:alert(1)\"",
        "flowchart TD\n  A --> B\n  click A href \"https://example.com/\\\" onload=\\\"x\" \"t\" _blank",
        "flowchart TD\n  A --> B\n  click A callback",
        "flowchart TD\n  A --> B\n  click A call callback() \"<script>x</script>\"",
        "flowchart TD\n  A --> B\n  click A call alert(\"1\")",
        "flowchart TD\n  A --> B\n  click A \"https://example.com\" \"<script>\" \"_blank onclick=x\""
    })
    void hostileClickStatementsEmitNoScriptUrls(String definition) {
        assertSafe(definition);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "flowchart TD\n  A --> B\n  style A fill:red\" onload=\"alert(1),stroke:#000",
        "flowchart TD\n  A --> B\n  style A fill:url(javascript:alert(1))",
        "flowchart TD\n  A --> B\n  style A width:expression(alert(1))",
        "flowchart TD\n  A --> B\n  style A fill:url(data:text/html;base64,AAAA)",
        "flowchart TD\n  A --> B\n  classDef c fill:red\"/><script>x</script>,stroke:url(javascript:x)\n  class A c",
        "flowchart TD\n  A --> B\n  classDef c background:url(vbscript:x);color:expression(x)\n  A:::c",
        "flowchart TD\n  A --> B\n  linkStyle 0 stroke:red\" onclick=\"x\n",
        "flowchart TD\n  A --> B\n  linkStyle 0 stroke:url(javascript:x),fill:expression(x)",
        "flowchart TD\n  A --> B\n  linkStyle default stroke:url(data:image/svg+xml,<svg onload=x>)"
    })
    void hostileStylesAreNeutralised(String definition) {
        assertSafe(definition);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "flowchart TD\n  a<b --> c>d",
        "flowchart TD\n  a\"b --> c'd",
        "flowchart TD\n  A[\"x\"]:::a\"b --> B",
        "flowchart TD\n  subgraph s<1>\n    A\n  end",
        "flowchart TD\n  subgraph \"s\"onload=\"x\"\n    A\n  end",
        "flowchart TD\n  subgraph s'1[\"t\"]\n    A\n  end\n  s'1 --> B",
        "flowchart TD\n  <script> --> B",
        "flowchart TD\n  A --> B\n  click a<b \"https://example.com\""
    })
    void hostileIdsAreEscaped(String definition) {
        assertSafe(definition);
    }
}
