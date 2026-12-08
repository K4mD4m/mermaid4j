// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

/**
 * The flowchart node shapes, named after Mermaid's shape types. The first group has bracket syntax;
 * the rest is reached through {@code @{ shape: ... }} metadata.
 */
public enum NodeShape {
    /** {@code [text]} or a bare id. */
    RECT,
    /** {@code (text)}. */
    ROUND,
    /** {@code ([text])}. */
    STADIUM,
    /** {@code [[text]]}. */
    SUBROUTINE,
    /** {@code [(text)]}. */
    CYLINDER,
    /** {@code ((text))}. */
    CIRCLE,
    /** {@code (((text)))}. */
    DOUBLE_CIRCLE,
    /** {@code >text]}. */
    ASYMMETRIC,
    /** {@code {text}}. */
    DIAMOND,
    /** {@code {{text}}}. */
    HEXAGON,
    /** {@code [/text/]}. */
    PARALLELOGRAM,
    /** {@code [\text\]}. */
    PARALLELOGRAM_ALT,
    /** {@code [/text\]}. */
    TRAPEZOID,
    /** {@code [\text/]}. */
    INV_TRAPEZOID,
    /** {@code shape: datastore} metadata shape. */
    DATA_STORE,
    /** {@code shape: folder} metadata shape. */
    FOLDER,
    /** {@code shape: bucket} metadata shape. */
    BUCKET,
    /** {@code shape: console} metadata shape. */
    CONSOLE,
    /** {@code shape: browser} metadata shape. */
    BROWSER,
    /** {@code shape: person} metadata shape. */
    PERSON,
    /** {@code shape: bang} metadata shape. */
    BANG,
    /** {@code shape: cloud} metadata shape. */
    CLOUD,
    /** {@code shape: text} metadata shape. */
    TEXT,
    /** {@code shape: notch-rect} metadata shape. */
    NOTCHED_RECT,
    /** {@code shape: lin-rect} metadata shape. */
    LINED_RECT,
    /** {@code shape: sm-circ} metadata shape. */
    SMALL_CIRCLE,
    /** {@code shape: fr-circ} metadata shape. */
    FRAMED_CIRCLE,
    /** {@code shape: fork} metadata shape. */
    FORK,
    /** {@code shape: hourglass} metadata shape. */
    HOURGLASS,
    /** {@code shape: brace} metadata shape. */
    BRACE_LEFT,
    /** {@code shape: brace-r} metadata shape. */
    BRACE_RIGHT,
    /** {@code shape: braces} metadata shape. */
    BRACES,
    /** {@code shape: bolt} metadata shape. */
    BOLT,
    /** {@code shape: doc} metadata shape. */
    DOCUMENT,
    /** {@code shape: delay} metadata shape. */
    DELAY,
    /** {@code shape: h-cyl} metadata shape. */
    H_CYLINDER,
    /** {@code shape: lin-cyl} metadata shape. */
    LINED_CYLINDER,
    /** {@code shape: curv-trap} metadata shape. */
    CURVED_TRAPEZOID,
    /** {@code shape: div-rect} metadata shape. */
    DIVIDED_RECT,
    /** {@code shape: tri} metadata shape. */
    TRIANGLE,
    /** {@code shape: win-pane} metadata shape. */
    WINDOW_PANE,
    /** {@code shape: f-circ} metadata shape. */
    FILLED_CIRCLE,
    /** {@code shape: notch-pent} metadata shape. */
    NOTCHED_PENTAGON,
    /** {@code shape: flip-tri} metadata shape. */
    FLIPPED_TRIANGLE,
    /** {@code shape: sl-rect} metadata shape. */
    SLOPED_RECT,
    /** {@code shape: docs} metadata shape. */
    STACKED_DOCUMENT,
    /** {@code shape: st-rect} metadata shape. */
    STACKED_RECT,
    /** {@code shape: bow-rect} metadata shape. */
    BOW_RECT,
    /** {@code shape: cross-circ} metadata shape. */
    CROSSED_CIRCLE,
    /** {@code shape: tag-doc} metadata shape. */
    TAGGED_DOCUMENT,
    /** {@code shape: tag-rect} metadata shape. */
    TAGGED_RECT,
    /** {@code shape: flag} metadata shape. */
    FLAG,
    /** {@code shape: lin-doc} metadata shape. */
    LINED_DOCUMENT,
    /** {@code shape: icon}, or {@code icon} metadata without a form. */
    ICON,
    /** {@code shape: icon-square}, or {@code icon} metadata with form {@code square}. */
    ICON_SQUARE,
    /** {@code shape: icon-circle}, or {@code icon} metadata with form {@code circle}. */
    ICON_CIRCLE,
    /** {@code shape: icon-rounded}, or {@code icon} metadata with form {@code rounded}. */
    ICON_ROUNDED,
    /** {@code shape: image}, or {@code img} metadata. */
    IMAGE_SQUARE
}
