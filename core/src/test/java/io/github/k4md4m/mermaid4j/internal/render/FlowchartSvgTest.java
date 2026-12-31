// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.internal.layout.NaiveLayout;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

class FlowchartSvgTest {

    private static String svg(String source) {
        Flowchart chart = FlowchartParser.parse(source);
        return FlowchartSvg.render(chart, NaiveLayout.layout(chart));
    }

    private static Document parse(String xml) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static List<Element> withClass(Document doc, String tag, String cls) {
        List<Element> result = new ArrayList<>();
        NodeList all = doc.getElementsByTagName(tag);
        for (int i = 0; i < all.getLength(); i++) {
            Element e = (Element) all.item(i);
            if (List.of(e.getAttribute("class").split(" ")).contains(cls)) {
                result.add(e);
            }
        }
        return result;
    }

    @Test
    void writesRootWithViewBoxAndGroupOrder() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A"));
        Element svg = doc.getDocumentElement();
        assertEquals("my-svg", svg.getAttribute("id"));
        assertEquals("4 4 168 61", svg.getAttribute("viewBox"));
        assertTrue(svg.getAttribute("style").startsWith("max-width: 168px;"));
        assertEquals(12, doc.getElementsByTagName("marker").getLength());

        Element root = withClass(doc, "g", "root").get(0);
        NodeList kids = root.getChildNodes();
        String[] expected = {"clusters", "edges edgePaths", "edgeLabels", "nodes"};
        int i = 0;
        for (int k = 0; k < kids.getLength(); k++) {
            if (kids.item(k).getNodeType() == Node.ELEMENT_NODE) {
                assertEquals(expected[i++], ((Element) kids.item(k)).getAttribute("class"));
            }
        }
        assertEquals(4, i);
    }

    @Test
    void writesMarkdownLabelAsTextRowsWithoutHtmlLabels() throws Exception {
        Document doc = parse(svg("---\nconfig:\n  htmlLabels: false\n---\nflowchart LR\n  A(\"`The **cat**\n  in`\")"));
        assertEquals(0, doc.getElementsByTagName("foreignObject").getLength());
        assertEquals(2, withClass(doc, "tspan", "text-outer-tspan").size());
        assertEquals("bold", withClass(doc, "tspan", "text-inner-tspan").get(1).getAttribute("font-weight"));
        assertEquals("The cat" + "in", doc.getElementsByTagName("text").item(0).getTextContent());
    }

    @Test
    void writesMarkdownAsElements() {
        String svg = svg("flowchart LR\n  subgraph S[\"`**t** _u_\n  v`\"]\n    A[\"`**b *bi* c** _i_`\"]\n  end\n"
                + "  A -->|\"`_x **y**_`\"| B");
        assertTrue(svg.contains("<p><strong>b <em>bi</em> c</strong> <em>i</em></p>"), svg);
        assertTrue(svg.contains("<p><em>x <strong>y</strong></em></p>"), svg);
        assertTrue(svg.contains("<p><strong>t</strong> <em>u</em> v</p>"), svg);
    }

    @Test
    void writesLineBreaksInHtmlLabels() {
        String svg = svg("flowchart LR\n  A[\"one\ntwo\"] -->|\"three\nfour\"| B[\"`five\n  **six**`\"]\n"
                + "  B --> C[\"A label that is long enough to wrap at the node wrapping width\"]");
        assertTrue(svg.contains("<p>one<br/>two</p>"), svg);
        assertTrue(svg.contains("<p>three<br/>four</p>"), svg);
        assertTrue(svg.contains("<p>five<br/><strong>six</strong></p>"), svg);
        assertTrue(svg.contains("<p>A label that is long enough to wrap at the node wrapping width</p>"), svg);
    }

    @Test
    void wrappedNodeLabelUsesBreakSpaces() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A[\"A label that is long enough to wrap at the node wrapping width\"]"));
        String style = nodeDivStyle(doc);
        assertTrue(style.contains("display: table; white-space: break-spaces;"), style);
        assertTrue(style.endsWith("width: 120px;"), style);
    }

    @Test
    void wrappedEdgeLabelUsesBreakSpacesInABoxOfTheWrappingWidth() throws Exception {
        for (String label : new String[] {"customer-notification-service-for-all-the-people",
                "customer notification service for all the people"}) {
            Element div = labelDiv(parse(svg("flowchart LR\n  A-->|" + label + "|B")), "edgeLabel");
            assertEquals("display: table; white-space: break-spaces; line-height: 1.5; max-width: 200px; "
                    + "text-align: center; width: 200px;", div.getAttribute("style"));
            assertEquals("200", ((Element) div.getParentNode()).getAttribute("width"));
        }
    }

    @Test
    void shortEdgeLabelStaysOnOneRow() throws Exception {
        Element div = labelDiv(parse(svg("flowchart LR\n  A-->|yes|B")), "edgeLabel");
        assertEquals("display: table-cell; white-space: nowrap; line-height: 1.5; max-width: 200px; "
                + "text-align: center;", div.getAttribute("style"));
    }

    @Test
    void wrappedCollapsedTitleUsesBreakSpaces() throws Exception {
        Element div = labelDiv(parse(svg("flowchart TD\nsubgraph S [customer-notification-service]\nA\nend\n"
                + "S@{ view: collapsed }")), "nodeLabel");
        assertTrue(div.getAttribute("style").contains("white-space: break-spaces;"), div.getAttribute("style"));
        assertEquals("120", ((Element) div.getParentNode()).getAttribute("width"));
    }

    private static Element labelDiv(Document doc, String spanClass) {
        return (Element) withClass(doc, "span", spanClass).get(0).getParentNode();
    }

    @Test
    void circleNodeLabelUsesTableCell() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A@{ shape: circle, label: \"Start\" }"));
        assertEquals("display: table-cell; white-space: nowrap; line-height: 1.5; max-width: 120px; text-align: center;",
                nodeDivStyle(doc));
    }

    private static String nodeDivStyle(Document doc) {
        Element span = withClass(doc, "span", "nodeLabel").get(0);
        return ((Element) span.getParentNode()).getAttribute("style");
    }

    @Test
    void writesNodeWithShapeAndLabel() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A[Hello]"));
        Element node = withClass(doc, "g", "node").get(0);
        assertEquals("my-svg-flowchart-A-0", node.getAttribute("id"));
        assertEquals("translate(88, 34.5)", node.getAttribute("transform"));
        Element rect = (Element) node.getFirstChild();
        assertEquals("rect", rect.getTagName());
        assertEquals("basic label-container", rect.getAttribute("class"));
        Element label = withClass(doc, "g", "label").get(0);
        assertEquals("translate(-60, -10.5)", label.getAttribute("transform"));
        assertEquals("Hello", label.getTextContent());
        assertEquals(1, withClass(doc, "span", "nodeLabel").size());
    }

    @Test
    void writesEdgeWithPointsAndMarkers() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A --> B\n  B <--> A\n  A --x B\n  A --- B"));
        List<Element> edges = withClass(doc, "path", "flowchart-link");
        assertEquals(4, edges.size());
        Element first = edges.get(0);
        assertEquals("my-svg-L_A_B_0", first.getAttribute("id"));
        assertEquals("L_A_B_0", first.getAttribute("data-id"));
        assertEquals("true", first.getAttribute("data-edge"));
        assertEquals("edge-thickness-normal edge-pattern-solid flowchart-link", first.getAttribute("class"));
        assertEquals("url(#my-svg_flowchart-v2-pointEnd-margin)", first.getAttribute("marker-end"));
        assertFalse(first.hasAttribute("marker-start"));
        String json = new String(Base64.getDecoder().decode(first.getAttribute("data-points")), StandardCharsets.UTF_8);
        assertEquals("[{\"x\":164,\"y\":27},{\"x\":204,\"y\":27}]", json);
        assertEquals("M164,27 L200,27", first.getAttribute("d"));

        Element both = edges.get(1);
        assertEquals("url(#my-svg_flowchart-v2-pointStart-margin)", both.getAttribute("marker-start"));
        assertEquals("url(#my-svg_flowchart-v2-pointEnd-margin)", both.getAttribute("marker-end"));
        assertEquals("url(#my-svg_flowchart-v2-crossEnd-margin)", edges.get(2).getAttribute("marker-end"));
        assertFalse(edges.get(3).hasAttribute("marker-end"));
    }

    @Test
    void usesPlainMarkersForAnimatedEdgeAndKeepsCustomId() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A e1@--> B\n  e1@{ animate: true }"));
        Element edge = withClass(doc, "path", "flowchart-link").get(0);
        assertEquals("e1", edge.getAttribute("data-id"));
        assertEquals("my-svg-e1", edge.getAttribute("id"));
        assertEquals("url(#my-svg_flowchart-v2-pointEnd)", edge.getAttribute("marker-end"));
        assertTrue(edge.getAttribute("class").contains("edge-animation-fast"));
    }

    @Test
    void usesPlainMarkersForClassicLook() throws Exception {
        Document doc = parse(svg("---\nconfig:\n  look: classic\n---\nflowchart LR\n  A --> B"));
        Element edge = withClass(doc, "path", "flowchart-link").get(0);
        assertEquals("url(#my-svg_flowchart-v2-pointEnd)", edge.getAttribute("marker-end"));
    }

    @Test
    void mapsStrokeToClasses() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A ==> B\n  A -.-> B\n  A ~~~ B"));
        List<Element> edges = withClass(doc, "path", "flowchart-link");
        assertTrue(edges.get(0).getAttribute("class").startsWith("edge-thickness-thick edge-pattern-solid"));
        assertTrue(edges.get(1).getAttribute("class").startsWith("edge-thickness-normal edge-pattern-dotted"));
        assertTrue(edges.get(2).getAttribute("class").startsWith("edge-thickness-invisible edge-pattern-solid"));
        assertFalse(edges.get(2).hasAttribute("marker-end"));
    }

    @Test
    void writesEdgeLabelOnlyForLabelledEdges() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A -->|yes| B\n  B --> C"));
        List<Element> labels = withClass(doc, "g", "edgeLabel");
        assertEquals(1, labels.size());
        Element inner = withClass(doc, "g", "label").get(0);
        assertEquals("L_A_B_0", inner.getAttribute("data-id"));
        assertEquals("yes", inner.getTextContent());
        assertTrue(labels.get(0).getAttribute("transform").startsWith("translate("));
    }

    @Test
    void writesClusterRectAndTitle() throws Exception {
        Document doc = parse(svg("flowchart TD\n  subgraph S [My Group]\n    A --> B\n  end"));
        Element cluster = withClass(doc, "g", "cluster").get(0);
        assertEquals("my-svg-S", cluster.getAttribute("id"));
        Element rect = (Element) cluster.getFirstChild();
        assertEquals("rect", rect.getTagName());
        assertEquals("12", rect.getAttribute("x"));
        assertEquals("12", rect.getAttribute("y"));
        assertEquals("My Group", withClass(doc, "g", "cluster-label").get(0).getTextContent());
    }

    @Test
    void writesClassStylesOnSubgraph() throws Exception {
        String source = "flowchart TD\nclassDef c fill:#f00,stroke:#0f0,color:#00f\n"
                + "subgraph s [Title]\nA\nend\nclass s c";
        Document doc = parse(svg(source));
        Element cluster = withClass(doc, "g", "cluster").get(0);
        assertEquals("cluster c", cluster.getAttribute("class"));
        assertEquals("fill:#f00 !important;stroke:#0f0 !important",
                ((Element) cluster.getFirstChild()).getAttribute("style"));
        Element span = (Element) cluster.getElementsByTagName("span").item(0);
        assertEquals("color:#00f !important", span.getAttribute("style"));

        Document plain = parse(svg("%%{init: {'htmlLabels': false}}%%\n" + source));
        Element text = (Element) withClass(plain, "g", "cluster").get(0).getElementsByTagName("text").item(0);
        assertEquals("fill:#00f !important", text.getAttribute("style"));
    }

    @Test
    void writesStyleStatementOnSubgraph() throws Exception {
        Document doc = parse(svg("flowchart TD\nclassDef c fill:#00f,stroke-width:4px\nsubgraph s\nA --> B\n"
                + "end\nclass s c\nB --> C\nstyle s fill:#f00,stroke:#0f0"));
        Element cluster = withClass(doc, "g", "cluster").get(0);
        assertEquals("fill:#f00 !important;stroke-width:4px !important;stroke:#0f0 !important",
                ((Element) cluster.getFirstChild()).getAttribute("style"));
    }

    @Test
    void defaultClassDoesNotStyleSubgraph() throws Exception {
        Document doc = parse(svg("flowchart TD\nclassDef default fill:#f00,color:#00f\nsubgraph s\nA\nend"));
        Element cluster = withClass(doc, "g", "cluster").get(0);
        assertEquals("cluster", cluster.getAttribute("class"));
        assertFalse(((Element) cluster.getFirstChild()).hasAttribute("style"));
        assertFalse(((Element) cluster.getElementsByTagName("span").item(0)).hasAttribute("style"));
    }

    @Test
    void writesFrontMatterTitle() throws Exception {
        Document doc = parse(svg("---\ntitle: My Title\n---\nflowchart LR\n  A"));
        Element title = withClass(doc, "text", "flowchartTitleText").get(0);
        assertEquals("My Title", title.getTextContent());
        assertEquals("-50", doc.getDocumentElement().getAttribute("viewBox").split(" ")[1]);
    }

    @Test
    void escapesLabelMarkup() throws Exception {
        String out = svg("flowchart LR\n  A[\"<script>&\"]");
        assertFalse(out.contains("<script"));
        Document doc = parse(out);
        assertEquals(0, doc.getElementsByTagName("script").getLength());
        assertEquals("<script>&", doc.getElementsByTagName("p").item(0).getTextContent());
        assertTrue(out.contains("&lt;script&gt;&amp;"));
    }

    @Test
    void escapesIdsClassesAndTooltips() throws Exception {
        String out = svg("flowchart LR\n  A:::c1 --> B\n  click A \"https://example.com\" \"tip <b>&\"");
        Document doc = parse(out);
        Element node = withClass(doc, "g", "node").get(0);
        assertEquals("tip <b>&", node.getAttribute("title"));
        assertTrue(node.getAttribute("class").contains("c1"));
        assertFalse(out.contains("<b>"));
    }

    @Test
    void linksOnlyHttpUrls() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A --> B\n  click A \"https://example.com/x?a=1&b=2\" _blank"));
        Element a = (Element) doc.getElementsByTagName("a").item(0);
        assertEquals("https://example.com/x?a=1&b=2", a.getAttributeNS("http://www.w3.org/1999/xlink", "href"));
        assertEquals("_blank", a.getAttribute("target"));
        assertTrue(a.getFirstChild() instanceof Element g && g.getAttribute("class").contains("clickable"));
    }

    @Test
    void omitsNonHttpLink() throws Exception {
        for (String url : new String[] {"javascript:alert(1)", "data:text/html,x", "ftp://example.com/x", "/relative"}) {
            Document doc = parse(svg("flowchart LR\n  A\n  click A \"" + url + "\""));
            assertEquals(0, doc.getElementsByTagName("a").getLength(), url);
            assertNotNull(withClass(doc, "g", "node").get(0));
        }
    }

    @Test
    void neverEmitsCallbackOrEventHandlers() {
        String out = svg("flowchart LR\n  A\n  click A call callbackFn()\n  click A href \"javascript:x\"");
        assertFalse(out.contains("onclick"));
        assertFalse(out.contains("javascript:"));
    }

    @Test
    void rendersCollapsedSubgraphAsNode() throws Exception {
        Document doc = parse(svg("""
                flowchart TD
                    Start --> one
                    subgraph one [My <Group>]
                        A --> B
                    end
                    one --> End
                    one@{ view: collapsed }
                """));
        List<Element> boxes = withClass(doc, "rect", "collapsed-group");
        assertEquals(1, boxes.size());
        assertEquals("65", boxes.get(0).getAttribute("height"));
        assertEquals(3, withClass(doc, "circle", "collapsed-indicator").size());
        assertEquals(1, withClass(doc, "line", "collapsed-separator").size());
        assertEquals(0, withClass(doc, "g", "cluster").size());
        assertEquals(2, withClass(doc, "path", "flowchart-link").size());
        assertFalse(withClass(doc, "g", "root").get(0).getTextContent().contains("A"));
        Element group = null;
        NodeList gs = doc.getElementsByTagName("g");
        for (int i = 0; i < gs.getLength(); i++) {
            if ("my-svg-one".equals(((Element) gs.item(i)).getAttribute("id"))) {
                group = (Element) gs.item(i);
            }
        }
        assertNotNull(group);
        assertTrue(group.getTextContent().contains("My <Group>"));
    }

    @Test
    void stylesCollapsedSubgraph() throws Exception {
        Document doc = parse(svg("flowchart TD\nsubgraph S\nA[x]\nend\nS@{ view: collapsed }\n"
                + "style S fill:#ff0000,stroke:#00ff00,color:#0000ff"));
        assertEquals("fill:#ff0000 !important;stroke:#00ff00 !important",
                withClass(doc, "rect", "collapsed-group").get(0).getAttribute("style"));
        assertEquals("color:#0000ff !important", withClass(doc, "span", "nodeLabel").get(0).getAttribute("style"));
    }

    /** Returns the transform of the label group of the first node. */
    private static String nodeLabelTransform(String source) throws Exception {
        Document doc = parse(svg(source));
        Element node = withClass(doc, "g", "node").get(0);
        for (Element g : withClass(doc, "g", "label")) {
            if (g.getParentNode() == node) {
                return g.getAttribute("transform");
            }
        }
        throw new AssertionError("no label");
    }

    @Test
    void cylinderLabelIsShiftedDownByTenPixels() throws Exception {
        String plain = nodeLabelTransform("flowchart LR\n  A[hello]");
        String cyl = nodeLabelTransform("flowchart LR\n  A@{ shape: cyl, label: \"hello\" }");
        double plainY = Double.parseDouble(plain.substring(plain.indexOf(',') + 1, plain.indexOf(')')));
        double cylY = Double.parseDouble(cyl.substring(cyl.indexOf(',') + 1, cyl.indexOf(')')));
        assertEquals(plainY + 10, cylY, 1e-9);
    }

    @Test
    void triangleLabelSitsNearTheBottom() throws Exception {
        String tri = nodeLabelTransform("flowchart LR\n  A@{ shape: tri, label: \"hello\" }");
        double y = Double.parseDouble(tri.substring(tri.indexOf(',') + 1, tri.indexOf(')')));
        assertTrue(y > 0, tri);
    }

    private static double[] labelXy(String source) throws Exception {
        String t = nodeLabelTransform(source);
        String[] parts = t.substring(t.indexOf('(') + 1, t.indexOf(')')).split(",");
        return new double[] {Double.parseDouble(parts[0]), Double.parseDouble(parts[1])};
    }

    @Test
    void documentLabelSitsInTheUpperPartOfTheBox() throws Exception {
        double[] doc = labelXy("flowchart TD\n  A@{ shape: doc, label: \"Document\" }");
        double[] plain = labelXy("flowchart TD\n  A[Document]");
        assertTrue(doc[1] < plain[1], "doc label above center");
    }

    @Test
    void oddShapeLabelIsShiftedRightOfCenter() throws Exception {
        double[] odd = labelXy("flowchart TD\n  A@{ shape: odd, label: \"Odd shape\" }");
        double[] plain = labelXy("flowchart TD\n  A[Odd shape]");
        assertTrue(odd[0] > plain[0], "odd label shifted right");
        assertEquals(plain[1], odd[1], 1e-9);
    }

    @Test
    void crossingEdgeHopsOverTheOtherOne() {
        String out = svg("flowchart TB\n  A & B--> C & D");
        assertTrue(out.contains("L178,97 A6,6 0 0 1 190,97"), out);
        assertEquals(1, out.split(" A6,6 ", -1).length - 1);
    }

    @Test
    void edgesWithoutCrossingHaveNoHop() {
        assertFalse(svg("flowchart TB\n  A --> B\n  A --> C").contains(" A6,6 "));
    }

    private static void assertViewBox(String source, double dx, double dRight) {
        Flowchart chart = FlowchartParser.parse(source);
        io.github.k4md4m.mermaid4j.internal.layout.Layout layout = NaiveLayout.layout(chart);
        double[] v = viewBox(FlowchartSvg.render(chart, layout));
        assertEquals(layout.x() - 8 + dx, v[0], 1e-9, "x");
        assertEquals(layout.width() + 16 - dx + dRight, v[2], 1e-9, "width");
        assertEquals(layout.x() - 8 + dx + v[2], layout.x() + layout.width() + 8 + dRight, 1e-9, "right");
    }

    @Test
    void lonelyDiamondShiftsLeftAndRightEdges() {
        assertViewBox("flowchart LR\n    a{x}", 0.5, 0.5);
    }

    @Test
    void diamondAtOnlyTheLeftEdgeMovesOnlyTheLeftEdge() {
        assertViewBox("flowchart LR\n    a{x} --> b[y]", 0.5, 0);
    }

    @Test
    void diamondAtOnlyTheRightEdgeMovesOnlyTheRightEdge() {
        assertViewBox("flowchart LR\n    a[x] --> b{y}", 0, 0.5);
    }

    @Test
    void diamondInTheMiddleLeavesTheViewBoxAlone() {
        assertViewBox("flowchart LR\n    a[x] --> b{y} --> c[z]", 0, 0);
    }

    @Test
    void metadataLabelHasMarkdownNodeLabelClass() throws Exception {
        Document doc = parse(svg("flowchart LR\n    a@{ shape: rect, label: \"Meta\" } --> b[Plain]"));
        assertEquals(1, withClass(doc, "span", "markdown-node-label").size());
        assertEquals("Meta", withClass(doc, "span", "markdown-node-label").get(0).getTextContent());
    }

    @Test
    void backtickMarkdownLabelHasClassAndPlainLabelDoesNot() throws Exception {
        Document doc = parse(svg("flowchart LR\n    a[\"`md`\"] --> b[Plain] --> c[\"str\"]"));
        List<Element> marked = withClass(doc, "span", "markdown-node-label");
        assertEquals(1, marked.size());
        assertEquals("md", marked.get(0).getTextContent());
        assertEquals(3, withClass(doc, "span", "nodeLabel").size());
    }

    @Test
    void metadataLabelIsMarkdownInTextRowsToo() throws Exception {
        Document doc = parse(svg("---\nconfig:\n  htmlLabels: false\n---\nflowchart LR\n  a[**x**]\n  b@{ label: \"**x**\" }"));
        List<Element> words = withClass(doc, "tspan", "text-inner-tspan");
        assertEquals("normal", words.get(0).getAttribute("font-weight"));
        assertEquals("bold", words.get(1).getAttribute("font-weight"));
    }

    @Test
    void windowTextLabelsSitBelowTheBandWithoutHtmlLabels() throws Exception {
        String head = "---\nconfig:\n  htmlLabels: false\n---\nflowchart LR\n  A";
        double[] plain = labelXy(head + "[Some label]");
        // As with HTML labels, the text box is centred in the body below the band: half the band lower.
        assertArrayEquals(new double[] {plain[0], plain[1] + 9},
                labelXy(head + "@{ shape: browser, label: \"Some label\" }"), 1e-9);
        assertArrayEquals(new double[] {plain[0], plain[1] + 10},
                labelXy(head + "@{ shape: console, label: \"Some label\" }"), 1e-9);
    }

    private static final String SVG_LABELS = "---\nconfig:\n  htmlLabels: false\n---\nflowchart LR\n  ";

    @Test
    void svgNodeLabelIsCentred() throws Exception {
        assertEquals(0, labelXy(SVG_LABELS + "A[hello]")[0], 1e-9);
        assertEquals(-1, labelXy(SVG_LABELS + "A@{ shape: doc, label: \"Hi\" }")[0], 1e-9);
        assertEquals(5, labelXy(SVG_LABELS + "A@{ shape: win-pane, label: \"Ha\" }")[0], 1e-9);
        assertEquals(0, labelXy(SVG_LABELS + "A@{ icon: \"fa:user\", label: \"Me\" }")[0], 1e-9);
        String rule = "#my-svg .node .label text{text-anchor:middle;}";
        assertTrue(svg(SVG_LABELS + "A").contains(rule));
        assertFalse(svg("flowchart LR\n  A").contains(rule));
    }

    @Test
    void svgEdgeLabelIsCentred() throws Exception {
        Document doc = parse(svg(SVG_LABELS + "A -->|alpha beta| B"));
        Element label = withClass(doc, "g", "label").stream()
                .filter(g -> g.hasAttribute("data-id")).findFirst().orElseThrow();
        assertTrue(label.getAttribute("transform").startsWith("translate(0, -"), label.getAttribute("transform"));
    }

    @Test
    void svgLabelWrapsAtLayoutFontSize() throws Exception {
        Document doc = parse(svg(SVG_LABELS + "A[\"A long first line\"]"));
        assertEquals(1, withClass(doc, "tspan", "text-outer-tspan").size());
        // The classic look still wraps at 16 px, unlike Mermaid: that is a separate change.
        Document classic = parse(svg("---\nconfig:\n  htmlLabels: false\n  look: classic\n---\n"
                + "flowchart LR\n  A[\"A long first line\"]"));
        assertEquals(2, withClass(classic, "tspan", "text-outer-tspan").size());
    }

    private static Element node(Document doc, String id) {
        return withClass(doc, "g", "node").stream()
                .filter(g -> g.getAttribute("id").startsWith("my-svg-flowchart-" + id + "-"))
                .findFirst().orElseThrow();
    }

    private static String styleOf(Element node, String tag) {
        return ((Element) node.getElementsByTagName(tag).item(0)).getAttribute("style");
    }

    @Test
    void writesStyleStatementOnShapeAndLabel() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A --> B\n  style A fill:#f9f,stroke:#333,color:#fff"));
        assertEquals("fill:#f9f !important;stroke:#333 !important", styleOf(node(doc, "A"), "rect"));
        assertEquals("color:#fff !important", styleOf(node(doc, "A"), "span"));
        assertFalse(((Element) node(doc, "B").getElementsByTagName("rect").item(0)).hasAttribute("style"));
        assertFalse(((Element) node(doc, "B").getElementsByTagName("span").item(0)).hasAttribute("style"));
    }

    @Test
    void writesClassDefAndLetsInlineStyleWin() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A{a}:::c --> B:::c\n  classDef c fill:#f96,color:red\n"
                + "  style B fill:#000,color:blue"));
        assertEquals("fill:#f96 !important", styleOf(node(doc, "A"), "polygon"));
        assertEquals("color:red !important", styleOf(node(doc, "A"), "span"));
        assertEquals("fill:#000 !important", styleOf(node(doc, "B"), "rect"));
        assertEquals("color:blue !important", styleOf(node(doc, "B"), "span"));
    }

    @Test
    void writesStylesOnPathShapesAndKeepsBracesUnfilled() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A([a]) --> B@{ shape: braces }\n"
                + "  style A fill:red\n  style B fill:red,stroke:blue"));
        assertEquals("fill:red !important", styleOf(node(doc, "A"), "path"));
        NodeList paths = node(doc, "B").getElementsByTagName("path");
        assertEquals("fill:none;stroke:blue !important", ((Element) paths.item(1)).getAttribute("style"));
    }

    @Test
    void writesTextColorAsFillOnSvgTextLabel() throws Exception {
        Document doc = parse(svg("---\nconfig:\n  htmlLabels: false\n---\nflowchart LR\n  A\n  style A color:red"));
        assertEquals("fill:red !important", withClass(doc, "g", "label").get(0).getAttribute("style"));
    }

    private static double[] viewBox(String svg) {
        int i = svg.indexOf("viewBox=\"") + 9;
        String[] p = svg.substring(i, svg.indexOf('"', i)).split(" ");
        return new double[] {Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]),
            Double.parseDouble(p[3])};
    }

    @Test
    void usesReduxColorStylesheetWithoutTheme() {
        String svg = svg("flowchart LR\n  subgraph one\n    A\n  end\n  subgraph two\n    B\n  end");
        assertTrue(svg.contains("font-size:14px"), svg);
        assertTrue(svg.contains("#28253D"), svg);
        assertTrue(svg.contains("data-color-id=\"color-0\""), svg);
        assertTrue(svg.contains("id=\"my-svg-two\" data-look=\"neo\" data-color-id=\"color-1\""), svg);
    }

    @Test
    void usesDefaultThemeStylesheetAndConfiguredLook() {
        String svg = svg("---\nconfig:\n  theme: default\n  look: classic\n---\n"
                + "flowchart LR\n  subgraph one\n    A-->B\n  end");
        assertTrue(svg.contains("font-size:16px"), svg);
        assertTrue(svg.contains("#9370DB"), svg);
        assertFalse(svg.contains("data-color-id"), svg);
        assertFalse(svg.contains("data-look=\"neo\""), svg);
        assertTrue(svg.contains("data-look=\"classic\""), svg);
    }

    @Test
    void writesColoursOfNeutralForestAndDark() {
        // Node fill, node border, line, subgraph fill, subgraph border, subgraph title, text, label background.
        String[][] themes = {
            {"neutral", "#eee", "#999", "#666", "hsl(0,0%,98.92%)", "#707070", "#333", "#000000", "white"},
            {"forest", "#cde498", "#13540c", "#000000", "#cdffb2", "#6eaa49", "#333", "#000000", "#e8e8e8"},
            {"dark", "#1f2020", "#ccc", "lightgrey", "hsl(180,1.587%,28.353%)", "rgba(255,255,255,0.25)",
                "#F9FFFE", "#ccc", "hsl(0,0%,34.41%)"},
        };
        for (String[] t : themes) {
            String svg = svg("---\nconfig:\n  theme: " + t[0] + "\n---\nflowchart LR\n  subgraph one\n    A-->|x|B\n  end");
            for (String rule : List.of(
                    "font-size:16px;fill:" + t[7] + ";",
                    "fill:" + t[1] + ";stroke:" + t[2] + ";stroke-width:1px;",
                    ".flowchart-link{stroke:" + t[3] + ";",
                    ".marker{fill:" + t[3] + ";stroke:" + t[3] + ";}",
                    ".cluster rect{fill:" + t[4] + ";stroke:" + t[5] + ";",
                    ".cluster span{color:" + t[6] + ";}",
                    ".edgeLabel{color:" + t[7] + ";}",
                    ".edgeLabel p{background-color:" + t[8] + ";}")) {
                assertTrue(svg.contains(rule), t[0] + " " + rule);
            }
            assertTrue(svg.contains("trebuchet ms"), t[0]);
            assertFalse(svg.contains("data-color-id"), t[0]);
        }
    }

    @Test
    void keepsColoursOfThemeDefault() {
        String svg = svg("---\nconfig:\n  theme: default\n---\nflowchart LR\n  subgraph one\n    A-->|x|B\n  end");
        assertTrue(svg.contains("fill:#ECECFF;stroke:#9370DB;stroke-width:1px;")
                && svg.contains(".cluster rect{fill:#ffffde;stroke:#aaaa33;")
                && svg.contains("background-color:rgba(232,232,232,0.8);"), svg);
    }

    @Test
    void marksCollapsedSubgraphWithItsColor() throws Exception {
        Document doc = parse(svg("flowchart LR\n  subgraph one\n    A\n  end\n  one@{ view: collapsed }"));
        assertEquals("color-0", withClass(doc, "g", "node").get(0).getAttribute("data-color-id"));
    }

    @Test
    void escapesLookFromConfiguration() throws Exception {
        Document doc = parse(svg("---\nconfig:\n  look: 'a\"><script>'\n---\nflowchart LR\n  A"));
        assertEquals(0, doc.getElementsByTagName("script").getLength());
    }

    @Test
    void writesLinkStyleOnThatEdgeAndItsArrowHeadOnly() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A-->|x|B\n  B-->C\n  linkStyle 0 stroke:#00f,stroke-width:4px,color:red"));
        List<Element> paths = withClass(doc, "path", "flowchart-link");
        assertEquals("stroke:#00f !important;stroke-width:4px !important", paths.get(0).getAttribute("style"));
        assertFalse(paths.get(1).hasAttribute("style"));
        assertTrue(paths.get(0).getAttribute("marker-end").endsWith("__00f)"));
        assertFalse(paths.get(1).getAttribute("marker-end").contains("00f"));
        assertEquals(13, doc.getElementsByTagName("marker").getLength());
        assertEquals("color:red !important", withClass(doc, "span", "edgeLabel").get(0).getAttribute("style"));
    }

    @Test
    void namesArrowHeadOfFunctionColourWithSafeId() throws Exception {
        Document doc = parse(svg("flowchart LR\n  A-->B\n  linkStyle 0 stroke:rgb(0 0 255)"));
        Element path = withClass(doc, "path", "flowchart-link").get(0);
        assertTrue(path.getAttribute("marker-end").endsWith("_rgb_0_0_255_)"));
    }

    private static String path(Document doc, String id) {
        return withClass(doc, "path", "flowchart-link").stream()
                .filter(e -> id.equals(e.getAttribute("data-id"))).findFirst().orElseThrow().getAttribute("d");
    }

    @Test
    void roundsBendsAndStopsShortOfTheArrowHead() throws Exception {
        Document doc = parse(Mermaid.render("flowchart TB\nA-->B\nA-->C"));
        assertEquals("M162,57 L162,69.929 Q162,77 154.929,77 L95.071,77 Q88,77 88,84.071 L88,93",
                path(doc, "L_A_B_0"));
    }

    @Test
    void curvesDagreEdgesAndShortensOnlyUnderArrowHeads() throws Exception {
        String source = "%%{init: {\"layout\":\"dagre\"}}%%\nflowchart TB\nA-->B\nA---C\nA--oD";
        Document doc = parse(Mermaid.render(source));
        List<Double> gaps = new ArrayList<>();
        for (Element e : withClass(doc, "path", "flowchart-link")) {
            String d = e.getAttribute("d");
            assertTrue(d.contains(" C"), d);
            String json = new String(Base64.getDecoder().decode(e.getAttribute("data-points")),
                    StandardCharsets.UTF_8);
            String[] last = json.substring(json.lastIndexOf("{\"x\":") + 5, json.length() - 2).split(",\"y\":");
            String[] end = d.substring(d.lastIndexOf('L') + 1).split(",");
            gaps.add(Math.hypot(Double.parseDouble(last[0]) - Double.parseDouble(end[0]),
                    Double.parseDouble(last[1]) - Double.parseDouble(end[1])));
        }
        assertEquals(4, gaps.get(0), 0.01);
        assertEquals(0, gaps.get(1), 0.01);
        assertEquals(0, gaps.get(2), 0.01);
    }

    @Test
    void edgeCurveAppliesToDagreOnly() throws Exception {
        String chart = "flowchart LR\nA e1@--> B\nA --> C\n";
        String curve = "e1@{ curve: linear }";
        String dagre = "---\nconfig:\n  layout: dagre\n---\n";
        Document doc = parse(Mermaid.render(dagre + chart + curve));
        assertFalse(path(doc, "e1").contains("C"), path(doc, "e1"));
        assertTrue(path(doc, "L_A_C_0").contains("C"), path(doc, "L_A_C_0"));
        assertEquals(path(parse(Mermaid.render(chart)), "e1"), path(parse(Mermaid.render(chart + curve)), "e1"));
    }

    @Test
    void diagramCurveAppliesToDagreOnly() throws Exception {
        String linear = "---\nconfig:\n  layout: dagre\n  flowchart:\n    curve: linear\n---\n";
        String chart = "flowchart LR\nA e1@--> B\nA --> C\n";
        Document doc = parse(Mermaid.render(linear + chart));
        assertFalse(path(doc, "e1").contains("C"), path(doc, "e1"));
        assertFalse(path(doc, "L_A_C_0").contains("C"), path(doc, "L_A_C_0"));
        Document own = parse(Mermaid.render(linear + chart + "e1@{ curve: basis }"));
        assertTrue(path(own, "e1").contains("C"), path(own, "e1"));
        assertFalse(path(own, "L_A_C_0").contains("C"), path(own, "L_A_C_0"));
        String elk = "---\nconfig:\n  flowchart:\n    curve: linear\n---\n";
        assertEquals(Mermaid.render(chart), Mermaid.render(elk + chart));
    }

    private static String themed(String theme) {
        return Mermaid.render("---\nconfig:\n  theme: " + theme + "\n---\nflowchart LR\n  subgraph s\n    A\n  end");
    }

    @Test
    void reduxThemesWriteNoSubgraphColourIds() {
        assertFalse(themed("redux").contains("data-color-id"));
        assertFalse(themed("redux-dark").contains("data-color-id"));
        assertTrue(themed("redux-color").contains("data-color-id"));
    }

    @Test
    void reduxDarkWritesItsStylesheetColours() {
        String svg = themed("redux-dark");
        assertTrue(svg.contains(".node rect,#my-svg .node circle,#my-svg .node polygon,#my-svg .node path{fill:#111113;stroke:#FFFFFF;"));
        assertTrue(svg.contains(".cluster rect{fill:#1E1A2E;stroke:#BDBCCC;"));
    }

    private static final String TWO_SUBGRAPHS = """
            ---
            config:
              theme: redux-dark-color
            ---
            flowchart LR
            subgraph s [Title]
            A -->|x| B
            end
            subgraph u [Two]
            C
            end
            """;

    private static String colorIdOf(Document doc, String id) {
        NodeList groups = doc.getElementsByTagName("g");
        for (int i = 0; i < groups.getLength(); i++) {
            Element g = (Element) groups.item(i);
            if (("my-svg-" + id).equals(g.getAttribute("id"))) {
                return g.getAttribute("data-color-id");
            }
        }
        throw new AssertionError("no group " + id);
    }

    private static String css(Document doc) {
        return doc.getElementsByTagName("style").item(0).getTextContent();
    }

    @Test
    void reduxDarkColorColoursSubgraphBordersOnDarkBoxes() throws Exception {
        Document doc = parse(Mermaid.render(TWO_SUBGRAPHS));
        String css = css(doc);
        assertTrue(css.contains(".node path{fill:#111113;stroke:#FFFFFF;"), css);
        assertTrue(css.contains(".cluster rect{fill:#1E1A2E;stroke:#BDBCCC;"), css);
        assertTrue(css.contains("[data-color-id=\"color-0\"].cluster rect,"), css);
        assertFalse(css.contains("#FDF4FF"), css);
        assertEquals("color-0", colorIdOf(doc, "s"));
        assertEquals("color-1", colorIdOf(doc, "u"));
        assertTrue(Mermaid.renderPng(TWO_SUBGRAPHS).length > 0);
    }

    @Test
    void reduxDarkColorNumbersCollapsedSubgraph() throws Exception {
        Document doc = parse(svg(TWO_SUBGRAPHS + "u@{ view: collapsed }\n"));
        assertEquals("color-1", colorIdOf(doc, "u"));
    }

    @Test
    void colourRulesLeaveReduxDarkAndReduxColorAlone() throws Exception {
        assertFalse(themed("redux-dark").contains("data-color-id"));
        String color = css(parse(themed("redux-color")));
        assertTrue(color.contains("[data-color-id=\"color-0\"].node .collapsed-group{stroke:#E879F9;fill:#FDF4FF;}"),
                color);
    }

    private static final String DOUBLE_CIRCLE_CHART = "flowchart TB\nA[Hello] --> B{{Hex}}\nB-->C(((dbl)))\n";

    @Test
    void drawsClassicHexagonAndDoubleCircle() throws Exception {
        Document doc = parse(Mermaid.render(
                "---\nconfig:\n  look: classic\n  theme: default\n  layout: dagre\n---\n" + DOUBLE_CIRCLE_CHART));
        String[] pairs = withClass(doc, "polygon", "label-container").get(0).getAttribute("points").split(" ");
        double width = Double.parseDouble(pairs[3].split(",")[0]);
        assertEquals(77.25, width, 0.5);
        assertEquals(67.5, Double.parseDouble(pairs[2].split(",")[0]), 0.5);
        assertEquals(36.06, Double.parseDouble(withClass(doc, "circle", "outer-circle").get(0).getAttribute("r")), 0.5);
        assertEquals(31.06, Double.parseDouble(withClass(doc, "circle", "inner-circle").get(0).getAttribute("r")), 0.5);
        assertEquals(281.1, viewBox(Mermaid.render(
                "---\nconfig:\n  look: classic\n  theme: default\n  layout: dagre\n---\n" + DOUBLE_CIRCLE_CHART))[3], 0.5);
    }

    @Test
    void defaultLayoutKeepsTheNeoHexagonAndDoubleCircle() throws Exception {
        String source = "---\nconfig:\n  look: classic\n---\n" + DOUBLE_CIRCLE_CHART;
        assertFalse(NaiveLayout.classicSized(FlowchartParser.parse(source)));
        Document doc = parse(Mermaid.render(source));
        double outer = Double.parseDouble(withClass(doc, "circle", "outer-circle").get(0).getAttribute("r"));
        assertEquals(12, outer - Double.parseDouble(withClass(doc, "circle", "inner-circle").get(0).getAttribute("r")), 0.01);
        String[] pairs = withClass(doc, "polygon", "label-container").get(0).getAttribute("points").split(" ");
        double height = 2 * Math.abs(Double.parseDouble(pairs[1].split(",")[1]));
        double depth = Double.parseDouble(pairs[1].split(",")[0]) - Double.parseDouble(pairs[0].split(",")[0]);
        assertEquals(height / 3.5, depth, 0.01);
    }
}
