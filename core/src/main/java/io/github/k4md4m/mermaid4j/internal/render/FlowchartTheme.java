// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import java.awt.Color;

/**
 * The colours of a flowchart theme, shared by the SVG and the PNG writer. Values are those of the theme files of
 * Mermaid 12.4.1.
 *
 * @param defaultStyle whether the diagram is drawn like theme {@code default}: 1 px strokes, the trebuchet font
 *        stack and one colour for all subgraphs, instead of the neo look of {@code redux-color}
 * @param clusterPalette whether subgraphs take the numbered colours of {@link ClusterPalette} ({@code redux-color})
 * @param borderPalette whether the SVG numbers subgraph borders, which take the stroke colours of
 *        {@link ClusterPalette} on the one fill of the theme ({@code redux-dark-color}); the PNG does not paint
 *        them yet and draws every subgraph with {@code clusterBorder}
 * @param shadows whether the PNG casts the shadow of the neo look; it is white on a dark theme and not drawn
 * @param nodeFill the fill of nodes
 * @param nodeBorder the border of nodes
 * @param line edge lines and arrowheads
 * @param clusterFill the fill of subgraphs; {@code redux-color} paints its PNG from {@link ClusterPalette}
 * @param clusterBorder the border of subgraphs, with the same exception
 * @param clusterTitle subgraph titles
 * @param text label text
 * @param diagramTitle the diagram title in the SVG
 * @param labelBackground the background of HTML edge labels
 * @param svgLabelBackground the PNG background of SVG text edge labels
 * @param mediaLabelBackground the PNG background of icon and image labels
 */
