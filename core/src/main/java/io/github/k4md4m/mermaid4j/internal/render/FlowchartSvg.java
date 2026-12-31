// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static io.github.k4md4m.mermaid4j.internal.render.SvgWriter.num;
import static io.github.k4md4m.mermaid4j.internal.render.SvgWriter.styled;

import io.github.k4md4m.mermaid4j.internal.layout.ClusterBox;
import io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute;
import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.MediaBox;
import io.github.k4md4m.mermaid4j.internal.layout.NaiveLayout;
import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.layout.Point;
import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeLink;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.model.Stroke;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.MarkdownRows;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Writes a laid-out flowchart as an SVG document with the structure Mermaid produces. */
public final class FlowchartSvg {

    private static final String SVG_ID = "my-svg";
    private static final String MARKER_PREFIX = SVG_ID + "_flowchart-v2-";
    private static final String ARROW_PATH = "arrowMarkerPath";
    private static final String XHTML = "http://www.w3.org/1999/xhtml";
    private static final double PADDING = 8;
    private static final double COLLAPSED_SEPARATOR_GAP = 8;
    private static final double COLLAPSED_INDICATOR_ROW = 20;
    private static final double TITLE_OFFSET = ViewBox.TITLE_OFFSET;
    private static final double NODE_WRAP_WIDTH = 120;
    private static final double EDGE_WRAP_WIDTH = 200;
    private static final double FONT_SIZE = 14;
    private static final double CLASSIC_FONT_SIZE = 16;
    private static final int MAX_URL_LENGTH = 2048;
    private static final Set<String> LINK_TARGETS = Set.of("_blank", "_self", "_parent", "_top");
    private FlowchartSvg() {}

    /**
     * Renders a flowchart.
     *
     * @param chart the parsed flowchart
     * @param layout the layout of {@code chart}: node boxes in node order, cluster boxes in subgraph order
     * @return the SVG document
     */
    public static String render(Flowchart chart, Layout layout) {
        ViewBox box = ViewBox.of(chart, layout);
        double vw = box.width();
        String viewBox = num(box.x()) + " " + num(box.y()) + " " + num(vw) + " " + num(box.height());
        SvgWriter w = new SvgWriter();
        w.start(
                "svg",
                "id", SVG_ID,
                "width", "100%",
                "xmlns", "http://www.w3.org/2000/svg",
                "xmlns:xlink", "http://www.w3.org/1999/xlink",
                "class", "flowchart",
                "style", "max-width: " + maxWidth(vw) + "px; background-color: white;",
                "viewBox", viewBox,
                "role", "graphics-document document",
                "aria-roledescription", "flowchart-v2");
        w.start("style").text(style(theme(chart), chart.config().htmlLabels())).end();
        w.start("g");
        markers(w, chart);
        w.start("g", "class", "root");
        clusters(w, chart, layout);
        edges(w, chart, layout);
        edgeLabels(w, chart, layout);
        nodes(w, chart, layout);
        w.end().end();
        chart.title().ifPresent(t -> title(w, t, layout));
        w.end();
        return w.finish();
    }

    private static FlowchartTheme theme(Flowchart chart) {
        return FlowchartTheme.of(chart.config().theme());
    }

