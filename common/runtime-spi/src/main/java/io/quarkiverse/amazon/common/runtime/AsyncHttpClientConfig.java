package io.quarkiverse.amazon.common.runtime;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

//import io.netty.handler.ssl.SslProvider;
import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.configuration.DurationConverter;
import io.smallrye.config.WithConverter;
import io.smallrye.config.WithName;
import software.amazon.awssdk.http.Protocol;
import software.amazon.awssdk.http.ProtocolNegotiation;
import software.amazon.awssdk.http.ProxyAuthScheme;

@ConfigGroup
public interface AsyncHttpClientConfig {

    /**
     * The maximum number of allowed concurrent requests.
     * <p>
     * For HTTP/1.1 this is the same as max connections. For HTTP/2 the number of
     * connections that will be used depends on the
     * max streams allowed per connection.
     */
    @WithName("max-concurrency")
    @ConfigDocDefault("50")
    Optional<Integer> configuredMaxConcurrency();

    default int maxConcurrency() {
        return configuredMaxConcurrency().orElse(50);
    }

    /**
     * The maximum number of pending acquires allowed.
     * <p>
     * Once this exceeds, acquire tries will be failed.
     * The CRT transport leaves the queue unlimited when this setting is unset.
     */
    @WithName("max-pending-connection-acquires")
    @ConfigDocDefault("10000")
    Optional<Integer> configuredMaxPendingConnectionAcquires();

    default int maxPendingConnectionAcquires() {
        return configuredMaxPendingConnectionAcquires().orElse(10000);
    }

    /**
     * The amount of time to wait for a read on a socket before an exception is
     * thrown.
     * <p>
     * Specify `0` to disable.
     */
    @WithConverter(DurationConverter.class)
    @WithName("read-timeout")
    @ConfigDocDefault("30S")
    Optional<Duration> configuredReadTimeout();

    default Duration readTimeout() {
        return configuredReadTimeout().orElse(Duration.ofSeconds(30));
    }

    /**
     * The amount of time to wait for a write on a socket before an exception is
     * thrown.
     * <p>
     * Specify `0` to disable.
     */
    @WithConverter(DurationConverter.class)
    @WithName("write-timeout")
    @ConfigDocDefault("30S")
    Optional<Duration> configuredWriteTimeout();

    default Duration writeTimeout() {
        return configuredWriteTimeout().orElse(Duration.ofSeconds(30));
    }

    /**
     * The amount of time to wait when initially establishing a connection before
     * giving up and timing out.
     */
    @WithConverter(DurationConverter.class)
    @WithName("connection-timeout")
    @ConfigDocDefault("10S")
    Optional<Duration> configuredConnectionTimeout();

    default Duration connectionTimeout() {
        return configuredConnectionTimeout().orElse(Duration.ofSeconds(10));
    }

    /**
     * The amount of time to wait when acquiring a connection from the pool before
     * giving up and timing out.
     * For CRT, this setting takes precedence over the deprecated {@code crt.connection-acquisition-timeout}.
     * If neither is configured, CRT retains its SDK default.
     */
    @WithConverter(DurationConverter.class)
    @WithName("connection-acquisition-timeout")
    @ConfigDocDefault("2S")
    Optional<Duration> configuredConnectionAcquisitionTimeout();

    default Duration connectionAcquisitionTimeout() {
        return configuredConnectionAcquisitionTimeout().orElse(Duration.ofSeconds(2));
    }

    /**
     * The maximum amount of time that a connection should be allowed to remain
     * open, regardless of usage frequency.
     */
    @WithConverter(DurationConverter.class)
    @ConfigDocDefault("0S")
    Optional<Duration> connectionTimeToLive();

