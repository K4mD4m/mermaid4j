// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.List;
import java.util.Objects;

/**
 * A style class declared with {@code classDef}.
 *
 * @param id the class name
 * @param styles the style declarations such as {@code fill:#f9f}, in source order
 * @param textStyles the declarations that mention {@code color}, with {@code fill} renamed to
 *     {@code bgFill}, as Mermaid derives them for label text
 */
public record ClassDef(String id, List<String> styles, List<String> textStyles) {

    /** Validates the class and makes the lists immutable. */
    public ClassDef {
        Objects.requireNonNull(id, "id");
        styles = List.copyOf(styles);
        textStyles = List.copyOf(textStyles);
    }
}
