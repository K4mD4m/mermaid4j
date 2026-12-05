// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

/** The basic flowchart node shapes, named after Mermaid's shape types. */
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
    INV_TRAPEZOID
}
