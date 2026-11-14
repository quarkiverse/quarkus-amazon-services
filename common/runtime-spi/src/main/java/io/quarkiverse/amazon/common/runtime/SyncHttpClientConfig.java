package io.quarkiverse.amazon.common.runtime;

import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.configuration.DurationConverter;
import io.quarkus.runtime.configuration.InetAddressConverter;
import io.smallrye.config.WithConverter;
import io.smallrye.config.WithName;

@ConfigGroup
public interface SyncHttpClientConfig {
    /**
     * The maximum amount of time to establish a connection before timing out.
     */
    @WithConverter(DurationConverter.class)
    @WithName("connection-timeout")
    @ConfigDocDefault("2S")
    Optional<Duration> configuredConnectionTimeout();

    default Duration connectionTimeout() {
        return configuredConnectionTimeout().orElse(Duration.ofSeconds(2));
    }

    /**
     * The amount of time to wait for data to be transferred over an established, open connection before the connection is timed
     * out.
     * Applies to Apache and URLConnection; the CRT transport does not support a socket timeout.
     */
    @WithConverter(DurationConverter.class)
    @WithName("socket-timeout")
    @ConfigDocDefault("30S")
    Optional<Duration> configuredSocketTimeout();

    default Duration socketTimeout() {
        return configuredSocketTimeout().orElse(Duration.ofSeconds(30));
    }

    /**
     * TLS Key Managers provider configuration
     */
    TlsKeyManagersProviderConfig tlsKeyManagersProvider();

    /**
     * TLS Trust Managers provider configuration
     */
    TlsTrustManagersProviderConfig tlsTrustManagersProvider();

    /**
     * Apache HTTP client specific configurations
     */
    @ConfigDocSection
    ApacheHttpClientConfig apache();

    /**
     * AWS CRT-based HTTP client specific configurations
     */
    @ConfigDocSection
    CrtHttpClientConfig crt();

    /**
     * URLConnection HTTP client specific configuration.
     */
    @ConfigDocSection
    UrlConnectionHttpClientConfig urlConnection();

    @ConfigGroup
    public interface UrlConnectionHttpClientConfig {
        /**
         * HTTP proxy configuration. Apache proxy settings do not apply to URLConnection.
         */
        UrlConnectionProxyConfiguration proxy();
    }

    @ConfigGroup
    public interface UrlConnectionProxyConfiguration {
        /**
         * Enable HTTP proxy configuration, including SDK system-property and environment lookup.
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
         * The proxy endpoint, containing only a scheme, host and optional port.
         */
        Optional<URI> endpoint();

        /**
         * The proxy username.
         */
        Optional<String> username();

        /**
         * The proxy password.
         */
        Optional<String> password();

        /**
         * Hosts accessible without the proxy.
         */
        Optional<List<String>> nonProxyHosts();

        /**
         * Proxy scheme used for SDK system-property and environment lookup when no endpoint is set.
         * An endpoint's scheme takes precedence.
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
    }

    @ConfigGroup
    public interface ApacheHttpClientConfig {
        /**
         * Local network address to bind outgoing connections to.
         */
        @WithConverter(InetAddressConverter.class)
        Optional<InetAddress> localAddress();

        /**
         * The amount of time to wait when acquiring a connection from the pool before giving up and timing out.
         */
        @WithConverter(DurationConverter.class)
        @WithName("connection-acquisition-timeout")
        @ConfigDocDefault("10S")
        Optional<Duration> configuredConnectionAcquisitionTimeout();

        default Duration connectionAcquisitionTimeout() {
            return configuredConnectionAcquisitionTimeout().orElse(Duration.ofSeconds(10));
        }

        /**
         * The maximum amount of time that a connection should be allowed to remain open while idle.
         */
        @WithConverter(DurationConverter.class)
        @WithName("connection-max-idle-time")
        @ConfigDocDefault("60S")
        Optional<Duration> configuredConnectionMaxIdleTime();

        default Duration connectionMaxIdleTime() {
            return configuredConnectionMaxIdleTime().orElse(Duration.ofSeconds(60));
        }

        /**
         * The maximum amount of time that a connection should be allowed to remain open, regardless of usage frequency.
         */
        @WithConverter(DurationConverter.class)
        @ConfigDocDefault("0S")
        Optional<Duration> connectionTimeToLive();

        /**
         * The maximum number of connections allowed in the connection pool.
         * <p>
         * Each built HTTP client has its own private connection pool.
         */
        @WithName("max-connections")
        @ConfigDocDefault("50")
        Optional<Integer> configuredMaxConnections();

        default int maxConnections() {
            return configuredMaxConnections().orElse(50);
        }

        /**
         * Whether the client should send an HTTP expect-continue handshake before each request.
         */
        @WithName("expect-continue-enabled")
        @ConfigDocDefault("true")
        Optional<Boolean> configuredExpectContinueEnabled();

        default boolean expectContinueEnabled() {
            return configuredExpectContinueEnabled().orElse(true);
        }

        /**
         * Whether the idle connections in the connection pool should be closed asynchronously.
         * <p>
         * When enabled, connections left idling for longer than `quarkus.<amazon-service>.sync-client.connection-max-idle-time`
         * will be closed.
         * This will not close connections currently in use.
         */
        @WithName("use-idle-connection-reaper")
        @ConfigDocDefault("true")
        Optional<Boolean> configuredUseIdleConnectionReaper();

        default boolean useIdleConnectionReaper() {
            return configuredUseIdleConnectionReaper().orElse(true);
        }

        /**
         * Configure whether to enable or disable TCP KeepAlive.
         */
        @WithName("tcp-keep-alive")
        @ConfigDocDefault("false")
        Optional<Boolean> configuredTcpKeepAlive();

        default Boolean tcpKeepAlive() {
            return configuredTcpKeepAlive().orElse(false);
        }

        /**
         * HTTP proxy configuration
         */
        HttpClientProxyConfiguration proxy();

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
             * Currently, the endpoint is limited to a host and port. Any other URI components will result in an exception being
             * raised.
             */
            Optional<URI> endpoint();

            /**
             * Proxy scheme used for SDK system-property and environment lookup when no endpoint is set.
             * An endpoint's scheme takes precedence.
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
             * The username to use when connecting through a proxy.
             */
            Optional<String> username();

            /**
             * The password to use when connecting through a proxy.
             */
            Optional<String> password();

            /**
             * For NTLM proxies - the Windows domain name to use when authenticating with the proxy.
             */
            Optional<String> ntlmDomain();

            /**
             * For NTLM proxies - the Windows workstation name to use when authenticating with the proxy.
             */
            Optional<String> ntlmWorkstation();

            /**
             * Whether to attempt to authenticate preemptively against the proxy server using basic authentication.
             */
            @ConfigDocDefault("false")
            Optional<Boolean> preemptiveBasicAuthenticationEnabled();

            /**
             * The hosts that the client is allowed to access without going through the proxy.
             */
            Optional<List<String>> nonProxyHosts();
        }
    }
}
