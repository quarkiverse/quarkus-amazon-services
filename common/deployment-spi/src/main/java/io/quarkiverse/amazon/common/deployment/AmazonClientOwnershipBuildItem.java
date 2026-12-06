package io.quarkiverse.amazon.common.deployment;

import java.util.Set;

import org.jboss.jandex.DotName;

import io.quarkus.builder.item.MultiBuildItem;

/** Declares a standard client pair owned by a service-specific extension. */
public final class AmazonClientOwnershipBuildItem extends MultiBuildItem {
    private final Set<DotName> clientTypes;

    public AmazonClientOwnershipBuildItem(DotName syncClient, DotName asyncClient) {
        clientTypes = Set.of(syncClient, asyncClient);
    }

    public Set<DotName> getClientTypes() {
        return clientTypes;
    }
}