public record FlowchartTheme(boolean defaultStyle, boolean clusterPalette, boolean borderPalette,
        boolean shadows, Ink nodeFill,
        Ink nodeBorder, Ink line, Ink clusterFill, Ink clusterBorder, Ink clusterTitle, Ink text, Ink diagramTitle,
        Ink labelBackground, Color svgLabelBackground, Color mediaLabelBackground) {

    /**
     * One colour in both of its forms.
     *
     * @param css the value written to the SVG stylesheet
     * @param color the colour painted in the PNG
     */
    public record Ink(String css, Color color) {
    }

    private static final Color GREY = new Color(204, 204, 204);
    private static final Color HALF_GREY = new Color(204, 204, 204, 128);

    // The PNG paints subgraph titles of this theme in its text colour, not in the black of the stylesheet.
    private static final FlowchartTheme STANDARD = new FlowchartTheme(false, true, false, true,
            ink("#ffffff", 0xffffff), ink("#28253D", 0x28253d), ink("#000000", 0x000000),
            ink("#F9F9FB", 0xf9f9fb), ink("#BDBCCC", 0xbdbccc), ink("#000000", 0x28253d),
            ink("#28253D", 0x28253d), ink("#28253D", 0x28253d), ink("hsl(-120,0%,80%)", 0xcccccc), HALF_GREY, GREY);

    // The same stylesheet, but every subgraph has the one colour of the theme.
    private static final FlowchartTheme REDUX = new FlowchartTheme(false, false, false, true, STANDARD.nodeFill,
            STANDARD.nodeBorder, STANDARD.line, STANDARD.clusterFill, STANDARD.clusterBorder, STANDARD.clusterTitle,
            STANDARD.text, STANDARD.diagramTitle, STANDARD.labelBackground, STANDARD.svgLabelBackground,
            STANDARD.mediaLabelBackground);

    // The stylesheet of mmdc; stroke widths and fonts are those of redux-color.
    private static final FlowchartTheme REDUX_DARK = new FlowchartTheme(false, false, false, false,
            ink("#111113", 0x111113), ink("#FFFFFF", 0xffffff), ink("#cccccc", 0xcccccc),
            ink("#1E1A2E", 0x1e1a2e), ink("#BDBCCC", 0xbdbccc), ink("rgb(223,224,224)", 0xdfe0e0),
            ink("#e0dfdf", 0xe0dfdf), ink("#ccc", 0xcccccc), ink("hsl(180,1.587%,28.353%)", 0x474949),
            new Color(0x47, 0x49, 0x49, 128), new Color(0x474949));

    // The stylesheet of redux-dark plus coloured subgraph borders.
    private static final FlowchartTheme REDUX_DARK_COLOR = new FlowchartTheme(false, false, true, false,
            REDUX_DARK.nodeFill, REDUX_DARK.nodeBorder, REDUX_DARK.line, REDUX_DARK.clusterFill,
            REDUX_DARK.clusterBorder, REDUX_DARK.clusterTitle, REDUX_DARK.text, REDUX_DARK.diagramTitle,
            REDUX_DARK.labelBackground, REDUX_DARK.svgLabelBackground, REDUX_DARK.mediaLabelBackground);

    // The PNG label backgrounds are rgba(232,232,232) in the layers the reference stacks.
    private static final FlowchartTheme DEFAULT = new FlowchartTheme(true, false, false, false,
            ink("#ECECFF", 0xececff), ink("#9370DB", 0x9370db), ink("#333333", 0x333333),
            ink("#ffffde", 0xffffde), ink("#aaaa33", 0xaaaa33), ink("#333333", 0x333333),
            ink("#333333", 0x333333), ink("#333333", 0x333333),
            new Ink("rgba(232,232,232,0.8)", new Color(232, 232, 232, 222)),
            new Color(232, 232, 232, 102), GREY);

    private static final FlowchartTheme NEUTRAL = opaqueLabels(
            ink("#eee", 0xeeeeee), ink("#999", 0x999999), ink("#666", 0x666666),
            ink("hsl(0,0%,98.92%)", 0xfcfcfc), ink("#707070", 0x707070), ink("#333", 0x333333),
            ink("#000000", 0x000000), ink("white", 0xffffff));

    private static final FlowchartTheme FOREST = opaqueLabels(
            ink("#cde498", 0xcde498), ink("#13540c", 0x13540c), ink("#000000", 0x000000),
            ink("#cdffb2", 0xcdffb2), ink("#6eaa49", 0x6eaa49), ink("#333", 0x333333),
            ink("#000000", 0x000000), ink("#e8e8e8", 0xe8e8e8));

    private static final FlowchartTheme DARK = opaqueLabels(
            ink("#1f2020", 0x1f2020), ink("#ccc", 0xcccccc), ink("lightgrey", 0xd3d3d3),
            ink("hsl(180,1.587%,28.353%)", 0x474949),
            new Ink("rgba(255,255,255,0.25)", new Color(255, 255, 255, 64)), ink("#F9FFFE", 0xf9fffe),
            ink("#ccc", 0xcccccc), ink("hsl(0,0%,34.41%)", 0x585858));

    // The stylesheet has fractional channels; the PNG paints them rounded.
    private static final FlowchartTheme BASE = opaqueLabels(
            ink("#fff4dd", 0xfff4dd), ink("hsl(40.588,60%,83.333%)", 0xeeddbb), ink("#0b0b0b", 0x0b0b0b),
            ink("hsl(220.588,100%,98.333%)", 0xf6f9ff), ink("hsl(220.588,60%,88.333%)", 0xcfdbf3),
            ink("rgb(8.5,5.75,0)", 0x090600), ink("#333", 0x333333), ink("hsl(-79.412,100%,93.333%)", 0xf4ddff));

    /**
     * Returns the theme of a name.
     *
     * @param name the theme name of the diagram configuration
     * @return the theme {@code default}, {@code neutral}, {@code forest}, {@code dark}, {@code base},
     *         {@code redux}, {@code redux-dark} or {@code redux-dark-color}; any other name gives the colours of
     *         {@code redux-color}, the theme used when none is set
     */
    public static FlowchartTheme of(String name) {
        return switch (name) {
            case "default" -> DEFAULT;
            case "neutral" -> NEUTRAL;
            case "forest" -> FOREST;
            case "dark" -> DARK;
            case "base" -> BASE;
            case "redux" -> REDUX;
            case "redux-dark" -> REDUX_DARK;
            case "redux-dark-color" -> REDUX_DARK_COLOR;
            default -> STANDARD;
        };
    }

    /** A theme drawn like {@code default} whose label backgrounds are one opaque colour. */
    private static FlowchartTheme opaqueLabels(Ink nodeFill, Ink nodeBorder, Ink line, Ink clusterFill,
            Ink clusterBorder, Ink clusterTitle, Ink text, Ink background) {
        Color c = background.color();
        // The reference draws the rect behind an SVG text label at half opacity.
        return new FlowchartTheme(true, false, false, false, nodeFill, nodeBorder, line, clusterFill, clusterBorder,
                clusterTitle, text, text, background, new Color(c.getRed(), c.getGreen(), c.getBlue(), 128), c);
    }

    private static Ink ink(String css, int rgb) {
        return new Ink(css, new Color(rgb));
    }
}
