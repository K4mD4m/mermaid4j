// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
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
        rects.put(sub.id(), new double[] {0, 0, f[2], f[3]});
        for (SubgraphBlockLayout.Item item : items) {
            Point c = block.centers().get(item.id());
            double x = c.x() - item.width() / 2 - f[0];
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
        return new Block(f[2], f[3], rects);
    }
}
