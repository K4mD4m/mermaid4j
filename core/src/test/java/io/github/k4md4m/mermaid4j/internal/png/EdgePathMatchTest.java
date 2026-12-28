// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute;
import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.NaiveLayout;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import io.github.k4md4m.mermaid4j.internal.render.EdgeHops;
import io.github.k4md4m.mermaid4j.internal.render.FlowchartSvg;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The SVG output writes the line that the PNG output draws. */
class EdgePathMatchTest {

    @Test
    void matchesOnBends() {
        assertTrue(compare("flowchart TB\nA-->B\nA-->C").contains("Q"));
    }

    @Test
    void matchesOnHops() {
        assertTrue(compare("flowchart TB\nA-->C\nA-->D\nB-->C\nB-->D").contains(" A"));
    }

    @Test
    void matchesOnLinearDagreEdges() {
        String d = compare("---\nconfig:\n  layout: dagre\n---\nflowchart TB\nA e1@--> B\ne1@{ curve: linear }");
        assertTrue(d.contains("L") && !d.contains("C"), d);
    }

    /** Compares every edge and returns the SVG path data of all of them. */
    private static String compare(String source) {
        Flowchart chart = FlowchartParser.parse(source);
        Layout layout = NaiveLayout.layout(chart);
        Matcher d = Pattern.compile(" d=\"(M[^\"]*)\"[^>]*data-edge").matcher(FlowchartSvg.render(chart, layout));
        Map<Integer, List<EdgeHops.Hop>> hops = EdgeHops.find(layout.edges());
        StringBuilder all = new StringBuilder();
        int position = 0;
        for (EdgeRoute route : layout.edges()) {
            assertTrue(d.find());
            Path2D png = EdgePainter.path(chart, chart.edges().get(route.index()), route,
                    hops.getOrDefault(position++, List.of()));
            List<double[]> expected = segments(png);
            List<double[]> actual = segments(read(d.group(1)));
            assertEquals(expected.size(), actual.size(), d.group(1));
            for (int i = 0; i < expected.size(); i++) {
                assertArrayEquals(expected.get(i), actual.get(i), 0.01, d.group(1));
            }
            all.append(d.group(1));
        }
        return all.toString();
    }

    private static Path2D read(String data) {
        Path2D.Double path = new Path2D.Double();
        Matcher m = Pattern.compile("([MLQCA])([^MLQCA]*)").matcher(data);
        while (m.find()) {
            double[] n = java.util.Arrays.stream(m.group(2).trim().split("[ ,]+"))
                    .mapToDouble(Double::parseDouble).toArray();
            switch (m.group(1)) {
                case "M" -> path.moveTo(n[0], n[1]);
                case "L" -> path.lineTo(n[0], n[1]);
                case "Q" -> path.quadTo(n[0], n[1], n[2], n[3]);
                case "C" -> path.curveTo(n[0], n[1], n[2], n[3], n[4], n[5]);
                default -> {
                    // A half circle: radii, rotation, two flags and the end; sweep 1 is clockwise on screen.
                    double cx = (path.getCurrentPoint().getX() + n[5]) / 2;
                    double cy = (path.getCurrentPoint().getY() + n[6]) / 2;
                    double start = Math.toDegrees(Math.atan2(cy - path.getCurrentPoint().getY(),
                            path.getCurrentPoint().getX() - cx));
                    path.append(new Arc2D.Double(cx - n[0], cy - n[1], 2 * n[0], 2 * n[1], start,
                            n[4] == 1 ? -180 : 180, Arc2D.OPEN), true);
                }
            }
        }
        return path;
    }

    private static List<double[]> segments(Path2D path) {
        List<double[]> out = new ArrayList<>();
        double[] c = new double[6];
        for (PathIterator it = path.getPathIterator(null); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            int size = type == PathIterator.SEG_CUBICTO ? 6 : type == PathIterator.SEG_QUADTO ? 4 : 2;
            double[] segment = new double[size + 1];
            segment[0] = type;
            System.arraycopy(c, 0, segment, 1, size);
            out.add(segment);
        }
        return out;
    }
}
