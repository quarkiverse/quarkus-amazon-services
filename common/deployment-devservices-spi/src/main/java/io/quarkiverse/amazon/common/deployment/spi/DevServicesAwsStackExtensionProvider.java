package io.quarkiverse.amazon.common.deployment.spi;

import java.util.Map;
import java.util.function.Function;

/**
 * Provider interface for configuring stack containers and getting client properties.
 * <p>
 * Allows service-specific customization of stack container configuration and
 * AWS SDK client properties.
 * </p>
 */
public interface DevServicesAwsStackExtensionProvider {

    /**
     * Provision resources in a new or discovered stack container.
     * <p>
     * This method runs after startup or discovery, allowing service-specific
     * initialization such as creating S3 buckets or DynamoDB tables.
     * </p>
     *
     * @param awsStack The stack container
     */
    void prepareAwsStackContainer(AwsStackContainer awsStack);

    /**
     * Get client configuration properties for a stack container.
     * <p>
     * This method retrieves the AWS SDK client configuration for a running container
     * without any side effects. It is used by the dev services config provider to
     * dynamically supply configuration at runtime.
     * </p>
     *
     * @return properties to configure the AWS SDK client
     */
    Function<AwsStackContainer, Map<String, String>> getClientConfig();
}
