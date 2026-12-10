// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

/** Writes the fixed skeleton of a flowchart SVG: root element, markers and the four content groups. */
public final class FlowchartSvg {

    private static final String SVG_ID = "my-svg";
    private static final String MARKER_PREFIX = SVG_ID + "_flowchart-v2-";
    private static final String ARROW_PATH = "arrowMarkerPath";
    private static final double PADDING = 8;

    private FlowchartSvg() {}

    /**
     * Renders an empty flowchart for the given content bounding box.
     *
     * @param x left edge of the content
     * @param y top edge of the content
     * @param width content width
     * @param height content height
     * @return the SVG document
     */
    public static String render(double x, double y, double width, double height) {
        double vw = width + 2 * PADDING;
        String viewBox = num(x - PADDING) + " " + num(y - PADDING) + " " + num(vw) + " " + num(height + 2 * PADDING);
        SvgWriter w = new SvgWriter();
        w.start(
                "svg",
                "id", SVG_ID,
                "width", "100%",
                "xmlns", "http://www.w3.org/2000/svg",
                "xmlns:xlink", "http://www.w3.org/1999/xlink",
                "class", "flowchart",
                "style", "max-width: " + maxWidth(vw) + "px; background-color: white;",
                "viewBox", viewBox,
                "role", "graphics-document document",
                "aria-roledescription", "flowchart-v2");
        w.start("g");
        markers(w);
        w.start("g", "class", "root");
        for (String[] group : new String[][] {
            {"clusters"}, {"edges edgePaths"}, {"edgeLabels"}, {"nodes"}
        }) {
            w.start("g", "class", group[0]).end();
        }
        w.end().end().end();
        return w.finish();
    }

    private static void markers(SvgWriter w) {
        for (String kind : new String[] {"point", "circle", "cross"}) {
            for (String side : new String[] {"End", "Start"}) {
                marker(w, kind, side, false);
                marker(w, kind, side, true);
            }
        }
    }

    private static void marker(SvgWriter w, String kind, String side, boolean margin) {
        boolean end = side.equals("End");
        String id = MARKER_PREFIX + kind + side + (margin ? "-margin" : "");
        String cls = "marker " + (kind.equals("cross") ? "cross " : "") + "flowchart-v2";
        String[] g; // viewBox, refX, refY, size
        switch (kind) {
            case "point" -> g = margin
                    ? new String[] {"0 0 11.5 14", end ? "11.5" : "1", "7", end ? "10.5" : "11.5", "14"}
                    : new String[] {"0 0 10 10", end ? "5" : "4.5", "5", "8", "8"};
            case "circle" -> g = margin
                    ? new String[] {"0 0 10 10", end ? "12.25" : "-2", "5", "14", "14"}
                    : new String[] {"0 0 10 10", end ? "11" : "-1", "5", "11", "11"};
            default -> g = margin
                    ? new String[] {"0 0 15 15", end ? "17.7" : "-3.5", "7.5", "12", "12"}
                    : new String[] {"0 0 11 11", end ? "12" : "-1", "5.2", "11", "11"};
        }
        w.start(
                "marker",
                "id", id,
                "class", cls,
                "viewBox", g[0],
                "refX", g[1],
                "refY", g[2],
                "markerUnits", "userSpaceOnUse",
                "markerWidth", g[3],
                "markerHeight", g[4],
                "orient", "auto");
        shape(w, kind, end, margin);
        w.end();
    }

    private static void shape(SvgWriter w, String kind, boolean end, boolean margin) {
        String sw = margin ? (kind.equals("cross") ? "2.5" : "0") : (kind.equals("cross") ? "2" : "1");
        String style = "stroke-width: " + sw + "; stroke-dasharray: 1, 0;";
        switch (kind) {
            case "point" -> {
                if (margin && !end) {
                    w.empty("polygon", "points", "0,7 11.5,14 11.5,0", "class", ARROW_PATH, "style", style);
                } else {
                    String d = margin
                            ? "M 0 0 L 11.5 7 L 0 14 z"
                            : end ? "M 0 0 L 10 5 L 0 10 z" : "M 0 5 L 10 10 L 10 0 z";
                    w.empty("path", "d", d, "class", ARROW_PATH, "style", style);
                }
            }
            case "circle" -> w.empty("circle", "cx", "5", "cy", "5", "r", "5", "class", ARROW_PATH, "style", style);
            default -> w.empty(
                    "path",
                    "d", margin ? "M 1,1 L 14,14 M 1,14 L 14,1" : "M 1,1 l 9,9 M 10,1 l -9,9",
                    "class", ARROW_PATH,
                    "style", style);
        }
    }

    /** Formats a number without a trailing {@code .0}. */
    private static String num(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v) : Double.toString(v);
    }

    /** Max width with at most six significant digits. */
    private static String maxWidth(double v) {
        return new java.math.BigDecimal(v)
                .round(new java.math.MathContext(6))
                .stripTrailingZeros()
                .toPlainString();
    }
}
