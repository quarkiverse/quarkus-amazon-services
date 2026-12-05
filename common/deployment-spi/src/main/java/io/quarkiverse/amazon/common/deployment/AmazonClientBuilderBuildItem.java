package io.quarkiverse.amazon.common.deployment;

import io.quarkus.builder.item.MultiBuildItem;

/**
 * Signals that the configured builder of a client is registered as a service of type {@link #getBuilderClass()} named
 * {@link #getClientName()}.
 */
public final class AmazonClientBuilderBuildItem extends MultiBuildItem {
    private final Class<?> builderClass;
    private final String clientName;
    private final boolean hasOpenTelemetry;

    public AmazonClientBuilderBuildItem(Class<?> builderClass, String clientName, boolean hasOpenTelemetry) {
        this.builderClass = builderClass;
        this.clientName = clientName;
        this.hasOpenTelemetry = hasOpenTelemetry;
    }

    public Class<?> getBuilderClass() {
        return builderClass;
    }

    public String getClientName() {
        return clientName;
    }

    public boolean hasOpenTelemetry() {
        return hasOpenTelemetry;
    }
}
