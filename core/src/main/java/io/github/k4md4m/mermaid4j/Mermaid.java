// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

import java.util.Objects;

/**
 * Entry point for rendering Mermaid diagrams.
 *
 * <p>Rendering is not implemented yet; this class fixes the shape of the public API.
 */
public final class Mermaid {

    private Mermaid() {
    }

    /**
     * Renders a Mermaid diagram definition to an SVG document.
     *
     * @param definition the diagram source in Mermaid syntax
     * @return the rendered SVG document
     * @throws NullPointerException if {@code definition} is {@code null}
     * @throws UnsupportedOperationException always, until rendering is implemented
     */
    public static String render(String definition) {
        Objects.requireNonNull(definition, "definition");
        throw new UnsupportedOperationException("Rendering is not implemented yet");
    }
}
