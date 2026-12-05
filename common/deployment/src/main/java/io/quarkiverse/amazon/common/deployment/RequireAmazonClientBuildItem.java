package io.quarkiverse.amazon.common.deployment;

import java.util.Optional;

import org.jboss.jandex.DotName;

import io.quarkus.builder.item.MultiBuildItem;

/** Requested SDK client types, from which ordinary clients infer their HTTP transports. */
public final class RequireAmazonClientBuildItem extends MultiBuildItem {
    private final Optional<DotName> syncClassName;
    private final Optional<DotName> asyncClassName;

    public RequireAmazonClientBuildItem(Optional<DotName> syncClassName, Optional<DotName> asyncClassName) {
        this.syncClassName = syncClassName;
        this.asyncClassName = asyncClassName;
    }

    public Optional<DotName> getSyncClassName() {
        return syncClassName;
    }

    public Optional<DotName> getAsyncClassName() {
        return asyncClassName;
    }
}