    /**
     * The maximum amount of time that a connection should be allowed to remain open
     * while idle.
     * <p>
     * With Netty, this has no effect when `quarkus.<amazon-service>.async-client.use-idle-connection-reaper` is false.
     */
    @WithConverter(DurationConverter.class)
    @WithName("connection-max-idle-time")
    @ConfigDocDefault("5S")
    Optional<Duration> configuredConnectionMaxIdleTime();

    default Duration connectionMaxIdleTime() {
        return configuredConnectionMaxIdleTime().orElse(Duration.ofSeconds(5));
    }

    /**
     * Whether the idle connections in the connection pool should be closed.
     * <p>
     * When enabled, connections left idling for longer than
     * `quarkus.<amazon-service>.async-client.connection-max-idle-time`
     * will be closed. This will not close connections currently in use.
     */
    @WithName("use-idle-connection-reaper")
    @ConfigDocDefault("true")
    Optional<Boolean> configuredUseIdleConnectionReaper();

    default boolean useIdleConnectionReaper() {
        return configuredUseIdleConnectionReaper().orElse(true);
    }

    /**
     * Configure whether to enable TCP keepalive for Netty or CRT.
     * For CRT, this setting takes precedence over the deprecated {@code crt.tcp-keep-alive.enabled}.
     */
    @WithName("tcp-keep-alive")
    @ConfigDocDefault("false")
    Optional<Boolean> configuredTcpKeepAlive();

    default Boolean tcpKeepAlive() {
        return configuredTcpKeepAlive().orElse(false);
    }

    /**
     * AWS CRT-based HTTP client specific configurations
     */
    @ConfigDocSection
    AsyncCrtHttpClientConfig crt();

    /**
     * The HTTP protocol to use.
     */
    @WithName("protocol")
    @ConfigDocDefault("http1-1")
    Optional<Protocol> configuredProtocol();

    default Protocol protocol() {
        return configuredProtocol().orElse(Protocol.HTTP1_1);
    }

    /**
     * Netty protocol negotiation strategy: assume the configured protocol or negotiate using ALPN.
     */
    @ConfigDocDefault("assume-protocol")
    Optional<ProtocolNegotiation> protocolNegotiation();

    /**
     * TLS handshake timeout. For CRT, this setting takes precedence over the deprecated
     * {@code crt.tls-negotiation-timeout}.
     * <p>
     * The Netty SDK default changes with {@code defaults-mode}: 3.1s for standard and cross-region, 1.1s for in-region, 30s for
     * mobile.
     */
    @WithConverter(DurationConverter.class)
    @ConfigDocDefault("5S")
    Optional<Duration> tlsNegotiationTimeout();

    /**
     * Whether Netty should resolve DNS asynchronously.
     */
    @ConfigDocDefault("false")
    Optional<Boolean> useNonBlockingDnsResolver();

    /**
     * The SSL Provider to be used in the Netty client.
     * <p>
     * Default is `OPENSSL` if available, `JDK` otherwise.
     */
    Optional<SslProviderType> sslProvider();

    /**
     * HTTP/2 specific configuration
     */
    Http2Config http2();

    /**
     * HTTP proxy configuration
     */
    NettyProxyConfiguration proxy();

    /**
     * TLS Key Managers provider configuration
     */
    TlsKeyManagersProviderConfig tlsKeyManagersProvider();

    /**
     * TLS Trust Managers provider configuration
     */
    TlsTrustManagersProviderConfig tlsTrustManagersProvider();

    /**
     * Netty event loop configuration override
     */
    SdkEventLoopGroupConfig eventLoop();

    /**
     * Async client advanced options
     */
    Advanced advanced();

    @ConfigGroup
    public interface Http2Config {
        /**
         * The maximum number of concurrent streams for an HTTP/2 connection.
         * <p>
         * This setting is only respected when the HTTP/2 protocol is used.
         * <p>
         */
        @ConfigDocDefault("4294967295")
        Optional<Long> maxStreams();

