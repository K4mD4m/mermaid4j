// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class MermaidTest {

    @Test
    void rejectsNullDefinition() {
        assertThrows(NullPointerException.class, () -> Mermaid.render(null));
    }

    @Test
    void rendersFlowchartWithNodeAndEdge() {
        String svg = Mermaid.render("flowchart LR\n  A[Start] --> B[End]");
        assertTrue(svg.startsWith("<svg id=\"my-svg\""));
        assertTrue(svg.contains("id=\"my-svg-flowchart-A-0\""));
        assertTrue(svg.contains("id=\"my-svg-flowchart-B-1\""));
        assertTrue(svg.contains("data-id=\"L_A_B_0\""));
        assertTrue(svg.contains(">Start</p>"));
        assertFalse(svg.contains("<script"));
    }

    @Test
    void blankEdgeLabelsTakeNoSpace() {
        String svg = Mermaid.render("flowchart TB\nA-->|\" \"|B\nA--\" \"-->C");

        assertFalse(svg.contains("class=\"edgeLabel\""));
        assertArrayEquals(viewBoxSize(Mermaid.render("flowchart TB\nA-->B\nA-->C")), viewBoxSize(svg));
    }

    @Test
    void frontMatterSpacingMatchesInitDirective() {
        String body = "flowchart TD\n  A --> B\n  A --> C\n";
        String frontMatter = "---\nconfig:\n  layout: dagre\n  flowchart:\n    nodeSpacing: 200\n"
                + "    rankSpacing: 200\n---\n";
        String directive = "%%{init: {'layout': 'dagre', 'flowchart': {'nodeSpacing': 200, 'rankSpacing': 200}}}%%\n";

        assertEquals(Mermaid.render(directive + body), Mermaid.render(frontMatter + body));
    }

    @Test
    void rejectsInvalidDiagram() {
        assertThrows(MermaidSyntaxException.class, () -> Mermaid.render("this is not a diagram"));
        assertThrows(IllegalArgumentException.class, () -> Mermaid.render(""));
    }

    @Test
    @Timeout(value = 10, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void rendersSubgraphsThatContainEachOther() {
        String nested = "flowchart TB\nn0\nsubgraph S0\nsubgraph 2\nsubgraph S0\nend\nend\nend\n";
        String mutual = "flowchart TB\nsubgraph c\nd-->x\nsubgraph S1\nc-->x\nend\nend\ne-->d\n";
        for (String source : new String[] {nested, mutual}) {
            assertTrue(Mermaid.render(source).startsWith("<svg"));
            assertTrue(Mermaid.render("---\nconfig:\n  layout: dagre\n---\n" + source).startsWith("<svg"));
        }
    }

    private static BufferedImage decode(byte[] png) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(png));
    }

    private static double[] viewBoxSize(String svg) {
        Matcher m = Pattern.compile("viewBox=\"\\S+ \\S+ (\\S+) (\\S+)\"").matcher(svg);
        assertTrue(m.find());
        return new double[] {Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
    }

    @Test
    void sizeMatchesViewBox() throws IOException {
        String definition = "flowchart LR\n  A[Start] --> B[End]";
        double[] box = viewBoxSize(Mermaid.render(definition));
        BufferedImage image = decode(Mermaid.renderPng(definition));
        assertEquals(Math.ceil(box[0]), image.getWidth());
        assertEquals(Math.ceil(box[1]), image.getHeight());
        assertEquals(0xFFFFFF, image.getRGB(0, 0) & 0xFFFFFF);
    }

    @Test
    void drawsTheBaseTheme() throws IOException {
        String definition = "%%{init: {'theme':'base'}}%%\nflowchart LR\n  A[One] -->|yes| B(Two)\n  B --> C{Three}";
        String svg = Mermaid.render(definition);
        assertTrue(svg.contains("#my-svg .node path{fill:#fff4dd;stroke:hsl(40.588,60%,83.333%);stroke-width:1px;}"));
        double[] origin = numbers(svg, "viewBox=\"(\\S+) (\\S+) ");
        double[] centre = numbers(svg, "id=\"my-svg-flowchart-A-\\d+\"[^>]*transform=\"translate\\(([^,]+), ([^)]+)\\)");
        BufferedImage image = decode(Mermaid.renderPng(definition));
        assertEquals(Math.ceil(viewBoxSize(svg)[0]), image.getWidth());
        int y = (int) (centre[1] - origin[1]);
        int x = (int) (centre[0] - origin[0]);
        // Node A is at the left edge, so the pixels up to its centre belong to it or to the white margin.
        boolean filled = false;
        for (int i = 0; i < x; i++) {
            filled |= (image.getRGB(i, y) & 0xFFFFFF) == 0xfff4dd;
        }
        assertTrue(filled);
    }

    @Test
    void wideDiagramIsScaledTo784() throws IOException {
        StringBuilder sb = new StringBuilder("flowchart LR\n  N0[Node zero]");
        for (int i = 1; i < 12; i++) {
            sb.append(" --> N").append(i).append("[Node number ").append(i).append(']');
        }
        String definition = sb.toString();
        double[] box = viewBoxSize(Mermaid.render(definition));
        assertTrue(box[0] > 784);
        BufferedImage image = decode(Mermaid.renderPng(definition));
        assertEquals(784, image.getWidth());
        assertEquals((int) Math.ceil(Math.floor(box[1] * 784 / box[0] * 64) / 64), image.getHeight());
    }

    @Test
    void reportsLayoutLimitFromBothRenderMethods() {
        StringBuilder definition = new StringBuilder("---\nconfig:\n  layout: dagre\n---\nflowchart TB\n");
        for (int i = 0; i < 100; i++) {
            definition.append('n').append(i).append("-->n").append(i + 1).append('\n');
        }
        for (int i = 0; i < 300; i++) {
            definition.append("n0-->n100\n");
        }

        MermaidLimitException e = assertThrows(MermaidLimitException.class,
                () -> Mermaid.render(definition.toString()));

        assertEquals("layout dummy nodes", e.limit());
        assertThrows(MermaidLimitException.class, () -> Mermaid.renderPng(definition.toString()));
    }

    @Test
    void pixelLimitThrows() {
        RenderOptions options = RenderOptions.defaults().withMaxPngPixels(100);
        MermaidLimitException e = assertThrows(MermaidLimitException.class,
                () -> Mermaid.renderPng("flowchart LR\n  A --> B", options));
        assertEquals("png pixels", e.limit());
        assertEquals(100, e.maximum());
        assertTrue(e.found() > 100);
    }

    @Test
    void pixelLimitAtExactSizeIsAccepted() throws IOException {
        String definition = "flowchart LR\n  A --> B";
        BufferedImage image = decode(Mermaid.renderPng(definition));
        int pixels = image.getWidth() * image.getHeight();
        decode(Mermaid.renderPng(definition, RenderOptions.defaults().withMaxPngPixels(pixels)));
        assertThrows(MermaidLimitException.class,
                () -> Mermaid.renderPng(definition, RenderOptions.defaults().withMaxPngPixels(pixels - 1)));
    }

    @Test
    void renderPngRejectsInvalidInput() {
        assertThrows(NullPointerException.class, () -> Mermaid.renderPng(null));
        assertThrows(MermaidSyntaxException.class, () -> Mermaid.renderPng("this is not a diagram"));
    }

    @Test
    @Timeout(value = 3, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void unlimitedWidthIsLinear() {
        String text = "ab ".repeat(16_000).strip();
        String node = Mermaid.render("flowchart LR\n  A[\"" + text + "\"]");
        assertTrue(node.contains(text));
        String subgraph = Mermaid.render("%%{init: {\"htmlLabels\": false}}%%\nflowchart LR\n"
                + "  subgraph S [\"" + text + "\"]\n    A\n  end");
        assertEquals(16_000, Pattern.compile(">\\s?ab</tspan>").matcher(subgraph).results().count());
    }

    @Test
    void readsMalformedLineBreakTagsInLabels() {
        String definition = "flowchart TB\nA[one</br>two]-->B[\"`x</br>y`\"]\nA-->|p</br>q|B";
        String svg = Mermaid.render(definition);
        assertFalse(svg.contains("&lt;/br"), svg);
        double[] expected = viewBoxSize(Mermaid.render(definition.replace("</br>", "<br>")));
        double[] box = viewBoxSize(svg);
        assertEquals(expected[0], box[0]);
        assertEquals(expected[1], box[1]);
    }

    @Test
    void hidesFormattingTagsInNodeEdgeAndSubgraphLabels() {
        String chart = "flowchart TB\nsubgraph S [\"<b>Group</b>\"]\n"
                + "A[\"<b>Order service</b><br/><i>Spring Boot application</i>\"]"
                + " -->|<b>calls</b>| B[<b>raw</b> text]\n"
                + "B -->|<b></b>| C[\"<i></i>\"]\nend\nsubgraph T [\"`<b>marked</b>`\"]\nD\nend";
        for (String source : new String[] {chart, "%%{init: {\"htmlLabels\": false}}%%\n" + chart}) {
            String svg = Mermaid.render(source);
            assertFalse(svg.contains("&lt;b&gt;"), svg);
            assertFalse(svg.contains("&lt;i&gt;"), svg);
            assertTrue(svg.contains("Order"), svg);
            assertTrue(Mermaid.renderPng(source).length > 0);
        }
    }

    @Test
    void renderPngHidesFormattingTagsInMarkdownSubgraphTitles() {
        String chart = "flowchart TB\nsubgraph S [\"`%s`\"]\nA\nend";
        assertArrayEquals(Mermaid.renderPng(String.format(chart, "marked")),
                Mermaid.renderPng(String.format(chart, "<b>marked</b>")));
    }

    @Test
    void keepsLongSubgraphTitlesInsideFrameAndViewBox() {
        String title = "This is a very long subgraph title which is far wider than its only node inside the box";
        String sub = "subgraph S [" + title + "]\n";
        for (String source : new String[] {"flowchart TB\n" + sub + "A\nend",
                "flowchart LR\n" + sub + "A-->B\nend",
                "flowchart TB\nsubgraph O\n" + sub + "A\nend\nend"}) {
            String svg = Mermaid.render(source);
            double[] view = numbers(svg, "viewBox=\"(\\S+) \\S+ (\\S+) ");
            double[] frame = numbers(svg, "id=\"my-svg-S\"[^>]*><rect[^>]*? x=\"([^\"]+)\"[^>]*? width=\"([^\"]+)\"");
            double[] label = numbers(svg, "class=\"cluster-label\" transform=\"translate\\(([^,]+), [^>]*>"
                    + "<foreignObject width=\"([^\"]+)\"[^>]*>(?:(?!</foreignObject>).)*far wider");
            assertTrue(label[0] >= frame[0] && label[0] + label[1] <= frame[0] + frame[1], source);
            assertTrue(label[0] >= view[0] && label[0] + label[1] <= view[0] + view[1], source);
        }
    }

    @Test
    void acceptsLeadingByteOrderMark() {
        for (String source : new String[] {"flowchart TD\n  A --> B\n",
            "---\ntitle: T\n---\nflowchart TD\n  A --> B\n"}) {
            assertEquals(Mermaid.render(source), Mermaid.render("\uFEFF" + source));
            assertArrayEquals(Mermaid.renderPng(source), Mermaid.renderPng("\uFEFF" + source));
        }
    }

    @Test
    void byteOrderMarkDoesNotCountTowardsTextSize() {
        String source = "flowchart TD\n  A --> B\n";
        RenderOptions options = RenderOptions.defaults().withMaxTextSize(source.length());
        assertEquals(Mermaid.render(source, options), Mermaid.render("\uFEFF" + source, options));
        assertThrows(MermaidLimitException.class, () -> Mermaid.render("\uFEFF\uFEFF" + source, options));
    }

    @Test
    void keepsByteOrderMarkInsideLabels() {
        String svg = Mermaid.render("\uFEFFflowchart TD\n  A[x\uFEFFy] --> B\n");
        assertTrue(svg.contains("x\uFEFFy"));
    }

    private static double[] numbers(String svg, String pattern) {
        Matcher m = Pattern.compile(pattern).matcher(svg);
        assertTrue(m.find(), pattern);
        return new double[] {Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
    }
}
