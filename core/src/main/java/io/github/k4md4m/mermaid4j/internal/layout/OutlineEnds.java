// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.render.BucketGeometry;
import io.github.k4md4m.mermaid4j.internal.render.PersonGeometry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where the port line of an edge end, parallel to the main axis, meets the outline of its node. Shapes not
 * handled here end on the box border.
 */
final class OutlineEnds {

    private static final double BOLT_GAP = 7;
    private static final double EPS = 1e-6;

    private OutlineEnds() {
    }

    /**
     * Moves the edge ends that sit on a main-axis side of a node box to the outline of the node. This runs on
     * the finished layout, so that bends, labels and the choice between layouts stay as the box borders put them.
     *
     * @param layout the finished layout
     * @param chart the chart the layout was made from
     */
    static Layout apply(Layout layout, Flowchart chart) {
        Map<String, NodeShape> shapes = new HashMap<>();
        for (FlowNode node : chart.nodes()) {
            shapes.put(node.id(), node.shape());
        }
        Map<String, double[]> boxes = new HashMap<>();
        for (NodeBox n : layout.nodes()) {
            boxes.put(n.id(), new double[] {n.cx() - n.width() / 2, n.cy() - n.height() / 2, n.width(), n.height()});
        }
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        List<EdgeRoute> routes = new ArrayList<>();
        for (EdgeRoute route : layout.edges()) {
            FlowEdge edge = chart.edges().get(route.index());
            List<Point> points = new ArrayList<>(route.points());
            // self-loops leave their node across the main axis
            if (!edge.from().equals(edge.to())) {
                points.set(0, onOutline(points.get(0), shapes.get(edge.from()), boxes.get(edge.from()), vertical));
                int last = points.size() - 1;
                points.set(last, onOutline(points.get(last), shapes.get(edge.to()), boxes.get(edge.to()), vertical));
            }
            routes.add(new EdgeRoute(route.index(), points, route.label(), route.labelWidth(), route.labelHeight()));
        }
        return new Layout(layout.nodes(), routes, layout.clusters(), layout.x(), layout.y(), layout.width(),
                layout.height());
    }

    /** The end moved along the main axis to the outline, if it lies on a border that faces along that axis. */
    private static Point onOutline(Point end, NodeShape shape, double[] box, boolean vertical) {
        // ends on a subgraph stay; diamonds are on their outline already
        if (shape == null || shape == NodeShape.DIAMOND) {
            return end;
        }
        int main = vertical ? 1 : 0;
        double at = vertical ? end.y() : end.x();
        boolean positiveSide = Math.abs(at - box[main] - box[main + 2]) < EPS;
        if (!positiveSide && Math.abs(at - box[main]) >= EPS) {
            return end;
        }
        double port = vertical ? end.x() : end.y();
        double to = main(shape, box, main, port, positiveSide);
        // a border rebuilt from the node centre may differ in the last bit, so such an end stays as it is
        return Math.abs(to - at) < EPS ? end : NaiveLayout.onAxes(port, to, vertical);
    }

    /**
     * The main-axis coordinate where the outline meets the cross-axis position {@code port}, on the given side.
     * It is the box border when the shape is not handled or the port line misses the outline.
     *
     * @param box the node rectangle {x, y, width, height}
     * @param main the main axis, 0 for x and 1 for y
     * @param positiveSide whether the side towards larger coordinates is meant
     */
    static double main(NodeShape shape, double[] box, int main, double port, boolean positiveSide) {
        double border = positiveSide ? box[main] + box[main + 2] : box[main];
        return switch (shape) {
            case DIAMOND -> diamond(box, main, port, positiveSide);
            case CIRCLE, DOUBLE_CIRCLE -> circle(box, main, port, positiveSide, border);
            case TRIANGLE, FLIPPED_TRIANGLE, INV_TRAPEZOID, ASYMMETRIC, BOLT ->
                    polygon(corners(shape, box[2], box[3]), box, main, port, positiveSide, border);
            case PERSON -> polygon(PersonGeometry.edgeOutline(box[2], box[3]), box, main, port, positiveSide, border);
            case BUCKET -> polygon(BucketGeometry.edgeOutline(box[2], box[3]), box, main, port, positiveSide, border);
            default -> border;
        };
    }

    private static double diamond(double[] box, int main, double port, boolean positiveSide) {
        int cross = 1 - main;
        double half = box[cross + 2] / 2;
        double depth = Math.max(0, 1 - Math.abs(port - (box[cross] + half)) / half) * box[main + 2] / 2;
        return box[main] + box[main + 2] / 2 + (positiveSide ? depth : -depth);
    }

    private static double circle(double[] box, int main, double port, boolean positiveSide, double border) {
        int cross = 1 - main;
        double half = box[cross + 2] / 2;
        double off = (port - box[cross] - half) / half;
        if (Math.abs(off) > 1) {
            return border;
        }
        double depth = Math.sqrt(1 - off * off) * box[main + 2] / 2;
        return box[main] + box[main + 2] / 2 + (positiveSide ? depth : -depth);
    }

    /** The corners as x, y pairs from the top left of the box, as the shape is drawn. */
    private static double[] corners(NodeShape shape, double w, double h) {
        return switch (shape) {
            case TRIANGLE -> new double[] {0, h, w, h, w / 2, 0};
            case FLIPPED_TRIANGLE -> new double[] {0, 0, w, 0, w / 2, h};
            case INV_TRAPEZOID -> new double[] {0, 0, w, 0, w - h / 2, h, h / 2, h};
            case ASYMMETRIC -> new double[] {0, 0, w, 0, w, h, 0, h, h / 4, h / 2};
            default -> new double[] {w, 0, 0, (h + BOLT_GAP) / 2, w - 2 * BOLT_GAP, (h + BOLT_GAP) / 2, 0, h,
                w, (h - BOLT_GAP) / 2, 2 * BOLT_GAP, (h - BOLT_GAP) / 2};
        };
    }

    /** The outermost point of the polygon on the port line. */
    private static double polygon(double[] corners, double[] box, int main, double port, boolean positiveSide,
            double border) {
        int cross = 1 - main;
        double at = port - box[cross];
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        for (int i = 0; i < corners.length; i += 2) {
            int j = (i + 2) % corners.length;
            double from = corners[i + cross];
            double to = corners[j + cross];
            if (at < Math.min(from, to) - EPS || at > Math.max(from, to) + EPS) {
                continue;
            }
            // a side along the port line counts with both of its corners
            boolean along = Math.abs(to - from) < EPS;
            double t = along ? 0 : (at - from) / (to - from);
            double first = corners[i + main] + t * (corners[j + main] - corners[i + main]);
            double second = along ? corners[j + main] : first;
            low = Math.min(low, Math.min(first, second));
            high = Math.max(high, Math.max(first, second));
        }
        if (low > high) {
            return border;
        }
        return box[main] + (positiveSide ? high : low);
    }
}