        /**
         * The initial window size for an HTTP/2 stream.
         * <p>
         * This setting is only respected when the HTTP/2 protocol is used.
         * <p>
         */
        @ConfigDocDefault("1048576")
        OptionalInt initialWindowSize();

        /**
         * Sets the period that the Netty client will send {@code PING} frames to the
         * remote endpoint to check the
         * health of the connection. To disable this feature, set a duration of 0.
         * <p>
         * This setting is only respected when the HTTP/2 protocol is used.
         * <p>
         */
        @ConfigDocDefault("5")
        @WithConverter(DurationConverter.class)
        Optional<Duration> healthCheckPingPeriod();
    }

    @ConfigGroup
    public interface SdkEventLoopGroupConfig {

        /**
         * Enable the custom configuration of the Netty event loop group.
         * This option is only available when using Quarkus 3.x.
         * With Quarkus 4, the AWS SDK always uses its own event loop.
         */
        Optional<Boolean> override();

        /**
         * Number of threads to use for the event loop group.
         * <p>
         * If not set, the default Netty thread count is used (which is double the
         * number of available processors unless the
         * `io.netty.eventLoopThreads` system property is set).
         */
        OptionalInt numberOfThreads();

        /**
         * The thread name prefix for threads created by this thread factory used by
         * event loop group.
         * <p>
         * The prefix will be appended with a number unique to the thread factory and a
         * number unique to the thread.
         */
        @ConfigDocDefault("aws-java-sdk-NettyEventLoop")
        Optional<String> threadNamePrefix();
    }

    @ConfigGroup
    public interface NettyProxyConfiguration {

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
         * The proxy username. Also supported by the CRT async transport.
         */
        Optional<String> username();

        /**
         * The proxy password. Also supported by the CRT async transport.
         */
        Optional<String> password();

        /**
         * Netty proxy authentication scheme. Not supported by the CRT transport.
         */
        Optional<ProxyAuthScheme> proxyAuthScheme();

        /**
         * Proxy scheme used for SDK system-property and environment lookup. An explicit value overrides the endpoint's scheme.
         */
        @ConfigDocDefault("http")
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

        /**
         * The hosts that the client is allowed to access without going through the
         * proxy.
         */
        Optional<List<String>> nonProxyHosts();
    }

    @ConfigGroup
    public interface Advanced {

        /**
         * Whether the default thread pool should be used to complete the futures
         * returned from the HTTP client request.
         * <p>
         * When disabled, HTTP attempt completion is not offloaded to the Quarkus worker pool.
         * Vert.x context propagation, when applicable, independently dispatches the final result to a Vert.x event loop.
         */
        @WithName("use-future-completion-thread-pool")
        @ConfigDocDefault("true")
        Optional<Boolean> configuredUseFutureCompletionThreadPool();

        default boolean useFutureCompletionThreadPool() {
            return configuredUseFutureCompletionThreadPool().orElse(true);
        }

        /**
         * Whether the final results of async calls made from a Vert.x event loop are delivered on the caller's context.
         * <p>
         * When enabled, a call made from a Vert.x event loop is completed on the caller's context.
         * Calls made from workers (including `@Blocking` endpoints), virtual threads or other threads keep the SDK's
         * completion behavior, as configured by `use-future-completion-thread-pool`.
         * <p>
         * When disabled, the SDK completion behavior is kept, including the `use-future-completion-thread-pool` setting.
         * <p>
         * This only applies when the Quarkus Vert.x extension is present.
         */
        @WithName("vertx-context-propagation")
        @ConfigDocDefault("true")
        Optional<Boolean> configuredVertxContextPropagation();

        default boolean vertxContextPropagation() {
            return configuredVertxContextPropagation().orElse(true);
        }
    }

    // TODO: additionalChannelOptions
    // additionalChannelOptions;

    /**
     * An enumeration of SSL/TLS protocol providers.
     */
    public enum SslProviderType {
        JDK,
        OPENSSL,
        OPENSSL_REFCNT
    }
}
