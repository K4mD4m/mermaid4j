// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Moves apart, across the layout direction, the labels that sit at their target ports and overlap, as the ports of
 * one node side are closer together than labels are large. A group of such labels keeps its order and its middle,
 * and every moved edge runs through its label before it returns to its port. A group whose move would gain a
 * crossing, a shared stretch of line or a covered node or label stays as it was.
 */
final class SharedTargetLabels {

    /** The free space between two labels of a group, the same as between the labels of {@link LabelRows}. */
    private static final double SPACING = 20;
    /** Beyond this many movable labels nothing moves, to keep the work bounded. */
    static final int MAX_LABELS = 200;
    /** Beyond this many routes nothing moves, as each moved line is compared with all others. */
    static final int MAX_ROUTES = 500;
    /** How far a moved line turns towards its label: at its old turn, or half way there if that makes things worse. */
    private static final double[] SHIFTS = {0, 0.5};
    /** Lines closer than this look like one. */
    private static final double SHARED = 4;
    /** The depth {@link LabelRows#depths} spreads its jogs over. */
    private static final double DEPTH_RANGE = 40;
    private static final double EPS = 0.01;

    private final List<EdgeRoute> routes;
    private final Collection<double[]> nodes;
    private final boolean vertical;
    /** How far a label sits before its line across the layout direction. */
    private final double lift;

    private SharedTargetLabels(List<EdgeRoute> routes, Collection<double[]> nodes, boolean vertical) {
        this.routes = routes;
        this.nodes = nodes;
        this.vertical = vertical;
        lift = vertical ? 0 : 0.5;
    }

    /**
     * The routes with overlapping labels moved apart.
     *
     * @param routes all routes of the chart
     * @param movable the positions in {@code routes} of the labels that sit at their target ports
     * @param nodes the node rectangles {x, y, width, height}
     * @param vertical whether the layout runs top-bottom or bottom-top
     */
    static List<EdgeRoute> spread(List<EdgeRoute> routes, List<Integer> movable, Collection<double[]> nodes,
            boolean vertical) {
        if (movable.size() < 2 || movable.size() > MAX_LABELS || routes.size() > MAX_ROUTES) {
            return routes;
        }
        return new SharedTargetLabels(routes, nodes, vertical).spread(movable);
    }

    private List<EdgeRoute> spread(List<Integer> movable) {
        Comparator<Integer> order = Comparator.comparingDouble(i -> cross(routes.get(i).label()));
        List<List<Integer>> groups = new ArrayList<>();
        movable.stream().sorted(order).forEach(i -> groups.add(new ArrayList<>(List.of(i))));
        // groups that would cover each other once moved become one, until none do
        boolean merged = true;
        while (merged) {
            Map<Integer, EdgeRoute> moved = new HashMap<>();
            groups.forEach(members -> place(members, 0, moved));
            merged = false;
            for (int a = 0; a < groups.size(); a++) {
                for (int b = groups.size() - 1; b > a; b--) {
                    if (overlap(groups.get(a), groups.get(b), moved)) {
                        groups.get(a).addAll(groups.remove(b));
                        groups.get(a).sort(order);
                        merged = true;
                    }
                }
            }
        }
        List<EdgeRoute> result = new ArrayList<>(routes);
        groups.forEach(members -> move(members, result));
        return result;
    }

    private boolean overlap(List<Integer> some, List<Integer> others, Map<Integer, EdgeRoute> moved) {
        return some.stream().anyMatch(i -> others.stream().anyMatch(j -> overlap(
                box(moved.getOrDefault(i, routes.get(i))), box(moved.getOrDefault(j, routes.get(j))))));
    }

    /** Moves a group the first way that makes nothing worse, if there is one. */
    private void move(List<Integer> members, List<EdgeRoute> result) {
        for (double shift : SHIFTS) {
            Map<Integer, EdgeRoute> moved = new HashMap<>();
            place(members, shift, moved);
            if (!moved.isEmpty() && !worse(moved, result)) {
                moved.forEach(result::set);
                return;
            }
        }
    }

    /** Lines the labels of a group up around its middle; a group with an edge that cannot follow stays. */
    private void place(List<Integer> members, double shift, Map<Integer, EdgeRoute> moved) {
        int n = members.size();
        if (n < 2) {
            return;
        }
        double width = SPACING * (n - 1);
        for (int i : members) {
            width += size(routes.get(i));
        }
        double at = (cross(routes.get(members.get(0)).label()) + cross(routes.get(members.get(n - 1)).label())
                - width) / 2;
        double[] places = new double[n];
        double[] ports = new double[n];
        for (int k = 0; k < n; k++) {
            EdgeRoute route = routes.get(members.get(k));
            places[k] = at + size(route) / 2 + lift;
            at += size(route) + SPACING;
            ports[k] = cross(route.points().get(route.points().size() - 1));
        }
        double[] depths = LabelRows.depths(places, ports);
        Map<Integer, EdgeRoute> group = new HashMap<>();
        for (int k = 0; k < n; k++) {
            EdgeRoute route = through(routes.get(members.get(k)), places[k], shift, depths[k] / DEPTH_RANGE);
            if (route == null) {
                return;
            }
            group.put(members.get(k), route);
        }
        moved.putAll(group);
    }

