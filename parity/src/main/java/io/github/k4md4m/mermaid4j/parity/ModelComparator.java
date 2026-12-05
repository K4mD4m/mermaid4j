// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.parity;

import io.github.k4md4m.mermaid4j.parity.SvgModel.ClusterInfo;
import io.github.k4md4m.mermaid4j.parity.SvgModel.EdgeInfo;
import io.github.k4md4m.mermaid4j.parity.SvgModel.NodeInfo;
import io.github.k4md4m.mermaid4j.parity.SvgModel.Point;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Compares two {@link SvgModel}s on the structure and geometry levels.
 *
 * <p>Geometry tolerances: positions may differ by {@value #ABSOLUTE_TOLERANCE} px or
 * {@value #RELATIVE_TOLERANCE} of the diagram width or height, whichever is larger; sizes may differ
 * by {@value #ABSOLUTE_TOLERANCE} px or {@value #RELATIVE_TOLERANCE} of the reference size, whichever
 * is larger.
 */
final class ModelComparator {

    /** Absolute tolerance in pixels. */
    static final double ABSOLUTE_TOLERANCE = 2.0;

    /** Relative tolerance as a fraction. */
    static final double RELATIVE_TOLERANCE = 0.02;

    private ModelComparator() {
    }

    /**
     * Compares nodes, edges and subgraphs without coordinates.
     *
     * @return the first difference, or empty if the structures match
     */
    static Optional<String> structure(SvgModel expected, SvgModel actual) {
        Optional<String> keys = sameKeys("nodes", expected.nodes(), actual.nodes());
        if (keys.isPresent()) {
            return keys;
        }
        for (NodeInfo e : expected.nodes().values()) {
            NodeInfo a = actual.nodes().get(e.id());
            if (!e.shape().equals(a.shape())) {
                return Optional.of("node " + e.id() + ": shape " + a.shape() + ", expected " + e.shape());
            }
            if (!e.label().equals(a.label())) {
                return Optional.of("node " + e.id() + ": label \"" + a.label() + "\", expected \"" + e.label() + "\"");
            }
        }
        keys = sameKeys("edges", expected.edges(), actual.edges());
        if (keys.isPresent()) {
            return keys;
        }
        for (EdgeInfo e : expected.edges().values()) {
            EdgeInfo a = actual.edges().get(e.id());
            String diff = firstDifference(
                    "from", e.from(), a.from(), "to", e.to(), a.to(),
                    "pattern", e.pattern(), a.pattern(), "thickness", e.thickness(), a.thickness(),
                    "marker-start", e.markerStart(), a.markerStart(), "marker-end", e.markerEnd(), a.markerEnd(),
                    "label", e.label(), a.label());
            if (diff != null) {
                return Optional.of("edge " + e.id() + ": " + diff);
            }
        }
        keys = sameKeys("subgraphs", expected.clusters(), actual.clusters());
        if (keys.isPresent()) {
            return keys;
        }
        for (ClusterInfo e : expected.clusters().values()) {
            ClusterInfo a = actual.clusters().get(e.id());
            if (!e.label().equals(a.label())) {
                return Optional.of("subgraph " + e.id() + ": label \"" + a.label() + "\", expected \"" + e.label() + "\"");
            }
        }
        return Optional.empty();
    }

    /**
     * Compares positions and sizes; assumes the structures match.
     *
     * @return the first difference, or empty if the geometry matches within tolerance
     */
    static Optional<String> geometry(SvgModel expected, SvgModel actual) {
        double tolX = Math.max(ABSOLUTE_TOLERANCE, RELATIVE_TOLERANCE * expected.width());
        double tolY = Math.max(ABSOLUTE_TOLERANCE, RELATIVE_TOLERANCE * expected.height());
        String diff = size("diagram width", expected.width(), actual.width());
        if (diff == null) {
            diff = size("diagram height", expected.height(), actual.height());
        }
        if (diff != null) {
            return Optional.of(diff);
        }
        for (NodeInfo e : expected.nodes().values()) {
            NodeInfo a = actual.nodes().get(e.id());
            diff = position("node " + e.id() + " center", e.cx(), e.cy(), a.cx(), a.cy(), tolX, tolY);
            if (diff == null) {
                diff = size("node " + e.id() + " width", e.width(), a.width());
            }
            if (diff == null) {
                diff = size("node " + e.id() + " height", e.height(), a.height());
            }
            if (diff != null) {
                return Optional.of(diff);
            }
        }
        for (EdgeInfo e : expected.edges().values()) {
            EdgeInfo a = actual.edges().get(e.id());
            diff = endpoints(e, a, tolX, tolY);
            if (diff == null && !e.label().isEmpty() && e.labelPosition() != null) {
                Point ap = a.labelPosition();
                diff = ap == null ? "edge " + e.id() + ": label position missing"
                        : position("edge " + e.id() + " label", e.labelPosition().x(), e.labelPosition().y(), ap.x(), ap.y(), tolX, tolY);
            }
            if (diff != null) {
                return Optional.of(diff);
            }
        }
        for (ClusterInfo e : expected.clusters().values()) {
            ClusterInfo a = actual.clusters().get(e.id());
            diff = position("subgraph " + e.id() + " origin", e.x(), e.y(), a.x(), a.y(), tolX, tolY);
            if (diff == null) {
                diff = size("subgraph " + e.id() + " width", e.width(), a.width());
            }
            if (diff == null) {
                diff = size("subgraph " + e.id() + " height", e.height(), a.height());
            }
            if (diff != null) {
                return Optional.of(diff);
            }
        }
        return Optional.empty();
    }

    private static String endpoints(EdgeInfo e, EdgeInfo a, double tolX, double tolY) {
        List<Point> ep = e.points();
        List<Point> ap = a.points();
        if (ep.isEmpty()) {
            return null;
        }
        if (ap.isEmpty()) {
            return "edge " + e.id() + ": no points";
        }
        String diff = position("edge " + e.id() + " start", ep.get(0).x(), ep.get(0).y(), ap.get(0).x(), ap.get(0).y(), tolX, tolY);
        if (diff != null) {
            return diff;
        }
        Point el = ep.get(ep.size() - 1);
        Point al = ap.get(ap.size() - 1);
        return position("edge " + e.id() + " end", el.x(), el.y(), al.x(), al.y(), tolX, tolY);
    }

    private static String position(String what, double ex, double ey, double ax, double ay, double tolX, double tolY) {
        if (Math.abs(ex - ax) > tolX || Math.abs(ey - ay) > tolY) {
            return String.format(Locale.ROOT, "%s at (%.1f, %.1f), expected (%.1f, %.1f)", what, ax, ay, ex, ey);
        }
        return null;
    }

    private static String size(String what, double expected, double actual) {
        if (Double.isNaN(expected)) {
            return null;
        }
        double tolerance = Math.max(ABSOLUTE_TOLERANCE, RELATIVE_TOLERANCE * Math.abs(expected));
        if (Double.isNaN(actual) || Math.abs(expected - actual) > tolerance) {
            return String.format(Locale.ROOT, "%s %.1f, expected %.1f", what, actual, expected);
        }
        return null;
    }

    private static Optional<String> sameKeys(String what, Map<String, ?> expected, Map<String, ?> actual) {
        TreeSet<String> missing = new TreeSet<>(expected.keySet());
        missing.removeAll(actual.keySet());
        TreeSet<String> extra = new TreeSet<>(actual.keySet());
        extra.removeAll(expected.keySet());
        if (missing.isEmpty() && extra.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(what + ": missing " + missing + ", unexpected " + extra);
    }

    private static String firstDifference(String... nameExpectedActual) {
        for (int i = 0; i + 2 < nameExpectedActual.length; i += 3) {
            if (!Objects.equals(nameExpectedActual[i + 1], nameExpectedActual[i + 2])) {
                return nameExpectedActual[i] + " \"" + nameExpectedActual[i + 2] + "\", expected \"" + nameExpectedActual[i + 1] + "\"";
            }
        }
        return null;
    }
}
