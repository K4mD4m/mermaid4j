// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

/**
 * The placed box of a subgraph.
 *
 * @param id the subgraph id
 * @param x the left edge
 * @param y the top edge
 * @param width the box width
 * @param height the box height
 * @param titleWidth the width of the title text box
 * @param titleHeight the height of the title text box
 */
public record ClusterBox(String id, double x, double y, double width, double height, double titleWidth,
        double titleHeight) {
}
