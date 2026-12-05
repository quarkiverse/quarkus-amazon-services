package io.quarkiverse.amazon.common.deployment.spi;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

import io.quarkiverse.amazon.common.runtime.DevServicesBuildTimeConfig;
import io.quarkus.builder.item.MultiBuildItem;

/**
 * Contributes an AWS service to a shared Dev Services stack. The selected backend (Floci, MiniStack, LocalStack or Moto)
 * consumes matching contributions, starts or reuses the container, and applies their provisioning and client configuration.
 */
public final class DevServicesAwsStackProviderBuildItem extends MultiBuildItem {
    private final String serviceName;
    private final DevServicesAwsStackExtensionProvider devProvider;
    private final DevServicesBuildTimeConfig config;

    /**
     * Constructor
     *
     * @param serviceName the AWS service name (e.g., "s3", "sqs")
     * @param config configuration for this service
     * @param devProvider provider to configure the container and get client configuration properties
     */
    public DevServicesAwsStackProviderBuildItem(String serviceName,
            DevServicesBuildTimeConfig config,
            DevServicesAwsStackExtensionProvider devProvider) {
        this.serviceName = serviceName;
        this.config = config;
        this.devProvider = devProvider;
    }

    public String getServiceName() {
        return serviceName;
    }

    /** Service-owned provisioning shared by both new and reused containers. */
    public DevServicesAwsStackProviderBuildItem(String serviceName, DevServicesBuildTimeConfig config,
            BiConsumer<DevServicesBuildTimeConfig, AwsStackContainer> prepare,
            Function<AwsStackContainer, Map<String, String>> clientConfig) {
        this.serviceName = serviceName;
        this.config = config;
        this.devProvider = new DevServicesAwsStackExtensionProvider() {
            @Override
            public void prepareAwsStackContainer(AwsStackContainer stack) {
                prepare.accept(DevServicesAwsStackProviderBuildItem.this.config, stack);
            }

            @Override
            public Function<AwsStackContainer, Map<String, String>> getClientConfig() {
                return clientConfig;
            }
        };
    }

    public DevServicesAwsStackExtensionProvider getDevProvider() {
        return devProvider;
    }

    public DevServicesBuildTimeConfig getConfig() {
        return config;
    }
}
