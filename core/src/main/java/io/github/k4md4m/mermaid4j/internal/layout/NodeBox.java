// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

/**
 * The placed box of a node.
 *
 * @param id the node id
 * @param cx the horizontal center
 * @param cy the vertical center
 * @param width the box width
 * @param height the box height
 * @param labelWidth the width of the label text box, 0 if the shape shows no text
 * @param labelHeight the height of the label text box, 0 if the shape shows no text
 */
public record NodeBox(String id, double cx, double cy, double width, double height, double labelWidth,
        double labelHeight) {
}
