package io.quarkiverse.amazon.common.runtime;

import java.time.Duration;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.configuration.DurationConverter;
import io.smallrye.config.WithConverter;
import io.smallrye.config.WithName;

/**
 * Deprecates, for async clients only, the CRT settings that have a common {@code async-client} equivalent.
 * Quarkus logs a warning when a deprecated setting is configured.
 */
@ConfigGroup
public interface AsyncCrtHttpClientConfig extends CrtHttpClientConfig {

    /**
     * The maximum amount of time that a connection should be allowed to remain open
     * while idle. Used only when {@code async-client.connection-max-idle-time} is unset.
     *
     * @deprecated use {@code async-client.connection-max-idle-time}.
     */
    @Override
    @Deprecated(forRemoval = true)
    @ConfigDocDefault("5S")
    @WithConverter(DurationConverter.class)
    Optional<Duration> connectionMaxIdleTime();

    /**
     * The maximum number of allowed concurrent requests. Used only when {@code async-client.max-concurrency} is unset.
     *
     * @deprecated use {@code async-client.max-concurrency}.
     */
    @Override
    @Deprecated(forRemoval = true)
    @ConfigDocDefault("50")
    Optional<Integer> maxConcurrency();

    /**
     * The amount of time to wait for a connection from the pool. Used only when
     * {@code async-client.connection-acquisition-timeout} is unset.
     *
     * @deprecated use {@code async-client.connection-acquisition-timeout}.
     */
    @Override
    @Deprecated(forRemoval = true)
    @ConfigDocDefault("10S")
    @WithConverter(DurationConverter.class)
    Optional<Duration> connectionAcquisitionTimeout();

    /**
     * Maximum time allowed for the TLS handshake. Used only when {@code async-client.tls-negotiation-timeout} is unset.
     *
     * @deprecated use {@code async-client.tls-negotiation-timeout}.
     */
    @Override
    @Deprecated(forRemoval = true)
    @WithConverter(DurationConverter.class)
    @ConfigDocDefault("10S")
    Optional<Duration> tlsNegotiationTimeout();

    /**
     * TCP Keep Alive configuration.
     */
    @Override
    AsyncTcpKeepAliveConfiguration tcpKeepAlive();

    @ConfigGroup
    interface AsyncTcpKeepAliveConfiguration extends TcpKeepAliveConfiguration {

        /**
         * Configure whether to enable or disable TCP KeepAlive. Used only when {@code async-client.tcp-keep-alive} is unset.
         *
         * @deprecated use {@code async-client.tcp-keep-alive}.
         */
        @Override
        @Deprecated(forRemoval = true)
        @WithName("enabled")
        @ConfigDocDefault("false")
        Optional<Boolean> configuredEnabled();
    }
}
