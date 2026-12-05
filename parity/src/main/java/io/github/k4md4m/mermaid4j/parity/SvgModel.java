// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.parity;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * Diagram model extracted from a Mermaid flowchart SVG.
 *
 * <p>The same extraction runs on the reference SVG and on the SVG produced by mermaid4j, so any
 * approximation (for example, the bounding box of a curved path) affects both sides equally.
 * Coordinates are relative to the top-left corner of the view box.
 *
 * @param width view box width
 * @param height view box height
 * @param nodes nodes by Mermaid id
 * @param edges edges by Mermaid edge id, for example {@code L_A_B_0}
 * @param clusters subgraphs by id
 */
record SvgModel(double width, double height, Map<String, NodeInfo> nodes, Map<String, EdgeInfo> edges,
        Map<String, ClusterInfo> clusters) {

    /** A point. */
    record Point(double x, double y) {
    }

    /**
     * A node: shape signature, label text, center and size ({@code NaN} if unknown).
     */
    record NodeInfo(String id, String shape, String label, double cx, double cy, double width, double height) {
    }

    /** An edge with its endpoints, style, markers, label and label position. */
    record EdgeInfo(String id, String from, String to, String pattern, String thickness, String markerStart,
            String markerEnd, String label, List<Point> points, Point labelPosition) {
    }

    /** A subgraph with its label and box. */
    record ClusterInfo(String id, String label, double x, double y, double width, double height) {
    }

    private static final Pattern TRANSLATE = Pattern.compile("translate\\(\\s*([-+0-9.eE]+)(?:[\\s,]+([-+0-9.eE]+))?\\s*\\)");
    private static final Pattern NUMBER = Pattern.compile("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");
    private static final Pattern PATH_TOKEN = Pattern.compile("[MmLlHhVvCcSsQqTtAaZz]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");
    private static final Pattern POINT_JSON = Pattern.compile("\"x\"\\s*:\\s*([-+0-9.eE]+)\\s*,\\s*\"y\"\\s*:\\s*([-+0-9.eE]+)");
    private static final Pattern EDGE_INDEX = Pattern.compile("_\\d+$");
    private static final Pattern NODE_INDEX = Pattern.compile("-\\d+$");

    /**
     * Parses a Mermaid flowchart SVG.
     *
     * @param svg the SVG document
     * @return the extracted model
     * @throws IllegalArgumentException if the document is not well-formed XML
     */
    static SvgModel parse(String svg) {
        Element root = parseXml(svg).getDocumentElement();
        String svgId = root.getAttribute("id");
        double[] viewBox = numbers(root.getAttribute("viewBox"));
        double minX = viewBox.length == 4 ? viewBox[0] : 0;
        double minY = viewBox.length == 4 ? viewBox[1] : 0;
        Builder builder = new Builder(svgId, minX, minY);
        builder.visit(root, 0, 0);
        return builder.build(viewBox.length == 4 ? viewBox[2] : Double.NaN, viewBox.length == 4 ? viewBox[3] : Double.NaN);
    }

    private static org.w3c.dom.Document parseXml(String svg) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder documentBuilder = factory.newDocumentBuilder();
            documentBuilder.setErrorHandler(null);
            return documentBuilder.parse(new InputSource(new StringReader(svg)));
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException(e);
        } catch (SAXException | IOException e) {
            throw new IllegalArgumentException("SVG is not well-formed XML: " + e.getMessage(), e);
        }
    }

    private static final class Builder {
        private final String svgId;
        private final double offsetX;
        private final double offsetY;
        private final Map<String, NodeInfo> nodes = new LinkedHashMap<>();
        private final Map<String, ClusterInfo> clusters = new LinkedHashMap<>();
        private final List<Element> edgePaths = new ArrayList<>();
        private final List<double[]> edgeOffsets = new ArrayList<>();
        private final Map<String, String> edgeLabels = new LinkedHashMap<>();
        private final Map<String, Point> edgeLabelPositions = new LinkedHashMap<>();

        Builder(String svgId, double offsetX, double offsetY) {
            this.svgId = svgId;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
        }

        void visit(Element element, double tx, double ty) {
            double[] own = translate(element);
            double x = tx + own[0];
            double y = ty + own[1];
            String tag = element.getLocalName();
            if ("g".equals(tag) && (hasClass(element, "node") || element.getAttribute("id").startsWith(svgId + "-flowchart-"))) {
                addNode(element, x, y);
            } else if ("g".equals(tag) && hasClass(element, "cluster")) {
                addCluster(element, x, y);
            } else if ("path".equals(tag) && "true".equals(element.getAttribute("data-edge"))) {
                edgePaths.add(element);
                edgeOffsets.add(new double[] {x, y});
            } else if ("g".equals(tag) && hasClass(element, "label") && !element.getAttribute("data-id").isEmpty()) {
                String id = element.getAttribute("data-id");
                edgeLabels.put(id, text(element));
                edgeLabelPositions.put(id, new Point(tx - offsetX, ty - offsetY));
            }
            for (Element child : children(element)) {
                visit(child, x, y);
            }
        }

        private void addNode(Element node, double x, double y) {
            String id = stripNodeId(node.getAttribute("id"));
            Element shape = shapeElement(node);
            String signature = shape == null ? "none" : signature(shape);
            double[] box = shape == null ? null : bbox(shape, 0, 0);
            Element label = firstByClass(node, "label");
            nodes.put(id, new NodeInfo(id, signature, label == null ? "" : text(label), x - offsetX, y - offsetY,
                    box == null ? Double.NaN : box[2] - box[0], box == null ? Double.NaN : box[3] - box[1]));
        }

        private void addCluster(Element cluster, double x, double y) {
            String id = strip(cluster.getAttribute("id"), svgId + "-");
            Element rect = firstChild(cluster, "rect");
            Element label = firstByClass(cluster, "cluster-label");
            double rx = rect == null ? 0 : number(rect.getAttribute("x"));
            double ry = rect == null ? 0 : number(rect.getAttribute("y"));
            clusters.put(id, new ClusterInfo(id, label == null ? "" : text(label), x + rx - offsetX, y + ry - offsetY,
                    rect == null ? Double.NaN : number(rect.getAttribute("width")),
                    rect == null ? Double.NaN : number(rect.getAttribute("height"))));
        }

        SvgModel build(double width, double height) {
            Map<String, EdgeInfo> edges = new LinkedHashMap<>();
            for (int i = 0; i < edgePaths.size(); i++) {
                Element path = edgePaths.get(i);
                double[] offset = edgeOffsets.get(i);
                String id = path.getAttribute("data-id");
                if (id.isEmpty()) {
                    id = strip(path.getAttribute("id"), svgId + "-");
                }
                String[] ends = endpoints(id);
                List<Point> points = points(path, offset[0] - offsetX, offset[1] - offsetY);
                edges.put(id, new EdgeInfo(id, ends[0], ends[1], classWithPrefix(path, "edge-pattern-"),
                        classWithPrefix(path, "edge-thickness-"), marker(path.getAttribute("marker-start")),
                        marker(path.getAttribute("marker-end")), edgeLabels.getOrDefault(id, ""), points,
                        edgeLabelPositions.get(id)));
            }
            return new SvgModel(width, height, nodes, edges, clusters);
        }

        private String[] endpoints(String edgeId) {
            String core = EDGE_INDEX.matcher(strip(edgeId, "L_")).replaceFirst("");
            for (int i = core.indexOf('_'); i >= 0; i = core.indexOf('_', i + 1)) {
                String from = core.substring(0, i);
                String to = core.substring(i + 1);
                if (isEndpoint(from) && isEndpoint(to)) {
                    return new String[] {from, to};
                }
            }
            // Edges with a custom id (for example "e1@-->") do not encode their endpoints.
            return new String[] {"", ""};
        }

        private boolean isEndpoint(String id) {
            return nodes.containsKey(id) || clusters.containsKey(id);
        }

        private String stripNodeId(String raw) {
            String id = strip(raw, svgId + "-flowchart-");
            return id.equals(raw) ? raw : NODE_INDEX.matcher(id).replaceFirst("");
        }

        private String marker(String reference) {
            if (reference.isEmpty()) {
                return "";
            }
            String id = reference.replaceAll("^url\\(#|\\)$", "");
            return strip(id, svgId + "_");
        }
    }

    private static Element shapeElement(Element node) {
        Element marked = null;
        for (Element child : children(node)) {
            if (hasClass(child, "label")) {
                continue;
            }
            if (hasClass(child, "label-container") || hasClass(child, "outer-path")) {
                return child;
            }
            if (marked == null) {
                marked = child;
            }
        }
        return marked;
    }

    private static String signature(Element shape) {
        String tag = shape.getLocalName();
        if ("polygon".equals(tag)) {
            return tag + "/" + numbers(shape.getAttribute("points")).length / 2;
        }
        return tag;
    }

    /** Bounding box {minX, minY, maxX, maxY} of a shape element in its parent's coordinates. */
    static double[] bbox(Element shape, double tx, double ty) {
        double[] own = translate(shape);
        double x = tx + own[0];
        double y = ty + own[1];
        List<double[]> coords = new ArrayList<>();
        switch (shape.getLocalName()) {
            case "rect" -> {
                double rx = number(shape.getAttribute("x"));
                double ry = number(shape.getAttribute("y"));
                coords.add(new double[] {rx, ry});
                coords.add(new double[] {rx + number(shape.getAttribute("width")), ry + number(shape.getAttribute("height"))});
            }
            case "circle" -> {
                double r = number(shape.getAttribute("r"));
                double cx = number(shape.getAttribute("cx"));
                double cy = number(shape.getAttribute("cy"));
                coords.add(new double[] {cx - r, cy - r});
                coords.add(new double[] {cx + r, cy + r});
            }
            case "ellipse" -> {
                double rx = number(shape.getAttribute("rx"));
                double ry = number(shape.getAttribute("ry"));
                double cx = number(shape.getAttribute("cx"));
                double cy = number(shape.getAttribute("cy"));
                coords.add(new double[] {cx - rx, cy - ry});
                coords.add(new double[] {cx + rx, cy + ry});
            }
            case "polygon", "polyline" -> {
                double[] n = numbers(shape.getAttribute("points"));
                for (int i = 0; i + 1 < n.length; i += 2) {
                    coords.add(new double[] {n[i], n[i + 1]});
                }
            }
            case "path" -> coords.addAll(pathPoints(shape.getAttribute("d")));
            case "g" -> {
                double[] union = null;
                for (Element child : children(shape)) {
                    if (hasClass(child, "label")) {
                        continue;
                    }
                    double[] box = bbox(child, x, y);
                    if (box != null) {
                        union = union == null ? box : new double[] {Math.min(union[0], box[0]), Math.min(union[1], box[1]),
                            Math.max(union[2], box[2]), Math.max(union[3], box[3])};
                    }
                }
                return union;
            }
            default -> {
                return null;
            }
        }
        if (coords.isEmpty()) {
            return null;
        }
        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double[] c : coords) {
            box[0] = Math.min(box[0], c[0] + x);
            box[1] = Math.min(box[1], c[1] + y);
            box[2] = Math.max(box[2], c[0] + x);
            box[3] = Math.max(box[3], c[1] + y);
        }
        return box;
    }

    /** Segment end points of an SVG path, in absolute coordinates; control points are ignored. */
    static List<double[]> pathPoints(String d) {
        List<String> tokens = new ArrayList<>();
        Matcher m = PATH_TOKEN.matcher(d);
        while (m.find()) {
            tokens.add(m.group());
        }
        List<double[]> points = new ArrayList<>();
        double cx = 0;
        double cy = 0;
        double startX = 0;
        double startY = 0;
        char command = 'M';
        int i = 0;
        while (i < tokens.size()) {
            String token = tokens.get(i);
            if (Character.isLetter(token.charAt(0))) {
                command = token.charAt(0);
                i++;
                if (command == 'Z' || command == 'z') {
                    cx = startX;
                    cy = startY;
                    points.add(new double[] {cx, cy});
                }
                continue;
            }
            boolean relative = Character.isLowerCase(command);
            int arity = switch (Character.toUpperCase(command)) {
                case 'H', 'V' -> 1;
                case 'M', 'L', 'T' -> 2;
                case 'S', 'Q' -> 4;
                case 'C' -> 6;
                case 'A' -> 7;
                default -> 0;
            };
            if (arity == 0 || i + arity > tokens.size()) {
                break;
            }
            double[] args = new double[arity];
            for (int k = 0; k < arity; k++) {
                args[k] = Double.parseDouble(tokens.get(i + k));
            }
            i += arity;
            switch (Character.toUpperCase(command)) {
                case 'H' -> cx = relative ? cx + args[0] : args[0];
                case 'V' -> cy = relative ? cy + args[0] : args[0];
                default -> {
                    double nx = args[arity - 2];
                    double ny = args[arity - 1];
                    cx = relative ? cx + nx : nx;
                    cy = relative ? cy + ny : ny;
                }
            }
            if (command == 'M' || command == 'm') {
                startX = cx;
                startY = cy;
                command = relative ? 'l' : 'L';
            }
            points.add(new double[] {cx, cy});
        }
        return points;
    }

    private static List<Point> points(Element path, double tx, double ty) {
        List<Point> points = new ArrayList<>();
        String encoded = path.getAttribute("data-points");
        if (!encoded.isEmpty()) {
            try {
                String json = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
                Matcher m = POINT_JSON.matcher(json);
                while (m.find()) {
                    points.add(new Point(Double.parseDouble(m.group(1)) + tx, Double.parseDouble(m.group(2)) + ty));
                }
            } catch (IllegalArgumentException e) {
                points.clear();
            }
        }
        if (points.isEmpty()) {
            for (double[] p : pathPoints(path.getAttribute("d"))) {
                points.add(new Point(p[0] + tx, p[1] + ty));
            }
        }
        return points;
    }

    private static double[] translate(Element element) {
        Matcher m = TRANSLATE.matcher(element.getAttribute("transform"));
        if (!m.find()) {
            return new double[] {0, 0};
        }
        return new double[] {Double.parseDouble(m.group(1)), m.group(2) == null ? 0 : Double.parseDouble(m.group(2))};
    }

    private static boolean hasClass(Element element, String name) {
        for (String token : element.getAttribute("class").split("\\s+")) {
            if (token.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static String classWithPrefix(Element element, String prefix) {
        for (String token : element.getAttribute("class").split("\\s+")) {
            if (token.startsWith(prefix)) {
                return token.substring(prefix.length());
            }
        }
        return "";
    }

    private static Element firstByClass(Element parent, String name) {
        for (Element child : children(parent)) {
            if (hasClass(child, name)) {
                return child;
            }
        }
        for (Element child : children(parent)) {
            Element found = firstByClass(child, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Element firstChild(Element parent, String tag) {
        for (Element child : children(parent)) {
            if (tag.equals(child.getLocalName())) {
                return child;
            }
        }
        return null;
    }

    private static List<Element> children(Element parent) {
        List<Element> result = new ArrayList<>();
        NodeList list = parent.getChildNodes();
        for (int i = 0; i < list.getLength(); i++) {
            Node node = list.item(i);
            if (node instanceof Element child) {
                result.add(child);
            }
        }
        return result;
    }

    private static String text(Element element) {
        return element.getTextContent().replaceAll("\\s+", " ").strip();
    }

    private static String strip(String value, String prefix) {
        return value.startsWith(prefix) ? value.substring(prefix.length()) : value;
    }

    private static double number(String value) {
        return value.isEmpty() ? 0 : Double.parseDouble(value.replace("px", "").strip());
    }

    private static double[] numbers(String value) {
        List<Double> list = new ArrayList<>();
        Matcher m = NUMBER.matcher(value);
        while (m.find()) {
            list.add(Double.parseDouble(m.group()));
        }
        double[] result = new double[list.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = list.get(i);
        }
        return result;
    }
}
