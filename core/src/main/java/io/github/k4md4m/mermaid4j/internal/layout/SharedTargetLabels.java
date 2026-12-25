// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Moves apart, across the layout direction, the labels that sit at their target ports and overlap, as the ports of
 * one node side are closer together than labels are large. A group of such labels keeps its order and its middle,
 * and every moved edge runs through its label before it returns to its port. A group that would then cover a node
 * or another label stays as it was.
 */
final class SharedTargetLabels {

    /** The free space between two labels of a group, the same as between the labels of {@link LabelRows}. */
    private static final double SPACING = 20;
    /** Beyond this many movable labels nothing moves, to keep the work bounded. */
    static final int MAX_LABELS = 200;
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
        if (movable.size() < 2 || movable.size() > MAX_LABELS) {
            return routes;
        }
        return new SharedTargetLabels(routes, nodes, vertical).spread(movable);
    }

    private List<EdgeRoute> spread(List<Integer> movable) {
        List<Integer> order = new ArrayList<>(movable);
        order.sort(Comparator.comparingDouble(i -> cross(routes.get(i).label())));
        Map<Integer, Integer> group = new HashMap<>();
        order.forEach(i -> group.put(i, i));
        Map<Integer, EdgeRoute> moved = new HashMap<>();
        boolean merged = true;
        while (merged) {
            moved.clear();
            groups(order, group).forEach(members -> place(members, moved));
            merged = merge(order, group, moved);
        }
        Set<Integer> rejected = new HashSet<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (List<Integer> members : groups(order, group)) {
                if (!rejected.contains(members.get(0)) && blocked(members, moved, rejected)) {
                    rejected.addAll(members);
                    changed = true;
                }
            }
        }
        List<EdgeRoute> result = new ArrayList<>(routes);
        moved.forEach((i, route) -> {
            if (!rejected.contains(i)) {
                result.set(i, route);
            }
        });
        return result;
    }

    /** The groups of two or more labels, each in the order of {@code order}. */
    private static Collection<List<Integer>> groups(List<Integer> order, Map<Integer, Integer> group) {
        Map<Integer, List<Integer>> groups = new LinkedHashMap<>();
        order.forEach(i -> groups.computeIfAbsent(group.get(i), g -> new ArrayList<>()).add(i));
        return groups.values().stream().filter(members -> members.size() > 1).toList();
    }

    /** Joins the groups whose labels overlap at their current places; returns whether any were joined. */
    private boolean merge(List<Integer> order, Map<Integer, Integer> group, Map<Integer, EdgeRoute> moved) {
        boolean merged = false;
        for (int i : order) {
            for (int j : order) {
                int mine = group.get(i);
                int other = group.get(j);
                if (mine != other && overlap(current(i, moved), current(j, moved))) {
                    group.replaceAll((k, g) -> g == other ? mine : g);
                    merged = true;
                }
            }
        }
        return merged;
    }

    private EdgeRoute current(int i, Map<Integer, EdgeRoute> moved) {
        return moved.getOrDefault(i, routes.get(i));
    }

    /** Lines the labels of a group up around its middle; a group with an edge that cannot follow stays. */
    private void place(List<Integer> members, Map<Integer, EdgeRoute> moved) {
        int n = members.size();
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
            EdgeRoute route = through(routes.get(members.get(k)), places[k], depths[k] / DEPTH_RANGE);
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
     * @param depth where it returns to its port, as a part of the way from the target to the label
     */
    private EdgeRoute through(EdgeRoute route, double place, double depth) {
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
        if ((near - main(end)) * toSource <= 0 || (turn - far) * toSource < 0
                || bend != null && Math.abs(cross(bend) - port) > 0.5) {
            return null;
        }
        List<Point> points = new ArrayList<>(old.subList(0, Math.max(1, old.size() - 2)));
        if (bend == null) {
            points.add(NaiveLayout.onAxes(cross(start), turn, vertical));
        }
        double back = main(end) + (near - main(end)) * depth;
        points.add(NaiveLayout.onAxes(place, turn, vertical));
        points.add(NaiveLayout.onAxes(place, back, vertical));
        points.add(NaiveLayout.onAxes(port, back, vertical));
        points.add(end);
        return new EdgeRoute(route.index(), points, label, route.labelWidth(), route.labelHeight());
    }

    /** Whether the new places of a group cover a node or a label that stays, or its lines run into a new node. */
    private boolean blocked(List<Integer> members, Map<Integer, EdgeRoute> moved, Set<Integer> rejected) {
        for (int i : members) {
            EdgeRoute route = current(i, moved);
            for (double[] node : nodes) {
                if (overlap(box(route), node) || crosses(route, node) && !crosses(routes.get(i), node)) {
                    return true;
                }
            }
            for (int j = 0; j < routes.size(); j++) {
                boolean stays = !moved.containsKey(j) || rejected.contains(j);
                if (!members.contains(j) && stays && routes.get(j).labelWidth() > 0
                        && overlap(route, routes.get(j))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean crosses(EdgeRoute route, double[] node) {
        for (int i = 1; i < route.points().size(); i++) {
            Point p = route.points().get(i - 1);
            Point q = route.points().get(i);
            // every segment of a moved route that matters here runs along one axis
            double[] line = {Math.min(p.x(), q.x()), Math.min(p.y(), q.y()), Math.abs(q.x() - p.x()),
                Math.abs(q.y() - p.y())};
            if (overlap(line, node)) {
                return true;
            }
        }
        return false;
    }

    private static boolean overlap(EdgeRoute a, EdgeRoute b) {
        return overlap(box(a), box(b));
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
