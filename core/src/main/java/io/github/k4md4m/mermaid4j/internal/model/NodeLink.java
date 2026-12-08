// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The target of a {@code click} statement: either a URL or a callback. The values are exactly as
 * written in the source and are untrusted; output code must only emit {@code http} and
 * {@code https} URLs and never emits callbacks.
 *
 * @param url the link URL, if the statement is a link
 * @param target the link target such as {@code _blank}, if given
 * @param callback the callback name, if the statement is a callback
 * @param callbackArgs the callback arguments, empty when none were given
 */
public record NodeLink(Optional<String> url, Optional<String> target, Optional<String> callback,
        List<String> callbackArgs) {

    /** Validates the link. */
    public NodeLink {
        Objects.requireNonNull(url, "url");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(callback, "callback");
        callbackArgs = List.copyOf(callbackArgs);
    }
}
