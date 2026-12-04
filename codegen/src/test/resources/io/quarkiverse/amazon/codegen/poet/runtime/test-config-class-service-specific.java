package io.quarkiverse.amazon.ecr.runtime;

import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.HasAmazonClientRuntimeConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefaults;
import io.smallrye.config.WithParentName;
import io.smallrye.config.WithUnnamedKey;
import java.util.Map;
import java.util.Optional;
import software.amazon.awssdk.annotations.Generated;
import software.amazon.awssdk.awscore.endpoints.AccountIdEndpointMode;

@Generated("io.quarkiverse.amazon:codegen")
@ConfigMapping(prefix = "quarkus.ecr")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface EcrConfig extends HasAmazonClientRuntimeConfig {
    /**
     * Sync HTTP transport configurations
     */
    @ConfigDocSection
    SyncHttpClientConfig syncClient();

    /**
     * Async HTTP transport configurations
     */
    @ConfigDocSection
    AsyncHttpClientConfig asyncClient();

    /**
     * AWS SDK client configurations
     */
    @ConfigDocMapKey("client-name")
    @WithParentName
    @WithDefaults
    @WithUnnamedKey(ClientUtil.DEFAULT_CLIENT_NAME)
    @ConfigDocSection
    Map<String, ServiceClientConfig> serviceClients();

    default Optional<String> serviceType() {
        return serviceType(ClientUtil.DEFAULT_CLIENT_NAME);
    }

    default Optional<String> serviceType(String clientName) {
        var defaults = serviceClients().get(ClientUtil.DEFAULT_CLIENT_NAME);
        var client = serviceClients().getOrDefault(clientName, defaults);
        return client.serviceType().or(defaults::serviceType);
    }

    default Optional<Boolean> checksumValidationEnabled() {
        return checksumValidationEnabled(ClientUtil.DEFAULT_CLIENT_NAME);
    }

    default Optional<Boolean> checksumValidationEnabled(String clientName) {
        var defaults = serviceClients().get(ClientUtil.DEFAULT_CLIENT_NAME);
        var client = serviceClients().getOrDefault(clientName, defaults);
        return client.checksumValidationEnabled().or(defaults::checksumValidationEnabled);
    }

    default Optional<AccountIdEndpointMode> accountIdEndpointMode() {
        return accountIdEndpointMode(ClientUtil.DEFAULT_CLIENT_NAME);
    }

    default Optional<AccountIdEndpointMode> accountIdEndpointMode(String clientName) {
        var defaults = serviceClients().get(ClientUtil.DEFAULT_CLIENT_NAME);
        var client = serviceClients().getOrDefault(clientName, defaults);
        return client.accountIdEndpointMode().or(defaults::accountIdEndpointMode);
    }

    default Optional<String> sigv4aSigningRegionSet() {
        return sigv4aSigningRegionSet(ClientUtil.DEFAULT_CLIENT_NAME);
    }

    default Optional<String> sigv4aSigningRegionSet(String clientName) {
        var defaults = serviceClients().get(ClientUtil.DEFAULT_CLIENT_NAME);
        var client = serviceClients().getOrDefault(clientName, defaults);
        return client.sigv4aSigningRegionSet().or(defaults::sigv4aSigningRegionSet);
    }

    @ConfigGroup
    interface ServiceClientConfig {
        /**
         * The service endpoint type.
         * <p>
         * If not set, the AWS SDK default is used.
         */
        Optional<String> serviceType();

        /**
         * Enable checksum validation.
         * <p>
         * If not set, the AWS SDK default is used.
         */
        Optional<Boolean> checksumValidationEnabled();

        /**
         * Sets the behavior when account ID based endpoints are created. See {@link AccountIdEndpointMode} for values
         * <p>
         * If not set, the AWS SDK default is used.
         */
        Optional<AccountIdEndpointMode> accountIdEndpointMode();

        /**
         * Comma-separated regions used for SigV4a signing. Use * for all regions.
         * <p>
         * If not set, the AWS SDK default is used.
         */
        Optional<String> sigv4aSigningRegionSet();
    }
}
