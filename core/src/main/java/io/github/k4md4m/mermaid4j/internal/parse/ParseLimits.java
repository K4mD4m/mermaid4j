// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

/**
 * Input limits enforced while parsing.
 *
 * @param maxTextSize maximum definition length in characters
 * @param maxEdges maximum number of edges
 * @param maxNodes maximum number of nodes
 * @param maxSubgraphDepth maximum subgraph nesting depth
 */
public record ParseLimits(int maxTextSize, int maxEdges, int maxNodes, int maxSubgraphDepth) {

    /** The defaults: Mermaid's text size and edge limits, 2000 nodes, depth 50. */
    public static final ParseLimits DEFAULTS = new ParseLimits(50_000, 500, 2_000, 50);
}
