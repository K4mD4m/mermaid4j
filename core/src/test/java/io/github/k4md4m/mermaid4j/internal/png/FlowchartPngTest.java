// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.internal.layout.ClusterBox;
import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.NaiveLayout;
import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.render.BucketGeometry;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import io.github.k4md4m.mermaid4j.internal.render.ViewBox;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class FlowchartPngTest {

    @Test
    void tinyDashArrayDoesNotExhaustTheHeap() {
        for (String style : List.of("style A stroke-dasharray:0.001", "classDef default stroke-dasharray:0.001")) {
            assertTimeoutPreemptively(Duration.ofSeconds(5),
                    () -> assertTrue(Mermaid.renderPng("flowchart LR\nA-->B\n" + style).length > 0), style);
        }
    }

    @Test
    void longDashedSubgraphOutlineDoesNotExhaustTheHeap() {
        String text = "flowchart LR\nsubgraph S\n" + hugeNodes(500) + "end\nclassDef d stroke-dasharray:0.5\nclass S d";
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertTrue(Mermaid.renderPng(text).length > 0));
    }

    @Test
    void manyLongDashedEdgesShareOneBudget() {
        StringBuilder text = new StringBuilder("flowchart LR\n").append(hugeNodes(100))
                .append("classDef d stroke-dasharray:0.5\n");
        for (int i = 0; i < 400; i++) {
            text.append("n0 e").append(i).append("@--> n99\nclass e").append(i).append(" d\n");
        }
        assertTimeoutPreemptively(Duration.ofSeconds(20),
                () -> assertTrue(Mermaid.renderPng(text.toString()).length > 0));
    }

    /** A chain of the largest image nodes, whose outlines and edges are very long in diagram units. */
    private static String hugeNodes(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append('n').append(i).append("@{ img: \"x\", w: 10000, h: 10000 }\n");
        }
        for (int i = 1; i < count; i++) {
            text.append('n').append(i - 1).append("-->n").append(i).append('\n');
        }
        return text.toString();
    }

    @Test
    void drawScaleLeavesRoomForTheBodyMargin() {
        ViewBox box = new ViewBox(0, 0, 192.466, 82);
        assertEquals((193 - 8) / 192.466, FlowchartPng.drawScale(box, 193), 1e-12);
        assertEquals(1, FlowchartPng.drawScale(new ViewBox(0, 0, 5, 5), 5), 1e-12);
        assertEquals((784 - 8) / 1568.0, FlowchartPng.drawScale(new ViewBox(0, 0, 1568, 400), 784), 1e-12);
    }

    @Test
    void canvasSizeKeepsNarrowDiagrams() {
        assertArrayEquals(new int[] {168, 115}, FlowchartPng.canvasSize(new ViewBox(4, -50, 168, 115)));
    }

    @Test
    void canvasSizeRoundsUpFractions() {
        assertArrayEquals(new int[] {193, 82}, FlowchartPng.canvasSize(new ViewBox(4, 4, 192.466, 82)));
    }

    @Test
    void canvasSizeScalesWideDiagramsTo784() {
        int[] size = FlowchartPng.canvasSize(new ViewBox(0, 0, 1568, 400));
        assertEquals(784, size[0]);
        assertEquals(200, size[1]);
    }

    @Test
    void canvasSizeTruncatesToSixtyFourthsBeforeRounding() {
        // 100.001 is 6400.064 sixty-fourths, which truncates to exactly 100.
        assertEquals(100, FlowchartPng.canvasSize(new ViewBox(0, 0, 100.001, 10))[0]);
        assertEquals(101, FlowchartPng.canvasSize(new ViewBox(0, 0, 100.02, 10))[0]);
    }

    @Test
    void canvasSizeIsAtLeastOnePixel() {
        assertArrayEquals(new int[] {1, 1}, FlowchartPng.canvasSize(new ViewBox(0, 0, 0, 0.001)));
    }

    @Test
    void diagramPaddingSetsTheCanvasSize() throws IOException {
        byte[] png = Mermaid.renderPng(
                "---\nconfig:\n  flowchart:\n    diagramPadding: 40\n---\nflowchart LR\n A[One] --> B[Two]");
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertEquals(424, image.getWidth());
        assertEquals(125, image.getHeight());
    }

    private static final int WHITE = 0xFFFFFF;

    private record Rendered(BufferedImage image, ViewBox box, Layout layout) {
        int rgb(double x, double y) {
            // The drawing fills (width - 8) / width of the canvas, from its top-left corner.
            double k = FlowchartPng.drawScale(box, image.getWidth());
            return image.getRGB((int) Math.floor((x - box.x()) * k), (int) Math.floor((y - box.y()) * k)) & 0xFFFFFF;
        }
    }

    private static Rendered render(String source) throws IOException {
        Flowchart chart = FlowchartParser.parse(source);
        Layout layout = NaiveLayout.layout(chart);
        byte[] png = FlowchartPng.render(chart, layout, 10_000_000);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        return new Rendered(image, ViewBox.of(chart, layout), layout);
    }

    private static int channel(int rgb, int shift) {
        return (rgb >> shift) & 0xFF;
    }

    @Test
    void bracesStayUnfilledWithAFillStyle() throws IOException {
        for (String shape : List.of("brace", "brace-r", "braces")) {
            BufferedImage image = render("flowchart LR\n  A@{ shape: " + shape + ", label: \"Note\" }\n"
                    + "  style A fill:#ff0000,stroke:#0000ff").image();
            int red = 0;
            int blue = 0;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int rgb = image.getRGB(x, y);
                    if (channel(rgb, 16) > 200 && channel(rgb, 8) < 100 && channel(rgb, 0) < 100) {
                        red++;
                    } else if (channel(rgb, 0) > 200 && channel(rgb, 16) < 100 && channel(rgb, 8) < 100) {
                        blue++;
                    }
                }
            }
            assertEquals(0, red, shape);
            assertTrue(blue > 0, shape);
        }
    }

    @Test
    void fillsMediaLabelBackgroundWithoutVerticalPadding() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ icon: \"fa:user\", form: \"square\", label: \"User Icon\", "
                + "pos: \"t\", h: 60 }");
        NodeBox box = r.layout().nodes().get(0);
        double x = box.cx() - box.labelWidth() / 2;
        double top = box.cy() - box.height() / 2;
        double bottom = top + box.labelHeight();
        assertEquals(0xCCCCCC, r.rgb(x, top + 1.5));
        assertEquals(0xCCCCCC, r.rgb(x, bottom - 1.5));
        assertEquals(WHITE, r.rgb(x, top - 1.5));
        assertEquals(WHITE, r.rgb(x, bottom + 1.5));
    }

    @Test
    void doesNotPadWrappedMediaLabelPastWrapWidth() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ icon: \"fa:user\", form: \"square\", "
                + "label: \"My example image label\", pos: \"t\", h: 60 }");
        NodeBox box = r.layout().nodes().get(0);
        double y = box.cy() - box.height() / 2 + 1.5;
        assertEquals(0xCCCCCC, r.rgb(box.cx() - 58.5, y));
        assertEquals(WHITE, r.rgb(box.cx() - 61.5, y));
    }

    @Test
    void drawsNodeFillAndStroke() throws IOException {
        Rendered r = render("flowchart TD\n  A[Box]");
        NodeBox n = r.layout().nodes().get(0);
        double left = n.cx() - n.width() / 2;
        double right = n.cx() + n.width() / 2;
        double bottom = n.cy() + n.height() / 2;
        // The 2px stroke covers at least one pixel of the left edge completely.
        boolean stroked = false;
        for (int dx = -2; dx <= 2; dx++) {
            stroked |= r.rgb(left + dx, n.cy()) == 0x28253D;
        }
        assertTrue(stroked, "left edge has the stroke colour");
        assertEquals(WHITE, r.rgb(n.cx(), n.cy()), "inside is white");
        // The shadow is moved 4px right and down and drawn below the fill: it shows right of the node
        // as a faint grey, but not on the node itself.
        int shadow = r.rgb(right + 3, n.cy());
        assertEquals(240, channel(shadow, 16), 2);
        assertEquals(WHITE, r.rgb(right - 4, bottom - 4), "the fill covers the shadow");
        assertEquals(WHITE, r.rgb(left - 3, n.cy()), "no shadow on the left");
    }

    @Test
    void drawsClusterBox() throws IOException {
        Rendered r = render("flowchart TD\n  subgraph S\n    A\n  end");
        ClusterBox c = r.layout().clusters().get(0);
        // The first subgraph takes the first palette pair: fill #FDF4FF, stroke #E879F9.
        assertEquals(0xFDF4FF, r.rgb(c.x() + 6, c.y() + c.height() / 2), "box fill");
        assertEquals(WHITE, r.rgb(c.x() - 4, c.y() + c.height() / 2), "outside the box");
        int darkest = 255;
        for (int dx = -1; dx <= 1; dx++) {
            darkest = Math.min(darkest, channel(r.rgb(c.x() + dx, c.y() + c.height() / 2), 8));
        }
        assertTrue(darkest < 0xC8, "left border has the stroke colour, green channel " + darkest);
    }

    @Test
    void neoClusterBoxCastsShadow() throws IOException {
        Rendered r = render("flowchart TD\n  subgraph S\n    A\n  end");
        ClusterBox c = r.layout().clusters().get(0);
        int shadow = r.rgb(c.x() + c.width() + 3, c.y() + c.height() / 2);
        assertTrue(channel(shadow, 16) < 0xFF && channel(shadow, 16) >= 0xE8, "grey right of the box " + Integer.toHexString(shadow));
    }

    @Test
    void classicClusterBoxHasNoShadow() throws IOException {
        Rendered r = render("---\nconfig:\n  look: classic\n---\nflowchart TD\n  subgraph S\n    A\n  end");
        ClusterBox c = r.layout().clusters().get(0);
        assertEquals(WHITE, r.rgb(c.x() + c.width() + 3, c.y() + c.height() / 2));
    }

    private static final String DEFAULT_CLASSIC = "---\nconfig:\n  theme: default\n  look: classic\n---\n";

    /** A wide stroke keeps the theme colour and covers whole pixels. */
    private static final String WIDE = "  classDef wide stroke-width:6px\n";

    @Test
    void paintsNodesInThemeColours() throws IOException {
        String[] themes = {"neutral", "forest", "dark", "default"};
        int[] fills = {0xEEEEEE, 0xCDE498, 0x1F2020, 0xECECFF};
        for (int i = 0; i < themes.length; i++) {
            Rendered r = render("---\nconfig:\n  theme: " + themes[i] + "\n---\nflowchart TD\n  A[Box]");
            NodeBox n = r.layout().nodes().get(0);
            assertEquals(fills[i], r.rgb(n.cx() + n.width() / 2 - 6, n.cy()), themes[i]);
        }
    }

    @Test
    void defaultThemePaintsNodeAndSubgraphColours() throws IOException {
        Rendered r = render(DEFAULT_CLASSIC + "flowchart TD\n  subgraph S\n    A\n  end\n  subgraph T\n    B\n  end\n"
                + WIDE + "  class A,B,S,T wide");
        for (ClusterBox c : r.layout().clusters()) {
            assertEquals(0xFFFFDE, r.rgb(c.x() + 10, c.y() + c.height() / 2), "subgraph fill");
            assertEquals(0xAAAA33, r.rgb(c.x(), c.y() + c.height() / 2), "subgraph stroke");
        }
        for (NodeBox n : r.layout().nodes()) {
            double right = n.cx() + n.width() / 2;
            assertEquals(0xECECFF, r.rgb(right - 6, n.cy()), "node fill");
            assertEquals(0x9370DB, r.rgb(n.cx() - n.width() / 2, n.cy()), "node stroke");
            assertEquals(0xFFFFDE, r.rgb(right + 5, n.cy()), "no shadow");
        }
    }

    @Test
    void defaultThemePaintsEdgeColourAndTranslucentLabelBackground() throws IOException {
        Rendered r = render(DEFAULT_CLASSIC + "flowchart TD\n  subgraph S\n    A e1@-->|a long label| B\n  end\n"
                + WIDE + "  class e1 wide");
        var route = r.layout().edges().get(0);
        var from = route.points().get(0);
        assertEquals(0x333333, r.rgb(from.x(), from.y() + 6));
        int background = r.rgb(route.label().x() - route.labelWidth() / 2 + 1,
                route.label().y() - route.labelHeight() / 2 + 1);
        assertEquals(235, channel(background, 16), 1);
        assertEquals(235, channel(background, 8), 1);
        assertEquals(232, channel(background, 0), 1);
    }

    @Test
    void defaultThemeEdgeIsOnePixelWide() throws IOException {
        Rendered r = render(DEFAULT_CLASSIC + "flowchart TD\n  A --- B");
        var from = r.layout().edges().get(0).points().get(0);
        assertEquals(WHITE, r.rgb(from.x() + 1.6, from.y() + 6));
        assertEquals(WHITE, r.rgb(from.x() - 1.6, from.y() + 6));
    }

    @Test
    void styleFillWinsOverDefaultTheme() throws IOException {
        Rendered r = render(DEFAULT_CLASSIC + "flowchart TD\n  A\n  style A fill:#ff0000");
        NodeBox n = r.layout().nodes().get(0);
        assertEquals(0xFF0000, r.rgb(n.cx() + n.width() / 2 - 4, n.cy()));
    }

    @Test
    void classDefDefaultFillsNodesUnlessTheirOwnClassSetsOne() throws IOException {
        Rendered r = render("flowchart TD\n  A\n  B:::blue\n  classDef default fill:#f9f\n"
                + "  classDef blue fill:#0000ff");
        NodeBox a = r.layout().nodes().get(0);
        NodeBox b = r.layout().nodes().get(1);
        assertEquals(0xFF99FF, r.rgb(a.cx() + a.width() / 2 - 4, a.cy()));
        assertEquals(0x0000FF, r.rgb(b.cx() + b.width() / 2 - 4, b.cy()));
    }

    @Test
    void chartWithoutThemeKeepsWhiteNodeFill() throws IOException {
        Rendered r = render("---\nconfig:\n  look: classic\n---\nflowchart TD\n  A");
        NodeBox n = r.layout().nodes().get(0);
        assertEquals(WHITE, r.rgb(n.cx() + n.width() / 2 - 4, n.cy()));
    }

    @Test
    void drawsStraightEdge() throws IOException {
        Rendered r = render("flowchart TD\n  A --- B");
        var route = r.layout().edges().get(0);
        var from = route.points().get(0);
        var to = route.points().get(route.points().size() - 1);
        double x = (from.x() + to.x()) / 2;
        double y = (from.y() + to.y()) / 2;
        int rgb = r.rgb(x, y);
        // The 2px line is black on the pixel row or column it covers, whichever way it runs.
        int darkest = 255;
        for (int d = -1; d <= 1; d++) {
            darkest = Math.min(darkest, Math.min(channel(r.rgb(x + d, y), 8), channel(r.rgb(x, y + d), 8)));
        }
        assertTrue(darkest < 0x20, "edge midpoint is black, got " + Integer.toHexString(rgb));
    }

    @Test
    void drawsArrowHead() throws IOException {
        Rendered r = render("flowchart TD\n  A --> B");
        var route = r.layout().edges().get(0);
        var end = route.points().get(route.points().size() - 1);
        var before = route.points().get(route.points().size() - 2);
        double len = Math.hypot(end.x() - before.x(), end.y() - before.y());
        double ux = (end.x() - before.x()) / len;
        double uy = (end.y() - before.y()) / len;
        // The line stops 4 units short of the border and the head's tip sits there; 8 units behind the tip
        // the head is about 9 wide and black on both sides of the line, where the line (2 wide) is not.
        double bx = end.x() - ux * 12;
        double by = end.y() - uy * 12;
        double sx = -uy * 2.5;
        double sy = ux * 2.5;
        assertTrue(channel(r.rgb(bx + sx, by + sy), 8) < 0x40, "head covers one side");
        assertTrue(channel(r.rgb(bx - sx, by - sy), 8) < 0x40, "head covers the other side");
        // Far from the tip the line is thin: the same offset is background.
        double fx = end.x() - ux * 30;
        double fy = end.y() - uy * 30;
        assertEquals(WHITE, r.rgb(fx + sx, fy + sy), "no head far from the tip");
    }

    @Test
    void invisibleEdgeLeavesBackground() throws IOException {
        Rendered r = render("flowchart TD\n  A ~~~ B");
        var route = r.layout().edges().get(0);
        var from = route.points().get(0);
        var to = route.points().get(route.points().size() - 1);
        assertEquals(WHITE, r.rgb((from.x() + to.x()) / 2, (from.y() + to.y()) / 2));
    }

    @Test
    void textShapeHasNoFrameFillOrShadow() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ shape: text, label: \"Hi\" }");
        NodeBox n = r.layout().nodes().get(0);
        double left = n.cx() - n.width() / 2;
        double right = n.cx() + n.width() / 2;
        double bottom = n.cy() + n.height() / 2;
        for (int d = -2; d <= 2; d++) {
            assertEquals(WHITE, r.rgb(left + d, n.cy()), "left border stays white");
            assertEquals(WHITE, r.rgb(right + d, n.cy()), "right border stays white");
            assertEquals(WHITE, r.rgb(n.cx(), bottom + d), "bottom border stays white");
        }
    }

    @Test
    void cloudLeavesTheCornersOfItsBoxWhite() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ shape: cloud, label: \"Cloud text\" }");
        NodeBox n = r.layout().nodes().get(0);
        double dx = n.width() / 2 - 2;
        double dy = n.height() / 2 - 2;
        assertEquals(WHITE, r.rgb(n.cx() - dx, n.cy() - dy));
        assertEquals(WHITE, r.rgb(n.cx() + dx, n.cy() - dy));
        assertEquals(WHITE, r.rgb(n.cx() - dx, n.cy() + dy));
        assertEquals(WHITE, r.rgb(n.cx() + dx, n.cy() + dy));
    }

    private static boolean isInk(int rgb) {
        return channel(rgb, 16) < 0xB0 && channel(rgb, 8) < 0xB0 && channel(rgb, 0) < 0xB0;
    }

    @Test
    void labelInkStaysInsideLabelBox() throws IOException {
        Rendered r = render("flowchart TD\n  A[Hello world, Gypsy]");
        NodeBox n = r.layout().nodes().get(0);
        double left = n.cx() - n.labelWidth() / 2;
        double right = n.cx() + n.labelWidth() / 2;
        double top = n.cy() - n.labelHeight() / 2;
        double bottom = n.cy() + n.labelHeight() / 2;
        double minX = Double.MAX_VALUE;
        double maxX = -1;
        double minY = Double.MAX_VALUE;
        double maxY = -1;
        // Scan the inside of the node, clear of its 2px stroke.
        for (double y = n.cy() - n.height() / 2 + 3; y < n.cy() + n.height() / 2 - 3; y++) {
            for (double x = n.cx() - n.width() / 2 + 3; x < n.cx() + n.width() / 2 - 3; x++) {
                if (isInk(r.rgb(x, y))) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        assertTrue(maxX >= 0, "the label is drawn");
        assertTrue(minX >= left - 1 && maxX <= right + 1, "ink x " + minX + ".." + maxX + " in " + left + ".." + right);
        assertTrue(minY >= top - 1 && maxY <= bottom + 1, "ink y " + minY + ".." + maxY + " in " + top + ".." + bottom);
        assertTrue(maxX - minX > n.labelWidth() / 2, "the text spans most of the label box");
    }

    @Test
    void drawsEdgeLabelOnItsBackground() throws IOException {
        Rendered r = render("flowchart TD\n  A -->|yes| B");
        var route = r.layout().edges().get(0);
        double left = route.label().x() - route.labelWidth() / 2;
        double top = route.label().y() - route.labelHeight() / 2;
        boolean ink = false;
        for (double y = top; y < top + route.labelHeight(); y++) {
            for (double x = left; x < left + route.labelWidth(); x++) {
                ink |= isInk(r.rgb(x, y));
            }
        }
        assertTrue(ink, "the edge label text is drawn");
    }

    @Test
    void drawsDiagramTitleAboveTheLayout() throws IOException {
        Rendered r = render("---\ntitle: Node\n---\nflowchart TD\n  A");
        double baseline = r.layout().y() - ViewBox.TITLE_OFFSET;
        boolean ink = false;
        for (double y = baseline - 16; y <= baseline + 1; y++) {
            for (double x = r.layout().x(); x < r.layout().x() + r.layout().width(); x++) {
                ink |= isInk(r.rgb(x, y));
            }
        }
        assertTrue(ink, "the title is drawn on its baseline");
    }

    @Test
    void titleBaselineMatchesSvgText() throws IOException {
        // Same document as corpus docs-001, whose reference PNG has the title ink centre 18.80 px from the top.
        Rendered r = render("---\ntitle: Node\n---\nflowchart LR\n    id");
        double sum = 0;
        double moment = 0;
        for (int y = 0; y < 30; y++) {
            for (int x = 0; x < r.image().getWidth(); x++) {
                int rgb = r.image().getRGB(x, y);
                double ink = 255 - ((rgb >> 16 & 0xFF) + (rgb >> 8 & 0xFF) + (rgb & 0xFF)) / 3.0;
                sum += ink;
                moment += ink * (y + 0.5);
            }
        }
        assertEquals(18.80, moment / sum, 0.05);
    }

    /** Bounding box {minX, maxX, minY, maxY} of the ink in a rectangle of diagram coordinates, or null. */
    private static double[] inkIn(Rendered r, double x0, double y0, double x1, double y1) {
        double[] b = {Double.MAX_VALUE, -1, Double.MAX_VALUE, -1};
        for (double y = Math.floor(y0); y < y1; y++) {
            for (double x = Math.floor(x0); x < x1; x++) {
                if (isInk(r.rgb(x, y))) {
                    b[0] = Math.min(b[0], x);
                    b[1] = Math.max(b[1], x);
                    b[2] = Math.min(b[2], y);
                    b[3] = Math.max(b[3], y);
                }
            }
        }
        return b[1] < 0 ? null : b;
    }

    private static void assertInside(double[] ink, double left, double top, double right, double bottom) {
        assertTrue(ink != null, "the label is drawn");
        String where = Arrays.toString(ink) + " in " + left + ".." + right + ", " + top + ".." + bottom;
        assertTrue(ink[0] >= left - 1 && ink[1] <= right + 1 && ink[2] >= top - 1 && ink[3] <= bottom + 1, where);
    }

    @Test
    void clusterTitleInkStaysInsideTitleBox() throws IOException {
        Rendered r = render("flowchart TD\n  subgraph S[Group title]\n    A\n  end");
        ClusterBox c = r.layout().clusters().get(0);
        double left = c.x() + (c.width() - c.titleWidth()) / 2;
        double[] ink = inkIn(r, c.x() + 2, c.y() + 2, c.x() + c.width() - 2, c.y() + c.titleHeight() + 2);
        assertInside(ink, left, c.y(), left + c.titleWidth(), c.y() + c.titleHeight());
        assertTrue(ink[1] - ink[0] > c.titleWidth() / 2, "the title spans most of its box");
    }

    @Test
    void collapsedGroupTitleSitsAboveTheIndicatorRow() throws IOException {
        Rendered r = render("flowchart TD\n  subgraph one [Group title]\n    A --> B\n  end\n  one@{ view: collapsed }");
        NodeBox n = r.layout().nodes().stream().filter(b -> b.id().equals("one")).findFirst().orElseThrow();
        double shift = -(8 + 20) / 2.0;
        double cy = n.cy() + shift;
        double[] ink = inkIn(r, n.cx() - n.width() / 2 + 3, n.cy() - n.height() / 2 + 3,
                n.cx() + n.width() / 2 - 3, n.cy() + n.height() / 2 - 3);
        assertInside(ink, n.cx() - n.labelWidth() / 2, cy - n.labelHeight() / 2, n.cx() + n.labelWidth() / 2,
                cy + n.labelHeight() / 2);
    }

    @Test
    void collapsedGroupIsPaintedWithPaletteColoursAndIndicatorDots() throws IOException {
        Rendered r = render("flowchart TD\n  subgraph one [Group title]\n    A --> B\n  end\n  one@{ view: collapsed }");
        NodeBox n = r.layout().nodes().stream().filter(b -> b.id().equals("one")).findFirst().orElseThrow();
        double dotY = n.cy() - (8 + 20) / 2.0 + n.labelHeight() / 2 + 8 + 10;
        assertEquals(0xE879F9, r.rgb(n.cx(), dotY), "centre dot");
        assertEquals(0xE879F9, r.rgb(n.cx() - 10, dotY), "left dot");
        assertEquals(0xFDF4FF, r.rgb(n.cx() - 20, dotY), "box fill between the dots");
    }

    @Test
    void iconNodeDrawsPlaceholderSquare() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ icon: \"fa:user\", label: \"User\", pos: \"b\", h: 60 }");
        NodeBox n = r.layout().nodes().get(0);
        double pictureY = n.cy() + ShapeOutline.mediaShift(n.labelHeight(), false);
        assertEquals(0x087EBF, r.rgb(n.cx() + 14, pictureY), "placeholder beside the question mark");
        assertEquals(0x087EBF, r.rgb(n.cx() + 24, pictureY + 24), "placeholder corner area");
        assertEquals(0x087EBF, r.rgb(n.cx(), pictureY - 25), "placeholder above the question mark");
        assertEquals(0xFFFFFF, r.rgb(n.cx() + 33, pictureY), "white frame outside the placeholder");
    }

    @Test
    void iconPlaceholderQuestionMarkHasTheReferenceExtents() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ icon: \"fa:user\", label: \"User\", pos: \"b\", h: 60 }");
        NodeBox n = r.layout().nodes().get(0);
        double k = FlowchartPng.drawScale(r.box(), r.image().getWidth());
        double cx = (n.cx() - r.box().x()) * k;
        double cy = (n.cy() + ShapeOutline.mediaShift(n.labelHeight(), false) - r.box().y()) * k;
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = 0;
        int bottom = 0;
        // The scan stays inside the 60x60 placeholder, where only the question mark is lighter than the blue.
        for (int y = (int) Math.ceil(cy - 29 * k); y < (int) (cy + 29 * k); y++) {
            for (int x = (int) Math.ceil(cx - 29 * k); x < (int) (cx + 29 * k); x++) {
                if (channel(r.image().getRGB(x, y), 16) >= 128) {
                    left = Math.min(left, x);
                    top = Math.min(top, y);
                    right = Math.max(right, x + 1);
                    bottom = Math.max(bottom, y + 1);
                }
            }
        }
        assertEquals(cx - 11.8 * k, left, 1, "left");
        assertEquals(cy - 16.6 * k, top, 1, "top");
        assertEquals(cx + 12.5 * k, right, 1, "right");
        assertEquals(cy + 18.5 * k, bottom, 1, "baseline");
    }

    @Test
    void iconLabelSitsBelowThePicture() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ icon: \"fa:user\", label: \"User\", pos: \"b\", h: 60 }");
        NodeBox n = r.layout().nodes().get(0);
        double top = n.cy() + n.height() / 2 - n.labelHeight();
        double[] ink = inkIn(r, n.cx() - n.width() / 2 + 3, top + 1, n.cx() + n.width() / 2 - 3,
                n.cy() + n.height() / 2 - 1);
        assertInside(ink, n.cx() - n.labelWidth() / 2, top, n.cx() + n.labelWidth() / 2, n.cy() + n.height() / 2);
    }

    @Test
    void imageLabelSitsAboveThePicture() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ img: \"https://example.com/x.png\", label: \"Photo\", pos: \"t\", "
                + "h: 60, w: 60 }");
        NodeBox n = r.layout().nodes().get(0);
        double top = n.cy() - n.height() / 2;
        double[] ink = inkIn(r, n.cx() - n.width() / 2 + 3, top + 1, n.cx() + n.width() / 2 - 3,
                top + n.labelHeight());
        assertInside(ink, n.cx() - n.labelWidth() / 2, top, n.cx() + n.labelWidth() / 2, top + n.labelHeight());
    }

    @Test
    void wrappedNodeLabelFillsSeveralRowsInsideTheLabelBox() throws IOException {
        Rendered r = render("flowchart TD\n  A[one two three four five six seven eight nine ten eleven twelve]");
        NodeBox n = r.layout().nodes().get(0);
        assertTrue(n.labelHeight() >= 63, "at least three rows, got " + n.labelHeight());
        double[] ink = inkIn(r, n.cx() - n.width() / 2 + 3, n.cy() - n.height() / 2 + 3,
                n.cx() + n.width() / 2 - 3, n.cy() + n.height() / 2 - 3);
        assertInside(ink, n.cx() - n.labelWidth() / 2, n.cy() - n.labelHeight() / 2, n.cx() + n.labelWidth() / 2,
                n.cy() + n.labelHeight() / 2);
        assertTrue(ink[3] - ink[2] > n.labelHeight() * 0.6, "ink covers the rows");
    }

    @Test
    void wrappedEdgeLabelStaysInsideItsBox() throws IOException {
        Rendered r = render("flowchart TD\n  A -->|alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu "
                + "nu xi omicron| B");
        var route = r.layout().edges().get(0);
        assertTrue(route.labelWidth() <= 200 && route.labelHeight() >= 42, "two or more rows");
        double[] ink = inkIn(r, route.label().x() - route.labelWidth() / 2 - 4,
                route.label().y() - route.labelHeight() / 2, route.label().x() + route.labelWidth() / 2 + 4,
                route.label().y() + route.labelHeight() / 2);
        assertInside(ink, route.label().x() - route.labelWidth() / 2, route.label().y() - route.labelHeight() / 2,
                route.label().x() + route.labelWidth() / 2, route.label().y() + route.labelHeight() / 2);
    }

    @Test
    void svgTextLabelsStayInsideTheirBox() throws IOException {
        Rendered r = render("---\nconfig:\n  htmlLabels: false\n---\nflowchart TD\n  A[first line<br>second line<br>third]");
        NodeBox n = r.layout().nodes().get(0);
        assertEquals(TextMeasurer.svgTextHeight(3, 14), n.labelHeight(), 0.01);
        double[] ink = inkIn(r, n.cx() - n.width() / 2 + 3, n.cy() - n.height() / 2 + 3,
                n.cx() + n.width() / 2 - 3, n.cy() + n.height() / 2 - 3);
        assertInside(ink, n.cx() - n.labelWidth() / 2, n.cy() - n.labelHeight() / 2, n.cx() + n.labelWidth() / 2,
                n.cy() + n.labelHeight() / 2);
    }

    @Test
    void classDefFillIsPainted() throws IOException {
        Rendered r = render("flowchart TD\n  A[Box]\n  classDef hot fill:#ff0000,stroke:#0000ff\n  class A hot");
        NodeBox n = r.layout().nodes().get(0);
        int fill = r.rgb(n.cx() + n.width() / 2 - 6, n.cy() - n.height() / 2 + 6);
        assertEquals(0xFF0000, fill);
        assertEquals(0x0000FF, r.rgb(n.cx() - n.width() / 2 + 0.25, n.cy()));
    }

    @Test
    void inlineStyleOverridesClassDef() throws IOException {
        Rendered r = render("flowchart TD\n  A[Box]\n  classDef hot fill:#ff0000\n  class A hot\n"
                + "  style A fill:#00ff00");
        NodeBox n = r.layout().nodes().get(0);
        assertEquals(0x00FF00, r.rgb(n.cx() + n.width() / 2 - 6, n.cy() - n.height() / 2 + 6));
    }

    @Test
    void inlineStyleOverridesImportantClassDef() throws IOException {
        BufferedImage image = render("flowchart LR\nA:::k\nclassDef k fill:#ff0000 !important\n"
                + "style A fill:#00ff00").image();
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        assertTrue(Arrays.stream(pixels).anyMatch(p -> (p & 0xFFFFFF) == 0x00FF00));
        assertTrue(Arrays.stream(pixels).noneMatch(p -> (p & 0xFFFFFF) == 0xFF0000));
    }

    @Test
    void strokesOnlyTheShapesTheReferenceDrawsAsTwoPaths() {
        assertTrue(FlowchartPng.strokedTwice(NodeShape.STADIUM));
        assertTrue(FlowchartPng.strokedTwice(NodeShape.STACKED_DOCUMENT));
        assertFalse(FlowchartPng.strokedTwice(NodeShape.RECT));
        assertFalse(FlowchartPng.strokedTwice(NodeShape.CYLINDER));
        assertFalse(FlowchartPng.strokedTwice(NodeShape.DIAMOND));
    }

    private static int inkWidth(String source) throws IOException {
        Rendered r = render(source);
        NodeBox n = r.layout().nodes().get(0);
        int min = Integer.MAX_VALUE;
        int max = -1;
        for (int y = (int) (n.cy() - 8); y <= n.cy() + 8; y++) {
            for (int x = (int) (n.cx() - n.width() / 2 + 3); x < n.cx() + n.width() / 2 - 3; x++) {
                if (isInk(r.rgb(x, y))) {
                    min = Math.min(min, x);
                    max = Math.max(max, x);
                }
            }
        }
        return max - min;
    }

    @Test
    void markdownNodeLabelPaintsWithoutMarkers() throws IOException {
        int markdown = inkWidth("flowchart TD\n  A[\"`**cat**`\"]");
        int plain = inkWidth("flowchart TD\n  A[\"**cat**\"]");
        // Four asterisks are left out, so the bold word is clearly narrower than the text with its markers.
        assertTrue(markdown < plain - 8, "markdown " + markdown + " plain " + plain);
    }

    private static int inkPixels(String source) throws IOException {
        Rendered r = render(source);
        NodeBox n = r.layout().nodes().get(0);
        int count = 0;
        for (int y = (int) (n.cy() - 8); y <= n.cy() + 8; y++) {
            for (int x = (int) (n.cx() - n.width() / 2 + 3); x < n.cx() + n.width() / 2 - 3; x++) {
                if (isInk(r.rgb(x, y))) {
                    count++;
                }
            }
        }
        return count;
    }

    @Test
    void markdownNodeLabelIsBold() throws IOException {
        int bold = inkPixels("flowchart TD\n  A[\"`**cat**`\"]");
        int regular = inkPixels("flowchart TD\n  A[\"`cat`\"]");
        assertTrue(bold > regular, "bold " + bold + " regular " + regular);
    }

    private static int titleInkWidth(String title) throws IOException {
        Rendered r = render("flowchart TD\n  subgraph S[\"" + title + "\"]\n    A[\"a long member label here\"]\n  end");
        ClusterBox c = r.layout().clusters().get(0);
        int min = Integer.MAX_VALUE;
        int max = -1;
        for (int y = (int) (c.y() + 2); y < c.y() + c.titleHeight() - 2; y++) {
            for (int x = (int) (c.x() + 3); x < c.x() + c.width() - 3; x++) {
                if (isInk(r.rgb(x, y))) {
                    min = Math.min(min, x);
                    max = Math.max(max, x);
                }
            }
        }
        return max - min;
    }

    @Test
    void markdownSubgraphTitlePaintsWithoutMarkers() throws IOException {
        int markdown = titleInkWidth("`**Two**`");
        int plain = titleInkWidth("**Two**");
        assertTrue(markdown < plain - 8, "markdown " + markdown + " plain " + plain);
    }

    @Test
    void drawsLinkStyleStrokeOnTheEdge() throws IOException {
        Rendered r = render("flowchart LR\n  A-->B\n  linkStyle 0 stroke:#00f,stroke-width:4px");
        boolean blue = false;
        for (int x = 0; x < r.image().getWidth(); x++) {
            for (int y = 0; y < r.image().getHeight(); y++) {
                blue |= (r.image().getRGB(x, y) & 0xFFFFFF) == 0x0000FF;
            }
        }
        assertTrue(blue);
    }

    @Test
    void leavesThePixelRightOfTheFolderTabWhite() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ shape: folder, label: F }\n  style A fill:#ff0000");
        NodeBox box = r.layout().nodes().get(0);
        double right = box.cx() + box.width() / 2 - 4;
        double top = box.cy() - box.height() / 2;
        assertEquals(WHITE, r.rgb(right, top + 4));
        assertEquals(0xFF0000, r.rgb(right, top + 14));
    }

    @Test
    void personHeadCoversTheTopOfTheBody() throws IOException {
        Rendered r = render("flowchart TD\n  A@{ shape: person, label: P }\n"
                + "  style A fill:#ff0000,stroke:#0000ff,stroke-width:4px");
        NodeBox box = r.layout().nodes().get(0);
        double top = box.cy() - box.height() / 2;
        assertEquals(0xFF0000, r.rgb(box.cx(), top + 20));
        // the body starts 59.7 below the top; under the head its border is hidden, beside the head it shows
        assertEquals(0xFF0000, r.rgb(box.cx(), top + 59.685));
        assertEquals(0x0000FF, r.rgb(box.cx() + 40, top + 59.685));
    }

    @Test
    void bucketHasARimAndAnOpenBoxCorner() throws IOException {
        Rendered r = render(DEFAULT_CLASSIC + "flowchart TD\n  A@{ shape: bucket, label: \"x\" }\n"
                + "  style A fill:#ff0000,stroke:#ff0000");
        NodeBox box = r.layout().nodes().get(0);
        double left = box.cx() - box.width() / 2;
        double top = box.cy() - box.height() / 2;
        assertEquals(0xFFFFFF, r.rgb(left + 2, top + 2));
        assertEquals(0xFF0000, r.rgb(box.cx(), box.cy()));
        // the near half of the rim crosses the fill, two rim radii below the top of the drawn outline
        int rim = r.rgb(box.cx(), BucketGeometry.rim(box.width(), box.height()).getMaxY() + box.cy() - 0.25);
        assertNotEquals(0xFF0000, rim);
    }

    @Test
    void windowDetailsKeepTheBorderColourUnderUserStyles() throws IOException {
        for (String shape : List.of("browser", "console")) {
            Rendered r = render(DEFAULT_CLASSIC + "flowchart TD\n  A@{ shape: " + shape + ", label: \"x\" }\n"
                    + "  style A fill:#ffffff,stroke:#000000");
            NodeBox a = r.layout().nodes().get(0);
            double left = a.cx() - a.width() / 2;
            double top = a.cy() - a.height() / 2;
            // The browser's bar line, or the area of the console prompt.
            double[] area = shape.equals("browser")
                    ? new double[] {a.cx(), top + 17, a.cx() + 1, top + 19}
                    : new double[] {left + 12, top + 5, left + 28, top + 19};
            boolean found = false;
            for (double y = area[1]; y <= area[3]; y += 0.5) {
                for (double x = area[0]; x <= area[2]; x += 0.5) {
                    int rgb = r.rgb(x, y);
                    // The default theme border is a purple, #9370DB.
                    found |= channel(rgb, 0) > channel(rgb, 16) + 20 && channel(rgb, 16) > channel(rgb, 8) + 10;
                }
            }
            assertTrue(found, shape);
        }
    }

    @Test
    void reduxPaintsOneSubgraphColourAndTheNodeFill() throws IOException {
        Rendered r = render("---\nconfig:\n  theme: redux\n---\nflowchart TD\n  subgraph S\n    A\n  end");
        ClusterBox c = r.layout().clusters().get(0);
        NodeBox n = r.layout().nodes().get(0);
        assertEquals(0xF9F9FB, r.rgb(c.x() + 6, c.y() + c.height() / 2));
        assertEquals(0xFFFFFF, r.rgb(n.cx() + n.width() / 2 - 6, n.cy()));
    }

    @Test
    void reduxDarkPaintsDarkBoxesWithoutShadow() throws IOException {
        Rendered r = render("---\nconfig:\n  theme: redux-dark\n---\nflowchart TD\n  subgraph S\n    A\n  end\n  B");
        ClusterBox c = r.layout().clusters().get(0);
        NodeBox a = r.layout().nodes().get(0);
        NodeBox b = r.layout().nodes().get(1);
        assertEquals(0x1E1A2E, r.rgb(c.x() + 6, c.y() + c.height() / 2));
        assertEquals(0x111113, r.rgb(a.cx() + a.width() / 2 - 6, a.cy()));
        assertEquals(WHITE, r.rgb(b.cx(), b.cy() + b.height() / 2 + 3));
    }

    @Test
    void styledRadiusRoundsTheCornersOfARectangle() throws IOException {
        String source = DEFAULT_CLASSIC + "flowchart TD\n  A\n  style A fill:#ff0000,stroke:#ff0000";
        assertEquals(0xFF0000, nodeCorner(render(source), 2));
        assertEquals(WHITE, nodeCorner(render(source + ",rx:20,ry:20"), 2));
    }

    @Test
    void styledRadiusZeroSquaresTheCornersOfARoundNode() throws IOException {
        String source = DEFAULT_CLASSIC + "flowchart TD\n  A(x)\n  style A fill:#ff0000,stroke:#ff0000";
        assertEquals(WHITE, nodeCorner(render(source), 0.5));
        assertEquals(0xFF0000, nodeCorner(render(source + ",rx:0,ry:0"), 0.5));
    }

    @Test
    void styledRadiusRoundsTheCornersOfASubgraphFrame() throws IOException {
        String source = DEFAULT_CLASSIC + "flowchart TD\n  subgraph S\n    A\n  end\n"
                + "  style S fill:#ff0000,stroke:#ff0000";
        for (String radius : List.of("", ",rx:20,ry:20")) {
            Rendered r = render(source + radius);
            ClusterBox c = r.layout().clusters().get(0);
            assertEquals(radius.isEmpty() ? 0xFF0000 : WHITE, r.rgb(c.x() + 2, c.y() + 2), radius);
        }
    }

    /** The colour just inside the top left corner of the box of the first node. */
    private static int nodeCorner(Rendered r, double inset) {
        NodeBox box = r.layout().nodes().get(0);
        return r.rgb(box.cx() - box.width() / 2 + inset, box.cy() - box.height() / 2 + inset);
    }
}
