// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

class FlowchartSvgTest {

    @Test
    void writesRootWithViewBoxAndGroupOrder() throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        Document doc = f.newDocumentBuilder()
                .parse(new ByteArrayInputStream(FlowchartSvg.render(12, 12, 152, 45).getBytes(StandardCharsets.UTF_8)));
        Element svg = doc.getDocumentElement();
        assertEquals("my-svg", svg.getAttribute("id"));
        assertEquals("4 4 168 61", svg.getAttribute("viewBox"));
        assertTrue(svg.getAttribute("style").startsWith("max-width: 168px;"));
        assertEquals(12, doc.getElementsByTagName("marker").getLength());

        Element root = (Element) doc.getElementsByTagName("g").item(1);
        assertEquals("root", root.getAttribute("class"));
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
}
