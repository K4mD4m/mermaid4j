// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lays out self-contained subgraphs as blocks, innermost first. A block is placed by
 * {@link SubgraphBlockLayout} and framed by {@link ClusterFrame}; the outer layout then treats the whole
 * frame as one item. Crossed subgraphs, and subgraphs that contain one, are left to the outer layout.
 */
final class SubgraphBlocks {

    /** Margin ELK leaves between the frames of a crossed subgraph and the crossed subgraph nested in it. */
    private static final double CROSSED_BORDER_LEVEL = 10;
    private static final double TITLE_FONT_SIZE = 14;
    /** Mermaid's group padding, which it adds to the title width to get the narrowest frame. */
    private static final double TITLE_PADDING = 8;

    private SubgraphBlocks() {
    }

    /**
     * A laid out subgraph frame.
     *
     * @param width the frame width
     * @param height the frame height
     * @param rects {x, y, width, height} of the frame itself and of every member and nested subgraph,
     *     relative to the top-left corner of the frame, by id
     */
    record Block(double width, double height, Map<String, double[]> rects) {
    }

    /**
     * Lays out the outermost blocks.
     *
     * @param chart the flowchart
     * @param sizes {width, height, ...} of every node, by id
     * @return the blocks of the outermost eligible subgraphs, by subgraph id
     */
    static Map<String, Block> build(Flowchart chart, Map<String, double[]> sizes) {
        Map<String, FlowSubgraph> subs = new HashMap<>();
        Set<String> nested = new HashSet<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            subs.put(sub.id(), sub);
            nested.addAll(sub.members());
        }
        Map<String, Boolean> crossed = SubgraphBoundaries.crossed(chart);
        Map<String, Block> result = new LinkedHashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (eligible(sub, subs, crossed) && !(nested.contains(sub.id()) && parentEligible(sub, chart, subs, crossed))) {
                result.put(sub.id(), frame(sub, subs, sizes, chart, chart.direction().name()));
            }
        }
        return result;
    }

    private static boolean eligible(FlowSubgraph sub, Map<String, FlowSubgraph> subs, Map<String, Boolean> crossed) {
        if (crossed.getOrDefault(sub.id(), true)) {
            return false;
        }
        for (String member : sub.members()) {
            if (subs.containsKey(member) && !eligible(subs.get(member), subs, crossed)) {
                return false;
            }
        }
        return true;
    }

    private static boolean parentEligible(FlowSubgraph sub, Flowchart chart, Map<String, FlowSubgraph> subs,
            Map<String, Boolean> crossed) {
        for (FlowSubgraph parent : chart.subgraphs()) {
            if (parent.members().contains(sub.id()) && eligible(parent, subs, crossed)) {
                return true;
            }
        }
        return false;
    }

    private static Block frame(FlowSubgraph sub, Map<String, FlowSubgraph> subs, Map<String, double[]> sizes,
            Flowchart chart, String parentDirection) {
        String direction = sub.direction().map(Enum::name).orElse(parentDirection);
        List<SubgraphBlockLayout.Item> items = new ArrayList<>();
        Map<String, Block> children = new HashMap<>();
        Map<String, String> owner = new HashMap<>();
        for (String member : sub.members()) {
            double[] size = sizes.get(member);
            if (subs.containsKey(member)) {
                Block child = frame(subs.get(member), subs, sizes, chart, direction);
                children.put(member, child);
                size = new double[] {child.width(), child.height()};
                for (String id : child.rects().keySet()) {
                    owner.put(id, member);
                }
            } else if (size == null) {
                continue;
            }
            owner.put(member, member);
            items.add(new SubgraphBlockLayout.Item(member, size[0], size[1]));
        }
        List<SubgraphBlockLayout.Link> links = new ArrayList<>();
        for (FlowEdge edge : chart.edges()) {
            String from = owner.get(edge.from());
            String to = owner.get(edge.to());
            if (from != null && to != null) {
                double[] label = NaiveLayout.rankLabelSize(edge, chart.config().htmlLabels());
                boolean vertical = direction.equals("TB") || direction.equals("BT");
                links.add(new SubgraphBlockLayout.Link(from, to, label[vertical ? 1 : 0]));
            }
        }
        SubgraphBlockLayout.Block block = SubgraphBlockLayout.layout(items, links, direction);
        double[] f = ClusterFrame.of(List.of(new double[] {0, 0, block.width(), block.height()}),
                chart.config().htmlLabels());
        Map<String, double[]> rects = new LinkedHashMap<>();
        double width = titledWidth(sub, f[2]);
        double shift = shift(sub, direction, width - f[2]);
        rects.put(sub.id(), new double[] {0, 0, width, f[3]});
        for (SubgraphBlockLayout.Item item : items) {
            Point c = block.centers().get(item.id());
            double x = c.x() - item.width() / 2 - f[0] + shift;
            double y = c.y() - item.height() / 2 - f[1];
            Block child = children.get(item.id());
            if (child == null) {
                rects.put(item.id(), new double[] {x, y, item.width(), item.height()});
                continue;
            }
            for (Map.Entry<String, double[]> e : child.rects().entrySet()) {
                double[] r = e.getValue();
                rects.put(e.getKey(), new double[] {x + r[0], y + r[1], r[2], r[3]});
            }
        }
        return new Block(width, f[3], rects);
    }

    /** The frame width, at least the unwrapped title width plus the group padding. */
    private static double titledWidth(FlowSubgraph sub, double width) {
        double title = TextMeasurer.width(LabelText.parse(sub.title()).plainText(), TITLE_FONT_SIZE);
        return Math.max(width, title + TITLE_PADDING);
    }

    /**
     * How far the members move right in a frame widened by {@code extra}. ELK's default content alignment keeps
     * them at the start of the layout, which is the right side when an inherited direction is {@code RL}. A
     * subgraph with its own direction is laid out separately and keeps them on the left.
     */
    private static double shift(FlowSubgraph sub, String direction, double extra) {
        return direction.equals("RL") && sub.direction().isEmpty() ? extra : 0;
    }

    /**
     * Members that the line of a leaving crossing edge has on its right: those that the same member reaches by
     * an edge declared after the crossing edge and before another leaving edge of that member. The lines of the
     * member then stand on both sides, in declaration order.
     */
    private static List<String> precedes(List<FlowEdge> edges, boolean[] feedback, Map<String, String> owner,
            int crossing) {
        String source = leavingSource(edges.get(crossing), feedback[crossing], owner);
        List<String> result = new ArrayList<>();
        List<String> pending = new ArrayList<>();
        for (int i = crossing + 1; source != null && i < edges.size(); i++) {
            FlowEdge edge = edges.get(i);
            if (source.equals(leavingSource(edge, feedback[i], owner))) {
                result.addAll(pending);
                pending.clear();
            } else if (source.equals(owner.get(edge.from())) && owner.containsKey(edge.to())) {
                pending.add(owner.get(edge.to()));
            }
        }
        return result;
    }

    /** The member a crossing edge leaves the subgraph from, or null if the edge does not leave it. */
    private static String leavingSource(FlowEdge edge, boolean reversed, Map<String, String> owner) {
        String from = owner.get(reversed ? edge.to() : edge.from());
        String to = owner.get(reversed ? edge.from() : edge.to());
        return to == null ? from : null;
    }

    /**
     * A laid out crossed subgraph.
     *
     * @param block the frame and the rects of the members
     * @param ports position of the border port dummy of each crossing edge, by index in
     *     {@link Flowchart#edges()}, relative to the top-left corner of the frame; it lies on the frame border
     *     on the side the edge crosses
     */
    record CrossedBlock(Block block, Map<Integer, Point> ports) {
    }

    /**
     * Lays out the interior of one subgraph whose crossing edges end on direct members. A nested crossed
     * subgraph is laid out first and gets 10 px of margin on every side its crossing edges use. A crossing
     * edge flagged by {@link SubgraphFeedbackEdges} counts with its reversed direction.
     *
     * @param chart the flowchart
     * @param sub the subgraph
     * @param sizes {width, height, ...} of every node, by id
     * @return the frame, the member rects and the port dummies
     */
    static CrossedBlock crossedInterior(Flowchart chart, FlowSubgraph sub, Map<String, double[]> sizes) {
        String direction = chart.direction().name();
        boolean vertical = direction.equals("TB") || direction.equals("BT");
        boolean reversed = direction.equals("RL") || direction.equals("BT");
        Map<String, FlowSubgraph> subs = new HashMap<>();
        for (FlowSubgraph s : chart.subgraphs()) {
            subs.put(s.id(), s);
        }
        Map<String, Boolean> crossedSubs = SubgraphBoundaries.crossed(chart);
        List<SubgraphBlockLayout.Item> items = new ArrayList<>();
        Map<String, CrossedBlock> children = new HashMap<>();
        Map<String, String> owner = new HashMap<>();
        for (String member : sub.members()) {
            double[] size = sizes.get(member);
            if (size != null) {
                items.add(new SubgraphBlockLayout.Item(member, size[0], size[1]));
                owner.put(member, member);
            } else if (subs.containsKey(member) && crossedSubs.getOrDefault(member, false)) {
                CrossedBlock child = crossedInterior(chart, subs.get(member), sizes);
                children.put(member, child);
                for (String id : child.block().rects().keySet()) {
                    owner.put(id, member);
                }
                items.add(new SubgraphBlockLayout.Item(member, child.block().width(), child.block().height()));
            }
        }
        List<SubgraphBlockLayout.Link> links = new ArrayList<>();
        List<SubgraphBlockLayout.Crossing> crossings = new ArrayList<>();
        List<Integer> edgeIndex = new ArrayList<>();
        List<FlowEdge> edges = chart.edges();
        boolean[] feedback = SubgraphFeedbackEdges.find(chart);
        for (int i = 0; i < edges.size(); i++) {
            FlowEdge edge = edges.get(i);
            String from = owner.get(edge.from());
            String to = owner.get(edge.to());
            if (from != null && to != null) {
                if (!from.equals(to)) {
                    double[] label = NaiveLayout.rankLabelSize(edge, chart.config().htmlLabels());
                    links.add(new SubgraphBlockLayout.Link(from, to, label[vertical ? 1 : 0]));
                }
            } else if (from != null || to != null) {
                // a feedback edge is laid out reversed, so it crosses the border on the other side
                crossings.add(new SubgraphBlockLayout.Crossing(from != null ? from : to,
                        (to != null) != feedback[i], precedes(edges, feedback, owner, i)));
                edgeIndex.add(i);
            }
        }
        // ELK adds 10 px per crossed border level between the frames, on the side the crossing edge uses
        Map<String, double[]> pad = new HashMap<>();
        for (SubgraphBlockLayout.Crossing c : crossings) {
            if (children.containsKey(c.member())) {
                double[] p = pad.computeIfAbsent(c.member(), k -> new double[2]);
                p[c.entering() != reversed ? 0 : 1] = CROSSED_BORDER_LEVEL;
            }
        }
        for (int i = 0; i < items.size(); i++) {
            SubgraphBlockLayout.Item item = items.get(i);
            double[] p = pad.get(item.id());
            if (p != null) {
                double extra = p[0] + p[1];
                items.set(i, new SubgraphBlockLayout.Item(item.id(), item.width() + (vertical ? 0 : extra),
                        item.height() + (vertical ? extra : 0)));
            }
        }
        SubgraphBlockLayout.CrossedBlock placed = SubgraphBlockLayout.layoutCrossed(items, links, crossings, direction);
        SubgraphBlockLayout.Block block = placed.block();
        double[] f = ClusterFrame.of(List.of(new double[] {0, 0, block.width(), block.height()}),
                chart.config().htmlLabels());
        Map<String, double[]> rects = new LinkedHashMap<>();
        double width = titledWidth(sub, f[2]);
        // its own direction is ignored, so the members stay at the start of the chart's layout
        double shift = direction.equals("RL") ? width - f[2] : 0;
        rects.put(sub.id(), new double[] {0, 0, width, f[3]});
        for (SubgraphBlockLayout.Item item : items) {
            Point c = block.centers().get(item.id());
            double x = c.x() - item.width() / 2 - f[0] + shift;
            double y = c.y() - item.height() / 2 - f[1];
            CrossedBlock child = children.get(item.id());
            if (child == null) {
                rects.put(item.id(), new double[] {x, y, item.width(), item.height()});
                continue;
            }
            double low = pad.getOrDefault(item.id(), new double[2])[0];
            for (Map.Entry<String, double[]> e : child.block().rects().entrySet()) {
                double[] r = e.getValue();
                rects.put(e.getKey(), new double[] {x + r[0] + (vertical ? 0 : low), y + r[1] + (vertical ? low : 0),
                        r[2], r[3]});
            }
        }
        Map<Integer, Point> ports = new LinkedHashMap<>();
        for (int k = 0; k < crossings.size(); k++) {
            double cross = placed.ports().get(k) + (vertical ? shift - f[0] : -f[1]);
            boolean start = crossings.get(k).entering() != reversed;
            double border = start ? 0 : (vertical ? f[3] : width);
            ports.put(edgeIndex.get(k), vertical ? new Point(cross, border) : new Point(border, cross));
        }
        return new CrossedBlock(new Block(width, f[3], rects), ports);
    }
}
