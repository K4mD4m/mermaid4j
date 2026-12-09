// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.LabelType;

/** A label text together with the way it was written. */
record Labels(String text, LabelType type) {

    /** Reads {@code "text"} as a string and {@code "`text`"} as Markdown; other input is plain text. */
    static Labels of(String s) {
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return ofInner(s.substring(1, s.length() - 1));
        }
        return new Labels(s, LabelType.TEXT);
    }

    /** Classifies the text found between a pair of double quotes. */
    static Labels ofInner(String inner) {
        if (inner.length() >= 2 && inner.startsWith("`") && inner.endsWith("`")) {
            return new Labels(inner.substring(1, inner.length() - 1), LabelType.MARKDOWN);
        }
        return new Labels(inner, LabelType.STRING);
    }
}
