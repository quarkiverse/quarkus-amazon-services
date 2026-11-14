package io.quarkiverse.amazon.common.runtime;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.configuration.DurationConverter;
import io.smallrye.config.WithConverter;
import io.smallrye.config.WithName;

@ConfigGroup
public interface CrtHttpClientConfig {

    /**
     * The maximum amount of time that a connection should be allowed to remain open
     * while idle.
     * For async CRT clients an explicit value overrides {@code async-client.connection-max-idle-time}.
     */
    @ConfigDocDefault("60S")
    @WithConverter(DurationConverter.class)
    Optional<Duration> connectionMaxIdleTime();

    /**
     * The maximum number of allowed concurrent requests.
     * For async CRT clients an explicit value overrides {@code async-client.max-concurrency}.
     */
    @ConfigDocDefault("50")
    Optional<Integer> maxConcurrency();

    /**
     * The amount of time to wait when initially establishing a connection before
     * giving up and timing out.
     */
    @ConfigDocDefault("10S")
    @WithConverter(DurationConverter.class)
    Optional<Duration> connectionAcquisitionTimeout();

    /**
     * Read buffer size in bytes.
     */
    @ConfigDocDefault("16777216")
    Optional<Long> readBufferSizeInBytes();

    /**
     * Number of CRT event-loop threads. Must be greater than one. Unset retains the SDK default.
     */
    Optional<Integer> numEventLoopThreads();

    /**
     * Maximum time allowed for the TLS handshake.
     */
    @WithConverter(DurationConverter.class)
    @ConfigDocDefault("10S")
    Optional<Duration> tlsNegotiationTimeout();

    /**
     * Whether to enable post-quantum TLS.
     */
    @ConfigDocDefault("true")
    Optional<Boolean> postQuantumTlsEnabled();

    /**
     * Minimum TLS version.
     */
    @ConfigDocDefault("system-default")
    Optional<TlsVersion> minTlsVersion();

    /**
     * Connection throughput health checks.
     */
    ConnectionHealthConfiguration connectionHealthConfiguration();

    /**
     * HTTP proxy configuration. For async CRT clients, enabling this group selects it instead of
     * {@code async-client.proxy}; otherwise the shared async proxy group is used.
     */
    HttpClientProxyConfiguration proxy();

    /**
     * TCP Keep Alive configuration.
     */
    TcpKeepAliveConfiguration tcpKeepAlive();

    @ConfigGroup
    public interface HttpClientProxyConfiguration {

        /**
         * Enable HTTP proxy.
         * When false, no explicit proxy is configured, but the SDK may still discover one from system properties and
         * environment variables unless {@code use-system-property-values} and {@code use-environment-variable-values} are
         * false.
         */
        @WithName("enabled")
        @ConfigDocDefault("false")
        Optional<Boolean> configuredEnabled();

        default boolean enabled() {
            return configuredEnabled().orElse(false);
        }

        /**
         * The endpoint of the proxy server that the SDK should connect through.
         * <p>
         * Currently, the endpoint is limited to a host and port. Any other URI
         * components will result in an exception being
         * raised.
         */
        Optional<URI> endpoint();

        /**
         * The username to use when connecting through a proxy.
         */
        Optional<String> username();

        /**
         * The password to use when connecting through a proxy.
         */
        Optional<String> password();

        /**
         * Hosts accessible without the proxy.
         */
        Optional<List<String>> nonProxyHosts();

        /**
         * Proxy scheme used for SDK system-property and environment lookup. An explicit value overrides the endpoint's scheme.
         */
        Optional<String> scheme();

        /**
         * Whether the SDK should read proxy system properties.
         */
        @ConfigDocDefault("true")
        Optional<Boolean> useSystemPropertyValues();

        /**
         * Whether the SDK should read proxy environment variables.
         */
        @ConfigDocDefault("true")
        Optional<Boolean> useEnvironmentVariableValues();
    }

    /**
     * CRT minimum TLS versions, converted in the CRT transport module.
     */
    enum TlsVersion {
        TLS_1_3,
        SYSTEM_DEFAULT
    }

    @ConfigGroup
    interface ConnectionHealthConfiguration {
        /**
         * Minimum connection throughput in bytes per second. Must be non-negative and set together with the timeout.
         */
        Optional<Long> minimumThroughputInBps();

        /**
         * How long throughput may remain below the minimum before closing the connection.
         * Must be at least two seconds and set together with the throughput. CRT truncates fractional seconds.
         */
        @WithConverter(DurationConverter.class)
        Optional<Duration> minimumThroughputTimeout();
    }

    @ConfigGroup
    public interface TcpKeepAliveConfiguration {

        /**
         * Configure whether to enable or disable TCP KeepAlive.
         */
        @WithName("enabled")
        @ConfigDocDefault("false")
        Optional<Boolean> configuredEnabled();

        default boolean enabled() {
            return configuredEnabled().orElse(false);
        }

        /**
         * Time between TCP keepalive packets being sent to the peer.
         */
        @WithConverter(DurationConverter.class)
        @WithName("keep-alive-interval")
        @ConfigDocDefault("75MS")
        Optional<Duration> configuredKeepAliveInterval();

        default Duration keepAliveInterval() {
            return configuredKeepAliveInterval().orElse(Duration.ofMillis(75));
        }

        /**
         * Time to wait for a keepalive response before considering the connection timed out.
         */
        @WithConverter(DurationConverter.class)
        @WithName("keep-alive-timeout")
        @ConfigDocDefault("7200MS")
        Optional<Duration> configuredKeepAliveTimeout();

        default Duration keepAliveTimeout() {
            return configuredKeepAliveTimeout().orElse(Duration.ofMillis(7200));
        }

        /**
         * Number of keepalive probes allowed to fail before the connection is considered lost.
         */
        @WithName("keep-alive-probes")
        @ConfigDocDefault("9")
        Optional<Integer> configuredKeepAliveProbes();

        default Integer keepAliveProbes() {
            return configuredKeepAliveProbes().orElse(9);
        }
    }
}