    /** Returns the stylesheet of a theme. Fonts are named, never embedded. */
    private static String style(FlowchartTheme theme, boolean htmlLabels) {
        boolean classic = theme.defaultStyle();
        String font = classic ? "\"trebuchet ms\",verdana,arial,sans-serif" : "\"Recursive Variable\",arial,sans-serif";
        String fontSize = classic ? "16px" : "14px";
        String text = theme.text().css();
        String title = theme.clusterTitle().css();
        String line = theme.line().css();
        String nodeFill = theme.nodeFill().css();
        String nodeStroke = theme.nodeBorder().css();
        String width = classic ? "1px" : "2px";
        String clusterFill = theme.clusterFill().css();
        String clusterStroke = theme.clusterBorder().css();
        String labelBackground = theme.labelBackground().css();
        String css = String.join("",
                "#my-svg{font-family:" + font + ";font-size:" + fontSize + ";fill:" + text + ";}",
                "#my-svg p{margin:0;}",
                "#my-svg .node rect,#my-svg .node circle,#my-svg .node polygon,#my-svg .node path{",
                "fill:" + nodeFill + ";stroke:" + nodeStroke + ";stroke-width:" + width + ";}",
                "#my-svg .cluster rect{fill:" + clusterFill + ";stroke:" + clusterStroke + ";stroke-width:1px;}",
                "#my-svg .node .collapsed-group{fill:" + clusterFill + ";stroke:" + clusterStroke + ";}",
                "#my-svg .node .collapsed-separator{stroke:" + clusterStroke + ";stroke-width:0.75px;}",
                "#my-svg .node .collapsed-indicator{fill:" + clusterStroke + ";stroke:none;opacity:0.6;}",
                "#my-svg .flowchart-link{stroke:" + line + ";fill:none;}",
                "#my-svg .edge-thickness-normal{stroke-width:" + width + ";}",
                "#my-svg .edge-thickness-thick{stroke-width:3.5px;}",
                "#my-svg .edge-pattern-dotted{stroke-dasharray:2;}",
                "#my-svg .edge-thickness-invisible{stroke-width:0;fill:none;}",
                "#my-svg .marker{fill:" + line + ";stroke:" + line + ";}",
                "#my-svg .nodeLabel,#my-svg .edgeLabel{color:" + text + ";}",
                "#my-svg .cluster text{fill:" + title + ";}",
                "#my-svg .cluster span{color:" + title + ";}",
                "#my-svg .edgeLabel p{background-color:" + labelBackground + ";}",
                "#my-svg .flowchartTitleText{text-anchor:middle;font-size:18px;fill:" + theme.diagramTitle().css() + ";}");
        // SVG labels are placed by their middle; HTML labels by their corner.
        if (!htmlLabels) {
            css += "#my-svg .node .label text{text-anchor:middle;}";
        }
        if (theme.borderPalette()) {
            return css + ClusterPalette.strokeStyleRules(SVG_ID);
        }
        return theme.clusterPalette() ? css + ClusterPalette.styleRules(SVG_ID) : css;
    }

    private static void title(SvgWriter w, String title, Layout layout) {
        w.start("text", "class", "flowchartTitleText", "text-anchor", "middle",
                "x", num(layout.x() + layout.width() / 2), "y", num(layout.y() - TITLE_OFFSET)).text(title).end();
    }

    private static void clusters(SvgWriter w, Flowchart chart, Layout layout) {
        w.start("g", "class", "clusters");
        Map<String, Integer> colors = colorIndices(chart);
        // Outer subgraphs come first; the model lists a nested subgraph before its parent.
        for (int i = layout.clusters().size() - 1; i >= 0; i--) {
            ClusterBox c = layout.clusters().get(i);
            FlowSubgraph sub = subgraph(chart, c.id());
            InlineStyle style = InlineStyle.of(chart.classDefs(), sub);
            String classes = sub.classes().isEmpty() ? "cluster" : "cluster " + String.join(" ", sub.classes());
            w.start("g", colored(colors, c.id(),
                    "class", classes, "id", SVG_ID + "-" + c.id(), "data-look", chart.config().look()));
            w.empty("rect", styled(style.shape(),
                    "x", num(c.x()), "y", num(c.y()), "width", num(c.width()), "height", num(c.height())));
            w.start("g", "class", "cluster-label",
                    "transform", "translate(" + num(c.x() + (c.width() - c.titleWidth()) / 2) + ", " + num(c.y()) + ")");
            if (chart.config().htmlLabels()) {
                htmlLabel(w, c.titleWidth(), c.titleHeight(), "display: table-cell; white-space: nowrap; line-height: 1.5;",
                        "nodeLabel", style.label(), plain(sub.title()), sub.titleType() == LabelType.MARKDOWN, false);
            } else {
                textRows(w, plain(sub.title()), sub.titleType() == LabelType.MARKDOWN, false, Double.MAX_VALUE, FONT_SIZE,
                        style.svgLabel());
            }
            w.end().end();
        }
        w.end();
    }

