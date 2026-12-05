package io.quarkiverse.amazon.common.deployment;

import org.jboss.jandex.DotName;

import io.quarkus.builder.item.MultiBuildItem;

/**
 * Signals that the async transport builder of an extension is registered as an {@code AmazonClientAsyncTransport} service named
 * after
 * its config name.
 */
public final class AmazonClientAsyncTransportBuildItem extends MultiBuildItem {

    private final String awsClientName;
    private final DotName className;

    public AmazonClientAsyncTransportBuildItem(String awsClientName, DotName className) {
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
