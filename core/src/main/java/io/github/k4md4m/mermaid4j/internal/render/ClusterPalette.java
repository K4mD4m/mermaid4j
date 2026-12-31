// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import java.awt.Color;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The colours Mermaid's colour themes give to subgraph boxes. Every subgraph takes the next colour pair in
 * declaration order, a parent before its children, and the pairs repeat after twelve.
 */
public final class ClusterPalette {

    /**
     * A fill and stroke colour pair.
     *
     * @param fill the fill colour
     * @param stroke the stroke colour
     */
    public record Pair(Color fill, Color stroke) {
    }

    // The stroke and fill of the data-color-id rules color-0 .. color-11 in the reference stylesheet.
    private static final String[][] PAIRS = {
        {"#E879F9", "#FDF4FF"}, {"#2DD4BF", "#F0FDFA"}, {"#FB923C", "#FFF7ED"}, {"#22D3EE", "#ECFEFF"},
        {"#4ADE80", "#F0FDF4"}, {"#A78BFA", "#F5F3FF"}, {"#F87171", "#FEF2F2"}, {"#FACC15", "#FEFCE8"},
        {"#818CF8", "#EEF2FF"}, {"#A3E635", "#F7FEE7"}, {"#38BDF8", "#F0F9FF"}, {"#FB7185", "#FFF1F2"},
    };

    private ClusterPalette() {
    }

    /**
     * Returns the colour pair of a numbered subgraph.
     *
     * @param index the position of the subgraph in declaration order, from 0
     * @return the colour pair; the palette repeats after {@code 12} entries
     */
    public static Pair pair(int index) {
        String[] p = PAIRS[Math.floorMod(index, PAIRS.length)];
        return new Pair(Color.decode(p[1]), Color.decode(p[0]));
    }

    /** Returns the CSS rules that colour the boxes marked with each {@code data-color-id}. */
    static String styleRules(String svgId) {
        return rules(svgId, true);
    }

    /** Returns the rules of a theme that colours the borders of numbered boxes and keeps their fill. */
    static String strokeStyleRules(String svgId) {
        return rules(svgId, false);
    }

    private static String rules(String svgId, boolean fills) {
        StringBuilder css = new StringBuilder();
        for (int i = 0; i < PAIRS.length; i++) {
            String slot = "#" + svgId + " [data-color-id=\"color-" + i + "\"]";
            String stroke = PAIRS[i][0];
            String colors = "{stroke:" + stroke + ";" + (fills ? "fill:" + PAIRS[i][1] + ";" : "") + "}";
            css.append(slot).append(".cluster rect,").append(slot).append(".node .collapsed-group").append(colors)
                    .append(slot).append(".node .collapsed-indicator{fill:").append(stroke).append(";}")
                    .append(slot).append(".node .collapsed-separator{stroke:").append(stroke).append(";}");
        }
        return css.toString();
    }

    /** Returns the value of the {@code data-color-id} attribute of a numbered subgraph. */
    static String colorId(int index) {
        return "color-" + Math.floorMod(index, PAIRS.length);
    }

    /**
     * Numbers the subgraphs of a flowchart in declaration order. The model lists a nested subgraph before
     * its parent, so the order is rebuilt by walking from the outermost subgraphs down.
     *
     * @param chart the flowchart
     * @return the position of every subgraph id, from 0
     */
    public static Map<String, Integer> indices(Flowchart chart) {
        Set<String> nested = new HashSet<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            nested.addAll(sub.members());
        }
        Map<String, Integer> result = new HashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (!nested.contains(sub.id())) {
                number(chart, sub, result);
            }
        }
        // Subgraphs that only occur in a membership cycle are never reached from a root.
        for (FlowSubgraph sub : chart.subgraphs()) {
            number(chart, sub, result);
        }
        return result;
    }

    private static void number(Flowchart chart, FlowSubgraph sub, Map<String, Integer> result) {
        if (result.containsKey(sub.id())) {
            return;
        }
        result.put(sub.id(), result.size());
        for (FlowSubgraph child : chart.subgraphs()) {
            if (sub.members().contains(child.id())) {
                number(chart, child, result);
            }
        }
    }
}
