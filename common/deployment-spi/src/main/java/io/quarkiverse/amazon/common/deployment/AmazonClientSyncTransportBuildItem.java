package io.quarkiverse.amazon.common.deployment;

import org.jboss.jandex.DotName;

import io.quarkus.builder.item.MultiBuildItem;

/**
 * Signals that the sync transport builder of an extension is registered as an {@code AmazonClientSyncTransport} service named
 * after
 * its config name.
 */
public final class AmazonClientSyncTransportBuildItem extends MultiBuildItem {

    private final String awsClientName;
    private final DotName className;

    public AmazonClientSyncTransportBuildItem(String awsClientName, DotName className) {
        this.awsClientName = awsClientName;
        this.className = className;
    }

    public String getAwsClientName() {
        return awsClientName;
    }

    public DotName getClassName() {
        return className;
    }
}