    /** Returns the colour number of each subgraph; empty for a theme that has one subgraph colour. */
    private static Map<String, Integer> colorIndices(Flowchart chart) {
        FlowchartTheme theme = theme(chart);
        return theme.clusterPalette() || theme.borderPalette() ? ClusterPalette.indices(chart) : Map.of();
    }

    /** Returns the attributes with {@code data-color-id} added for a numbered subgraph. */
    private static String[] colored(Map<String, Integer> colors, String id, String... attrs) {
        Integer index = colors.get(id);
        if (index == null) {
            return attrs;
        }
        String[] all = Arrays.copyOf(attrs, attrs.length + 2);
        all[attrs.length] = "data-color-id";
        all[attrs.length + 1] = ClusterPalette.colorId(index);
        return all;
    }

    private static FlowSubgraph subgraph(Flowchart chart, String id) {
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (sub.id().equals(id)) {
                return sub;
            }
        }
        throw new IllegalStateException("no subgraph " + id);
    }

    private static void edges(SvgWriter w, Flowchart chart, Layout layout) {
        w.start("g", "class", "edges edgePaths");
        Map<Integer, List<EdgeHops.Hop>> hops = "dagre".equals(chart.config().layout())
                ? Map.of() : EdgeHops.find(layout.edges());
        int position = -1;
        for (EdgeRoute route : layout.edges()) {
            position++;
            FlowEdge e = chart.edges().get(route.index());
            boolean animated = e.animated(chart.classDefs());
            boolean plainMarkers = plainMarkers(chart, e);
            String color = InlineStyle.of(chart.classDefs(), e).declarations().get("stroke");
            List<String> attrs = new ArrayList<>(List.of(
                    "id", SVG_ID + "-" + e.id(),
                    "d", pathData(EdgePath.of(route.points(), e.startHead(), e.endHead(),
                            "dagre".equals(chart.config().layout()), e.metadata().getOrDefault("curve", chart.config().curve()),
                            hops.getOrDefault(position, List.of()))),
                    "class", edgeClasses(e, animated),
                    "data-edge", "true",
                    "data-et", "edge",
                    "data-id", e.id(),
                    "data-points", dataPoints(route.points()),
                    "data-look", chart.config().look()));
            marker(attrs, "marker-start", e.startHead(), "Start", plainMarkers, color);
            marker(attrs, "marker-end", e.endHead(), "End", plainMarkers, color);
            // Edges are never filled, as in the PNG output.
            w.empty("path", styled(InlineStyle.of(chart.classDefs(), e).outline(), attrs.toArray(new String[0])));
        }
        w.end();
    }

    // The classic look and animated edges use markers without the extra margin.
    private static boolean plainMarkers(Flowchart chart, FlowEdge e) {
        return e.animated(chart.classDefs()) || "classic".equals(chart.config().look());
    }

    private static String edgeClasses(FlowEdge e, boolean animated) {
        String thickness = switch (e.stroke()) {
            case THICK -> "thick";
            case INVISIBLE -> "invisible";
            default -> "normal";
        };
        String pattern = e.stroke() == Stroke.DOTTED ? "dotted" : "solid";
        String animation = !animated ? "" : " edge-animation-" + ("slow".equals(e.metadata().get("animation")) ? "slow" : "fast");
        return "edge-thickness-" + thickness + " edge-pattern-" + pattern + " flowchart-link" + animation;
    }

    private static void marker(List<String> attrs, String name, ArrowHead head, String side, boolean plain, String color) {
        if (head == ArrowHead.NONE) {
            return;
        }
        attrs.add(name);
        attrs.add("url(#" + markerId(kind(head), side, !plain, color) + ")");
    }

    private static String kind(ArrowHead head) {
        return switch (head) {
            case CIRCLE -> "circle";
            case CROSS -> "cross";
            default -> "point";
        };
    }

    /** The id of a marker; a marker in a stroke colour of its own, as Mermaid names it, if one is given. */
    private static String markerId(String kind, String side, boolean margin, String color) {
        return MARKER_PREFIX + kind + side + (margin ? "-margin" : "")
                + (color == null ? "" : "_" + color.replaceAll("[^0-9A-Za-z]", "_"));
    }

    private static String pathData(List<EdgePath.Command> commands) {
        StringBuilder sb = new StringBuilder();
        for (EdgePath.Command command : commands) {
            sb.append(sb.length() == 0 ? "" : " ").append(switch (command.kind()) {
                case MOVE -> "M";
                case LINE -> "L";
                case QUAD -> "Q";
                case CUBIC -> "C";
                case ARC -> "A";
            });
            command.hop().ifPresent(h -> sb.append(num(h.radius())).append(',').append(num(h.radius()))
                    .append(" 0 0 ").append(h.sweep()).append(' '));
            for (int i = 0; i < command.points().size(); i++) {
                Point p = command.points().get(i);
                sb.append(i == 0 ? "" : " ").append(num(p.x())).append(',').append(num(p.y()));
            }
        }
        return sb.toString();
    }

    private static String dataPoints(List<Point> points) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < points.size(); i++) {
            json.append(i == 0 ? "" : ",").append("{\"x\":").append(num(points.get(i).x())).append(",\"y\":")
                    .append(num(points.get(i).y())).append('}');
        }
        json.append(']');
        return Base64.getEncoder().encodeToString(json.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void edgeLabels(SvgWriter w, Flowchart chart, Layout layout) {
        w.start("g", "class", "edgeLabels");
        for (EdgeRoute route : layout.edges()) {
            FlowEdge e = chart.edges().get(route.index());
            if (e.label().isEmpty()) {
                continue;
            }
            w.start("g", "class", "edgeLabel",
                    "transform", "translate(" + num(route.label().x()) + ", " + num(route.label().y()) + ")");
            double labelX = chart.config().htmlLabels() ? -route.labelWidth() / 2 : 0;
            w.start("g", "class", "label", "data-id", e.id(),
                    "transform", translate(labelX, -route.labelHeight() / 2));
            InlineStyle style = InlineStyle.of(chart.classDefs(), e);
            if (chart.config().htmlLabels()) {
                htmlLabel(w, route.labelWidth(), route.labelHeight(),
                        boxLabelStyle(route.labelWidth(), route.labelHeight(), EDGE_WRAP_WIDTH),
                        "edgeLabel", style.label(), plain(e.label()), e.labelType() == LabelType.MARKDOWN, true);
            } else {
                textRows(w, plain(e.label()), e.labelType() == LabelType.MARKDOWN, true, EDGE_WRAP_WIDTH,
                        wrapFontSize(chart.config().look()), style.svgLabel());
            }
            w.end().end();
        }
        w.end();
    }

    private static void nodes(SvgWriter w, Flowchart chart, Layout layout) {
        w.start("g", "class", "nodes");
        String look = chart.config().look();
        Map<String, Integer> colors = colorIndices(chart);
        String border = theme(chart).nodeBorder().css();
        boolean classic = NaiveLayout.classicSized(chart);
        for (NodeBox box : layout.nodes()) {
            FlowSubgraph collapsed = collapsedSubgraph(chart, box.id());
            if (collapsed != null) {
                collapsedGroup(w, collapsed, box, look, colors, InlineStyle.of(chart.classDefs(), collapsed));
                continue;
            }
            for (int i = 0; i < chart.nodes().size(); i++) {
                if (chart.nodes().get(i).id().equals(box.id())) {
                    FlowNode node = chart.nodes().get(i);
                    node(w, node, box, i, look, chart.config().htmlLabels(), InlineStyle.of(chart.classDefs(), node),
                            border, classic);
                    break;
                }
            }
        }
        w.end();
    }

    private static FlowSubgraph collapsedSubgraph(Flowchart chart, String id) {
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (sub.collapsed() && sub.id().equals(id)) {
                return sub;
            }
        }
        return null;
    }

    /** Writes a collapsed subgraph: rounded box, title, dashed separator and three indicator dots. */
    private static void collapsedGroup(SvgWriter w, FlowSubgraph sub, NodeBox box, String look,
            Map<String, Integer> colors, InlineStyle style) {
        double x = -box.width() / 2;
        double y = -box.height() / 2;
        double labelShift = -(COLLAPSED_SEPARATOR_GAP + COLLAPSED_INDICATOR_ROW) / 2;
        double separatorY = y + PADDING + box.labelHeight() + COLLAPSED_SEPARATOR_GAP;
        w.start("g", colored(colors, sub.id(), "class", "node", "id", SVG_ID + "-" + sub.id(), "data-look", look,
                "transform", "translate(" + num(box.cx()) + ", " + num(box.cy()) + ")"));
        w.empty("rect", styled(style.shape(), "class", "basic label-container collapsed-group", "rx", "8", "ry", "8",
                "x", num(x), "y", num(y), "width", num(box.width()), "height", num(box.height())));
        w.start("g", styled(style.label(), "class", "label", "transform",
                "translate(" + num(-box.labelWidth() / 2) + ", " + num(-box.labelHeight() / 2 + labelShift) + ")"));
        htmlLabel(w, box.labelWidth(), box.labelHeight(),
                boxLabelStyle(box.labelWidth(), box.labelHeight(), NODE_WRAP_WIDTH),
                "nodeLabel", style.label(), plain(sub.title()), sub.titleType() == LabelType.MARKDOWN, false);
        w.end();
        w.empty("line", "class", "collapsed-separator", "x1", num(x + PADDING), "y1", num(separatorY),
                "x2", num(x + box.width() - PADDING), "y2", num(separatorY), "stroke-dasharray", "3, 3");
        for (int i = -1; i <= 1; i++) {
            w.empty("circle", "class", "collapsed-indicator", "cx", num(i * 10),
                    "cy", num(separatorY + COLLAPSED_INDICATOR_ROW / 2), "r", "2.5");
        }
        w.end();
    }

    /**
     * Returns the style of an edge label or collapsed subgraph title div. Several rows in a box as wide as the
     * wrapping width may come from wrapping, so the div has to wrap there too.
     */
    private static String boxLabelStyle(double labelWidth, double labelHeight, double wrapWidth) {
        String tail = "line-height: 1.5; max-width: " + num(wrapWidth) + "px; text-align: center;";
        if (labelWidth >= wrapWidth && labelHeight >= 2 * TextMeasurer.lineHeight(FONT_SIZE)) {
            return "display: table; white-space: break-spaces; " + tail + " width: " + num(wrapWidth) + "px;";
        }
        return "display: table-cell; white-space: nowrap; " + tail;
    }

    /**
     * Returns the style of a node label div. Mermaid sizes the div to the wrapping width when the text wraps
     * there, to the minimum label width when the text is narrower, and leaves it a bare table cell otherwise.
     */
    private static String nodeLabelStyle(NodeShape shape, boolean media, String text, double labelWidth) {
        String tail = "line-height: 1.5; max-width: " + num(NODE_WRAP_WIDTH) + "px; text-align: center;";
        if (wraps(text)) {
            return "display: table; white-space: break-spaces; " + tail + " width: " + num(NODE_WRAP_WIDTH) + "px;";
        }
        boolean cell = media || shape == NodeShape.CIRCLE || shape == NodeShape.DOUBLE_CIRCLE
                || shape == NodeShape.HOURGLASS;
        if (cell) {
            return "display: table-cell; white-space: nowrap; " + tail;
        }
        return "display: table; white-space: nowrap; " + tail + " width: " + num(labelWidth) + "px;";
    }

    private static boolean wraps(String label) {
        String text = LabelText.parse(label).displayText();
        return TextMeasurer.lines(text, NODE_WRAP_WIDTH, FONT_SIZE).size()
                > TextMeasurer.lines(text, Double.MAX_VALUE, FONT_SIZE).size();
    }

    private static void node(SvgWriter w, FlowNode node, NodeBox box, int index, String look, boolean htmlLabels,
            InlineStyle style, String border, boolean classic) {
        Optional<String[]> link = node.link().flatMap(FlowchartSvg::safeLink);
        link.ifPresent(l -> {
            if (l[1].isEmpty()) {
                w.start("a", "xlink:href", l[0]);
            } else {
                w.start("a", "xlink:href", l[0], "target", l[1]);
            }
        });
        StringBuilder classes = new StringBuilder("node default");
        for (String c : node.classes()) {
            classes.append(' ').append(c);
        }
        if (link.isPresent()) {
            classes.append(" clickable");
        }
        List<String> attrs = new ArrayList<>(List.of(
                "class", classes.toString(),
                "id", SVG_ID + "-flowchart-" + node.id() + "-" + index,
                "data-look", look,
                "transform", "translate(" + num(box.cx()) + ", " + num(box.cy()) + ")"));
        node.tooltip().ifPresent(t -> {
            attrs.add("title");
            attrs.add(t);
        });
        w.start("g", attrs.toArray(new String[0]));
        boolean media = MediaBox.isMedia(node.shape());
        boolean top = "t".equals(node.metadata().get("pos"));
        if (media) {
            NodeShapeSvg.writeMedia(w, node, box, top, style);
        } else {
            NodeShapeSvg.write(w, node.shape(), box.width(), box.height(), style, border, classic);
        }
        if (NodeShapeSvg.hasLabel(node.shape())) {
            String labelOffset = media ? mediaLabelOffset(box, top, htmlLabels) : shapeLabelOffset(node, box, htmlLabels);
            w.start("g", styled(htmlLabels ? style.label() : style.svgLabel(), "class", "label", "transform", labelOffset));
            String text = NodeShapeSvg.labelText(node.shape(), plain(node.label()));
            if (htmlLabels) {
                htmlLabel(w, box.labelWidth(), box.labelHeight(), nodeLabelStyle(node.shape(), media, node.label(), box.labelWidth()),
                        node.labelType() == LabelType.MARKDOWN ? "nodeLabel markdown-node-label" : "nodeLabel",
                        style.label(), text, node.labelType() == LabelType.MARKDOWN, true);
            } else {
                textRows(w, text, node.labelType() == LabelType.MARKDOWN, false, NODE_WRAP_WIDTH,
                        wrapFontSize(look), "");
            }
            w.end();
        }
        w.end();
        if (link.isPresent()) {
            w.end();
        }
    }

    /**
     * Returns {href, target} for a link that may be emitted: only absolute {@code http} and
     * {@code https} URLs without whitespace or control characters. The target is empty unless it is a
     * standard browsing context name.
     */
    private static Optional<String[]> safeLink(NodeLink link) {
        if (link.url().isEmpty()) {
            return Optional.empty();
        }
        String url = link.url().get().strip();
        if (url.isEmpty() || url.length() > MAX_URL_LENGTH) {
            return Optional.empty();
        }
        for (int i = 0; i < url.length(); i++) {
            if (url.charAt(i) <= ' ' || url.charAt(i) == 0x7f) {
                return Optional.empty();
            }
        }
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            boolean http = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
            if (!http || uri.getHost() == null) {
                return Optional.empty();
            }
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
        String target = link.target().filter(LINK_TARGETS::contains).orElse("");
        return Optional.of(new String[] {url, target});
    }

    /** Label of an icon or image: above or below the picture, flush with the edge of the outer box. */
    private static String mediaLabelOffset(NodeBox box, boolean top, boolean htmlLabels) {
        double y = top ? -box.height() / 2 : box.height() / 2 - box.labelHeight();
        return translate(htmlLabels ? -box.labelWidth() / 2 : 0, y);
    }

    private static String shapeLabelOffset(FlowNode node, NodeBox box, boolean htmlLabels) {
        double[] p = LabelOffset.topLeft(node.shape(), box, htmlLabels);
        return translate(htmlLabels ? p[0] : p[0] + box.labelWidth() / 2, p[1]);
    }

    private static String translate(double x, double y) {
        return "translate(" + num(x) + ", " + num(y) + ")";
    }

    /** The font size the layout measures SVG text labels at. */
    private static double wrapFontSize(String look) {
        return "classic".equals(look) ? CLASSIC_FONT_SIZE : FONT_SIZE;
    }

    private static String plain(String source) {
        return LabelText.parse(source).plainText();
    }

    /** Writes the SVG text form of a label (used when htmlLabels is false): {@code g > text > tspan rows}. */
    private static void textRows(SvgWriter w, String text, boolean markdown, boolean edge, double wrap,
            double fontSize, String style) {
        w.start("g");
        if (edge) {
            w.empty("rect", "class", "background", "style", "");
            w.start("text", "y", "-10.1", "text-anchor", "middle", "style", style);
        } else {
            w.empty("rect", "class", "background", "style", "stroke: none");
            w.start("text", "y", "-10.1", "style", style);
        }
        List<List<MarkdownRows.Word>> rows = MarkdownRows.split(text, markdown, wrap, fontSize);
        for (int i = 0; i < rows.size(); i++) {
            w.start("tspan", "class", "text-outer-tspan row", "x", "0",
                    "y", num(i * 1.1 - 0.1) + "em", "dy", "1.1em");
            for (MarkdownRows.Word word : rows.get(i)) {
                w.start("tspan", "font-style", word.italic() ? "italic" : "normal", "class", "text-inner-tspan",
                        "font-weight", word.bold() ? "bold" : "normal").text(word.text()).end();
            }
            w.end();
        }
        w.end().end();
    }

    /**
     * Writes {@code foreignObject > div > span > p}, the HTML label structure Mermaid uses. A line break in the
     * text becomes a {@code br} element if {@code breaks} is set, and a space otherwise.
     */
    private static void htmlLabel(SvgWriter w, double width, double height, String divStyle, String spanClass,
            String spanStyle, String text, boolean markdown, boolean breaks) {
        w.start("foreignObject", "width", num(width), "height", num(height));
        w.start("div", "xmlns", XHTML, "style", divStyle);
        w.start("span", styled(spanStyle, "class", spanClass));
        w.start("p");
        if (markdown) {
            markdownText(w, text, breaks);
        } else {
            String[] lines = text.split("\\R", -1);
            for (int i = 0; i < lines.length; i++) {
                if (i > 0) {
                    lineBreak(w, breaks);
                }
                w.text(lines[i]);
            }
        }
        w.end().end().end().end();
    }

    private static void lineBreak(SvgWriter w, boolean breaks) {
        if (breaks) {
            w.empty("br");
        } else {
            w.text(" ");
        }
    }

    /** Writes Markdown text with bold runs in {@code strong} and italic runs in {@code em} elements. */
    private static void markdownText(SvgWriter w, String text, boolean breaks) {
        // A Markdown paragraph has no leading or trailing line breaks.
        List<List<MarkdownRows.Word>> rows = MarkdownRows.split(text.strip(), true, Double.MAX_VALUE, FONT_SIZE);
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) {
                lineBreak(w, breaks);
            }
            List<String> open = new ArrayList<>(2); // outermost first
            for (MarkdownRows.Word word : rows.get(i)) {
                closeUnwanted(w, open, word);
                boolean spaced = word.text().startsWith(" ");
                if (spaced) {
                    w.text(" ");
                }
                if (word.bold() && !open.contains("strong")) {
                    w.start("strong");
                    open.add("strong");
                }
                if (word.italic() && !open.contains("em")) {
                    w.start("em");
                    open.add("em");
                }
                w.text(spaced ? word.text().substring(1) : word.text());
            }
            for (int k = 0; k < open.size(); k++) {
                w.end();
            }
        }
    }

    /** Closes elements until every element still open applies to the word. */
    private static void closeUnwanted(SvgWriter w, List<String> open, MarkdownRows.Word word) {
        int keep = 0;
        while (keep < open.size() && (open.get(keep).equals("strong") ? word.bold() : word.italic())) {
            keep++;
        }
        while (open.size() > keep) {
            w.end();
            open.remove(open.size() - 1);
        }
    }

    private static void markers(SvgWriter w, Flowchart chart) {
        for (String kind : new String[] {"point", "circle", "cross"}) {
            for (String side : new String[] {"End", "Start"}) {
                marker(w, kind, side, false, null);
                marker(w, kind, side, true, null);
            }
        }
        Set<String> written = new HashSet<>();
        for (FlowEdge e : chart.edges()) {
            String color = InlineStyle.of(chart.classDefs(), e).declarations().get("stroke");
            if (color != null) {
                coloredMarker(w, written, e.startHead(), "Start", !plainMarkers(chart, e), color);
                coloredMarker(w, written, e.endHead(), "End", !plainMarkers(chart, e), color);
            }
        }
    }

    private static void coloredMarker(SvgWriter w, Set<String> written, ArrowHead head, String side, boolean margin,
            String color) {
        if (head != ArrowHead.NONE && written.add(markerId(kind(head), side, margin, color))) {
            marker(w, kind(head), side, margin, color);
        }
    }

    private static void marker(SvgWriter w, String kind, String side, boolean margin, String color) {
        boolean end = side.equals("End");
        String id = markerId(kind, side, margin, color);
        String cls = "marker " + (kind.equals("cross") ? "cross " : "") + "flowchart-v2";
        String[] g; // viewBox, refX, refY, size
        switch (kind) {
            case "point" -> g = margin
                    ? new String[] {"0 0 11.5 14", end ? "11.5" : "1", "7", end ? "10.5" : "11.5", "14"}
                    : new String[] {"0 0 10 10", end ? "5" : "4.5", "5", "8", "8"};
            case "circle" -> g = margin
                    ? new String[] {"0 0 10 10", end ? "12.25" : "-2", "5", "14", "14"}
                    : new String[] {"0 0 10 10", end ? "11" : "-1", "5", "11", "11"};
            default -> g = margin
                    ? new String[] {"0 0 15 15", end ? "17.7" : "-3.5", "7.5", "12", "12"}
                    : new String[] {"0 0 11 11", end ? "12" : "-1", "5.2", "11", "11"};
        }
        w.start(
                "marker",
                "id", id,
                "class", cls,
                "viewBox", g[0],
                "refX", g[1],
                "refY", g[2],
                "markerUnits", "userSpaceOnUse",
                "markerWidth", g[3],
                "markerHeight", g[4],
                "orient", "auto");
        shape(w, kind, end, margin, color);
        w.end();
    }

    private static void shape(SvgWriter w, String kind, boolean end, boolean margin, String color) {
        String sw = margin ? (kind.equals("cross") ? "2.5" : "0") : (kind.equals("cross") ? "2" : "1");
        String style = "stroke-width: " + sw + "; stroke-dasharray: 1, 0;";
        switch (kind) {
            case "point" -> {
                if (margin && !end) {
                    painted(w, color, kind, "polygon", "points", "0,7 11.5,14 11.5,0", "class", ARROW_PATH, "style", style);
                } else {
                    String d = margin
                            ? "M 0 0 L 11.5 7 L 0 14 z"
                            : end ? "M 0 0 L 10 5 L 0 10 z" : "M 0 5 L 10 10 L 10 0 z";
                    painted(w, color, kind, "path", "d", d, "class", ARROW_PATH, "style", style);
                }
            }
            case "circle" -> painted(w, color, kind, "circle", "cx", "5", "cy", "5", "r", "5", "class", ARROW_PATH, "style", style);
            default -> painted(w, color, kind,
                    "path",
                    "d", margin ? "M 1,1 L 14,14 M 1,14 L 14,1" : "M 1,1 l 9,9 M 10,1 l -9,9",
                    "class", ARROW_PATH,
                    "style", style);
        }
    }

    /** Writes a marker shape, coloured as Mermaid does it: the stroke, and the fill of arrow points. */
    private static void painted(SvgWriter w, String color, String kind, String tag, String... attrs) {
        List<String> all = new ArrayList<>(List.of(attrs));
        if (color != null) {
            all.addAll(List.of("stroke", color));
            if (kind.equals("point")) {
                all.addAll(List.of("fill", color));
            }
        }
        w.empty(tag, all.toArray(new String[0]));
    }

    /** Max width with at most six significant digits. */
    private static String maxWidth(double v) {
        return new java.math.BigDecimal(v)
                .round(new java.math.MathContext(6))
                .stripTrailingZeros()
                .toPlainString();
    }
}
