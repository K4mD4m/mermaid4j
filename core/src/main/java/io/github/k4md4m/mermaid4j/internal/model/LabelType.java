// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

/** How a label was written in the source. */
public enum LabelType {
    /** Unquoted text. */
    TEXT,
    /** A double-quoted string. */
    STRING,
    /** A double-quoted string wrapped in backticks, rendered as Markdown. */
    MARKDOWN
}
