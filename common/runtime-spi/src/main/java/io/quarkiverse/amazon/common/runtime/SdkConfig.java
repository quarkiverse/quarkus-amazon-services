package io.quarkiverse.amazon.common.runtime;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.configuration.DurationConverter;
import io.smallrye.config.WithConverter;

/**
 * AWS SDK specific configurations
 */
@ConfigGroup
public interface SdkConfig {
    /** Source of the endpoint setting, used in configuration diagnostics. */
    default String endpointOverrideConfigPrefix(String clientPrefix) {
        return clientPrefix;
    }

    /**
     * The endpoint URI with which the SDK should communicate.
     * <p>
     * If not specified, an appropriate endpoint to be used for the given service and region.
     */
    Optional<URI> endpointOverride();

    /**
     * The amount of time to allow the client to complete the execution of an API call.
     * <p>
     * This timeout covers the entire client execution except for marshalling. This includes request handler execution, all HTTP
     * requests including retries, unmarshalling, etc.
     * <p>
     * This value should always be positive, if present.
     *
     * @see software.amazon.awssdk.core.client.config.ClientOverrideConfiguration#apiCallTimeout()
     **/
    @WithConverter(DurationConverter.class)
    Optional<Duration> apiCallTimeout();

    /**
     * The amount of time to wait for the HTTP request to complete before giving up and timing out.
     * <p>
     * This value should always be positive, if present.
     *
     * @see software.amazon.awssdk.core.client.config.ClientOverrideConfiguration#apiCallAttemptTimeout()
     */
    @WithConverter(DurationConverter.class)
    Optional<Duration> apiCallAttemptTimeout();

    /** Additional HTTP headers. A higher-priority header replaces all values of the same header. */
    @ConfigDocMapKey("header-name")
    Map<String, List<String>> headers();

    /**
     * Application identifier appended to the SDK user agent.
     * <p>
     * If absent, the SDK resolves it from {@code AWS_SDK_UA_APP_ID}, then the profile's {@code sdk_ua_app_id}.
     */
    Optional<String> appId();

    /**
     * SDK profile name, independent of the credentials provider's profile name.
     * <p>
     * If absent, the SDK resolves it from {@code AWS_PROFILE}, then {@code default}.
     */
    Optional<String> defaultProfileName();

    /** Request compression settings. */
    Compression compression();

    /** Retry strategy settings. Absent settings retain the SDK behavior. */
    RetryConfig retry();

    /**
     * sdk client advanced options
     */
    Advanced advanced();

    @ConfigGroup
    public interface Advanced {

        /** Prefix added to the SDK user agent. */
        Optional<String> userAgentPrefix();

        /** Suffix added to the SDK user agent. */
        Optional<String> userAgentSuffix();

        /** Disable endpoint host-prefix injection. */
        @ConfigDocDefault("false")
        Optional<Boolean> disableHostPrefixInjection();

        /**
         * Whether the Quarkus thread pool should be used for scheduling tasks such as async retry attempts and timeout task.
         * <p>
         * When disabled, the default sdk behavior is to create a dedicated thread pool for each client, resulting in
         * competition for CPU resources among these thread pools.
         */
        @ConfigDocDefault("true")
        Optional<Boolean> useQuarkusScheduledExecutorService();
    }

    @ConfigGroup
    interface Compression {
        /**
         * Enable request compression where supported by the operation.
         * <p>
         * If absent, the SDK resolves it from {@code AWS_DISABLE_REQUEST_COMPRESSION}, then the profile's
         * {@code disable_request_compression}, then enables compression.
         */
        Optional<Boolean> enabled();

        /**
         * Minimum request size for compression, in bytes (0 through 10485760).
         * <p>
         * If absent, the SDK resolves it from {@code AWS_REQUEST_MIN_COMPRESSION_SIZE_BYTES}, then the profile's
         * {@code request_min_compression_size_bytes}, then {@code 10240}.
         */
        Optional<Integer> minimumThresholdInBytes();
    }
}
