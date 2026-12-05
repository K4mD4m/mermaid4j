// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

/** Thrown when a diagram definition is malformed or exceeds a limit. */
public final class ParseException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message the description, including the line number where known
     */
    public ParseException(String message) {
        super(message);
    }
}
