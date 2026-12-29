// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.Mermaid;
import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.NaiveLayout;
import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ViewBoxTest {

    private static final Pattern VIEW_BOX = Pattern.compile("viewBox=\"([^\"]+)\"");

    @Test
    void originFollowsTheBangOutline() {
        double[] box = viewBoxOf("flowchart TD\n  B@{ shape: bang, label: \"Boom\" }");
        assertArrayEquals(new double[] {8.875, 6.025, 259.75, 117.25}, box, 0.05);
    }

    @Test
    void originFollowsTheCloudOutline() {
        String source = "flowchart TD\n  B@{ shape: cloud, label: \"Sky\" }";
        double[] box = viewBoxOf(source);
        assertEquals(7.375, box[0], 0.05);
        assertEquals(5.988, box[1], 0.05);
        NodeBox node = NaiveLayout.layout(FlowchartParser.parse(source)).nodes().get(0);
        assertEquals(node.width() + 2 * ViewBox.PADDING, box[2], 0.05);
        assertEquals(node.height() + 2 * ViewBox.PADDING, box[3], 0.05);
    }

    @Test
    void bangBetweenWiderReachingNodesMovesNoEdge() {
        List<NodeBox> nodes = List.of(new NodeBox("A", 50, 50, 100, 100, 0, 0),
                new NodeBox("B", 150, 50, 50, 50, 0, 0), new NodeBox("C", 250, 50, 100, 100, 0, 0));
        ViewBox box = ViewBox.of(FlowchartParser.parse("flowchart LR\nA\nB@{ shape: bang }\nC"),
                new Layout(nodes, List.of(), List.of(), 0, 0, 300, 100));
        assertEquals(new ViewBox(-8, -8, 316, 116), box);
    }

    private static double[] viewBoxOf(String source) {
        Matcher m = VIEW_BOX.matcher(Mermaid.render(source));
        m.find();
        String[] parts = m.group(1).split(" ");
        double[] box = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            box[i] = Double.parseDouble(parts[i]);
        }
        return box;
    }
}
