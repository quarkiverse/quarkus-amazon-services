package io.quarkiverse.amazon.s3.runtime;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.configuration.DurationConverter;
import io.quarkus.runtime.configuration.MemorySize;
import io.smallrye.config.WithConverter;

@ConfigGroup
public interface S3CrtConfig {

    /**
     * Configure the starting buffer size the client will use to buffer the parts downloaded from S3.
     */
    @ConfigDocDefault("Equal to the resolved part size * 10")
    Optional<Long> initialReadBufferSizeInBytes();

    /**
     * Specifies the maximum number of S3 connections that should be established during a transfer.
     */
    @ConfigDocDefault("")
    Optional<Integer> maxConcurrency();

    /**
     * Sets the minimum part size for transfer parts.
     */
    @ConfigDocDefault("8MB")
    Optional<Long> minimumPartSizeInBytes();

    /**
     * The target throughput for transfer requests.
     */
    @ConfigDocDefault("10")
    Optional<Double> targetThroughputInGbps();

    /***
     * The amount of native memory that CRT is allowed to use when making requests to S3.
     *
     * Only specify the memory limit explicitly when necessary. Refer to the AWS SDK documentation for further details.
     */
    @ConfigDocDefault("Based on a number of parameters such as target throughput")
    Optional<Long> maxNativeMemoryLimitInBytes();

    /** Size above which the dedicated CRT client uses multipart transfers. Must be greater than zero. */
    @ConfigDocDefault("minimum-part-size-in-bytes")
    Optional<MemorySize> thresholdInBytes();

    /** Retry configuration for the dedicated CRT client. */
    @ConfigDocSection
    RetryConfig retryConfiguration();

    /** HTTP configuration for the dedicated CRT client, independent of the standard client's HTTP transport. */
    @ConfigDocSection
    HttpConfig httpConfiguration();

    /** Advanced dedicated CRT client settings. */
    @ConfigDocSection
    AdvancedConfig advanced();

    @ConfigGroup
    interface RetryConfig {
        /** Number of retries for each individual HTTP request. Zero disables retries. */
        Optional<Integer> numRetries();
    }

    @ConfigGroup
    interface AdvancedConfig {
        /** Disable CRT memory buffering. When absent the SDK default is retained. */
        Optional<Boolean> crtMemoryBufferDisabled();
    }

    @ConfigGroup
    interface HttpConfig {
        /** Connection establishment timeout. Must be greater than zero. */
        @WithConverter(DurationConverter.class)
        Optional<Duration> connectionTimeout();

        /**
         * Trust all TLS certificates. Insecure: use only for testing.
         */
        @ConfigDocDefault("false")
        Optional<Boolean> trustAllCertificatesEnabled();

        /** Proxy settings. Unset settings retain SDK system-property/environment resolution. */
        @ConfigDocSection
        ProxyConfig proxy();

        /** Connection health monitoring. */
        @ConfigDocSection
        ConnectionHealthConfig connectionHealth();
    }

    @ConfigGroup
    interface ProxyConfig {
        /** Proxy host. */
        Optional<String> host();

        /** Proxy port, from 1 to 65535. */
        Optional<Integer> port();

        /** Proxy scheme, http or https. */
        Optional<String> scheme();

        /** Proxy username. */
        Optional<String> username();

        /** Proxy password. */
        Optional<String> password();

        /** Comma-separated hosts that bypass the proxy. Named values replace the inherited list. */
        Optional<List<String>> nonProxyHosts();

        /** Read proxy settings from JVM system properties when explicit values are absent. */
        Optional<Boolean> useSystemPropertyValues();

        /** Read proxy settings from environment variables when explicit values are absent. */
        Optional<Boolean> useEnvironmentVariableValues();
    }

    @ConfigGroup
    interface ConnectionHealthConfig {
        /**
         * Minimum healthy connection throughput in bytes per second. Must be non-negative; zero is supported.
         * Both connection health settings must be configured (possibly inherited).
         */
        Optional<Long> minimumThroughputInBps();

        /**
         * Time a connection can remain below the throughput threshold. Must be at least two seconds.
         * The native client uses whole seconds, discarding any fractional second.
         */
        @WithConverter(DurationConverter.class)
        Optional<Duration> minimumThroughputTimeout();
    }
}