    /**
     * The route led along {@code place} through the label, or null when it has no room for that.
     *
     * @param shift how far its last turn moves towards the label
     * @param depth where it returns to its port, as a part of the way from the target to the label
     */
    private EdgeRoute through(EdgeRoute route, double place, double shift, double depth) {
        List<Point> old = route.points();
        Point start = old.get(0);
        Point end = old.get(old.size() - 1);
        double port = cross(end);
        double at = main(route.label());
        Point label = NaiveLayout.onAxes(place - lift, at, vertical);
        if (Math.abs(place - port) <= 0.5) {
            return new EdgeRoute(route.index(), old, label, route.labelWidth(), route.labelHeight());
        }
        double toSource = Math.signum(main(start) - main(end));
        double half = (vertical ? route.labelHeight() : route.labelWidth()) / 2;
        double near = at - toSource * half;
        double far = at + toSource * half;
        // the last bend before the target, where the line turns towards its port
        Point bend = old.size() > 2 ? old.get(old.size() - 2) : null;
        double turn = bend == null ? main(start) + (far - main(start)) * depth : main(bend);
        turn += (far - turn) * shift;
        if ((near - main(end)) * toSource <= 0 || (turn - far) * toSource < 0
                || bend != null && Math.abs(cross(bend) - port) > 0.5) {
            return null;
        }
        List<Point> points = new ArrayList<>(old.subList(0, Math.max(1, old.size() - 2)));
        if (bend == null) {
            points.add(NaiveLayout.onAxes(cross(start), turn, vertical));
        } else if (points.size() > 1) {
            // the jog that leads to the bend moves with it
            int last = points.size() - 1;
            points.set(last, NaiveLayout.onAxes(cross(points.get(last)), turn, vertical));
        }
        double back = main(end) + (near - main(end)) * depth;
        points.add(NaiveLayout.onAxes(place, turn, vertical));
        points.add(NaiveLayout.onAxes(place, back, vertical));
        points.add(NaiveLayout.onAxes(port, back, vertical));
        points.add(end);
        return new EdgeRoute(route.index(), points, label, route.labelWidth(), route.labelHeight());
    }

    /** Whether the moved routes are worse than the ones they replace, against the nodes and every other route. */
    private boolean worse(Map<Integer, EdgeRoute> moved, List<EdgeRoute> current) {
        for (Map.Entry<Integer, EdgeRoute> entry : moved.entrySet()) {
            EdgeRoute old = current.get(entry.getKey());
            EdgeRoute route = entry.getValue();
            for (double[] node : nodes) {
                // only the nodes at the ends of the edge, and those it already ran through, may be entered
                if (overlap(box(route), node) || hits(route, node) && !hits(old, node)
                        && !touches(node, old.points().get(0))
                        && !touches(node, old.points().get(old.points().size() - 1))) {
                    return true;
                }
            }
            for (int j = 0; j < current.size(); j++) {
                if (j != entry.getKey()
                        && worse(old, current.get(j), route, moved.getOrDefault(j, current.get(j)))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean worse(EdgeRoute a, EdgeRoute b, EdgeRoute newA, EdgeRoute newB) {
        boolean labels = newA.labelWidth() > 0 && newB.labelWidth() > 0 && overlap(box(newA), box(newB));
        double[] before = meeting(a, b);
        double[] after = meeting(newA, newB);
        return labels || covers(newA, newB) && !covers(a, b) || covers(newB, newA) && !covers(b, a)
                || after[0] > before[0] || after[1] > before[1] + 2;
    }

    /** Whether the line of one route runs through the label of another. */
    private static boolean covers(EdgeRoute line, EdgeRoute labelled) {
        return labelled.labelWidth() > 0 && hits(line, box(labelled));
    }

    private static boolean hits(EdgeRoute route, double[] box) {
        for (int i = 1; i < route.points().size(); i++) {
            if (overlap(segment(route, i), box)) {
                return true;
            }
        }
        return false;
    }

    /** The box of one segment; exact for a line along one axis, as every moved line is made of those. */
    private static double[] segment(EdgeRoute route, int end) {
        Point p = route.points().get(end - 1);
        Point q = route.points().get(end);
        return new double[] {Math.min(p.x(), q.x()), Math.min(p.y(), q.y()), Math.abs(q.x() - p.x()),
            Math.abs(q.y() - p.y())};
    }

    /** How often two routes cross, and how long they run side by side, closer than {@link #SHARED}. */
    private static double[] meeting(EdgeRoute a, EdgeRoute b) {
        double[] found = new double[2];
        for (int i = 1; i < a.points().size(); i++) {
            double[] s = segment(a, i);
            for (int j = 1; j < b.points().size(); j++) {
                double[] t = segment(b, j);
                // two lines have no width, so their boxes overlap only where they cross
                found[0] += overlap(s, t) ? 1 : 0;
                for (int axis = 0; axis < 2; axis++) {
                    int along = 1 - axis;
                    if (s[axis + 2] == 0 && t[axis + 2] == 0 && Math.abs(s[axis] - t[axis]) < SHARED) {
                        found[1] += Math.max(0, Math.min(s[along] + s[along + 2], t[along] + t[along + 2])
                                - Math.max(s[along], t[along]));
                    }
                }
            }
        }
        return found;
    }

    private static boolean touches(double[] box, Point p) {
        return p.x() >= box[0] - EPS && p.x() <= box[0] + box[2] + EPS
                && p.y() >= box[1] - EPS && p.y() <= box[1] + box[3] + EPS;
    }

    private static boolean overlap(double[] a, double[] b) {
        return a[0] + a[2] > b[0] + EPS && b[0] + b[2] > a[0] + EPS
                && a[1] + a[3] > b[1] + EPS && b[1] + b[3] > a[1] + EPS;
    }

    private static double[] box(EdgeRoute r) {
        return new double[] {r.label().x() - r.labelWidth() / 2, r.label().y() - r.labelHeight() / 2,
            r.labelWidth(), r.labelHeight()};
    }

    private double size(EdgeRoute route) {
        return vertical ? route.labelWidth() : route.labelHeight();
    }

    private double cross(Point p) {
        return vertical ? p.x() : p.y();
    }

    private double main(Point p) {
        return vertical ? p.y() : p.x();
    }
}
