// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

/**
 * Options for {@link Mermaid#render(String, RenderOptions)} and
 * {@link Mermaid#renderPng(String, RenderOptions)}. Instances are immutable; the
 * {@code with} methods return modified copies. The defaults follow Mermaid: 50000 characters of
 * text and 500 edges, plus 2000 nodes and a subgraph nesting depth of 50, and a PNG canvas of at most
 * 16777216 pixels.
 *
 * <p>Raising a limit lets the caller accept larger untrusted input at the cost of more CPU and
 * memory. Exceeding a limit throws {@link MermaidLimitException}.
 */
public final class RenderOptions {

    private static final RenderOptions DEFAULTS = new RenderOptions(50_000, 500, 2_000, 50, 16_777_216);

    private final int maxTextSize;
    private final int maxEdges;
    private final int maxNodes;
    private final int maxSubgraphDepth;
    private final int maxPngPixels;

    private RenderOptions(int maxTextSize, int maxEdges, int maxNodes, int maxSubgraphDepth,
            int maxPngPixels) {
        this.maxTextSize = maxTextSize;
        this.maxEdges = maxEdges;
        this.maxNodes = maxNodes;
        this.maxSubgraphDepth = maxSubgraphDepth;
        this.maxPngPixels = maxPngPixels;
    }

    /**
     * Returns the default options.
     *
     * @return options with the default limits
     */
    public static RenderOptions defaults() {
        return DEFAULTS;
    }

    /**
     * Returns the maximum definition length.
     *
     * @return the limit in characters
     */
    public int maxTextSize() {
        return maxTextSize;
    }

    /**
     * Returns the maximum number of edges.
     *
     * @return the edge limit
     */
    public int maxEdges() {
        return maxEdges;
    }

    /**
     * Returns the maximum number of nodes.
     *
     * @return the node limit
     */
    public int maxNodes() {
        return maxNodes;
    }

    /**
     * Returns the maximum subgraph nesting depth.
     *
     * @return the depth limit
     */
    public int maxSubgraphDepth() {
        return maxSubgraphDepth;
    }

    /**
     * Returns a copy with another text size limit.
     *
     * @param value the maximum definition length in characters, not negative
     * @return the new options
     * @throws IllegalArgumentException if {@code value} is negative
     */
    public RenderOptions withMaxTextSize(int value) {
        return new RenderOptions(check(value), maxEdges, maxNodes, maxSubgraphDepth, maxPngPixels);
    }

    /**
     * Returns a copy with another edge limit.
     *
     * @param value the maximum number of edges, not negative
     * @return the new options
     * @throws IllegalArgumentException if {@code value} is negative
     */
    public RenderOptions withMaxEdges(int value) {
        return new RenderOptions(maxTextSize, check(value), maxNodes, maxSubgraphDepth, maxPngPixels);
    }

    /**
     * Returns a copy with another node limit.
     *
     * @param value the maximum number of nodes, not negative
     * @return the new options
     * @throws IllegalArgumentException if {@code value} is negative
     */
    public RenderOptions withMaxNodes(int value) {
        return new RenderOptions(maxTextSize, maxEdges, check(value), maxSubgraphDepth, maxPngPixels);
    }

    /**
     * Returns a copy with another subgraph depth limit.
     *
     * @param value the maximum nesting depth, not negative
     * @return the new options
     * @throws IllegalArgumentException if {@code value} is negative
     */
    public RenderOptions withMaxSubgraphDepth(int value) {
        return new RenderOptions(maxTextSize, maxEdges, maxNodes, check(value), maxPngPixels);
    }

    /**
     * Returns the maximum PNG canvas size.
     *
     * @return the limit in pixels, width times height
     */
    public int maxPngPixels() {
        return maxPngPixels;
    }

    /**
     * Returns a copy with another PNG size limit. The default is 16777216 pixels (4096 by 4096). The
     * limit is checked before the image is allocated by {@link Mermaid#renderPng(String, RenderOptions)}.
     *
     * @param value the maximum canvas size in pixels, not negative
     * @return the new options
     * @throws IllegalArgumentException if {@code value} is negative
     */
    public RenderOptions withMaxPngPixels(int value) {
        return new RenderOptions(maxTextSize, maxEdges, maxNodes, maxSubgraphDepth, check(value));
    }

    private static int check(int value) {
        if (value < 0) {
            throw new IllegalArgumentException("limit must not be negative: " + value);
        }
        return value;
    }
}
