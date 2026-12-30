package io.quarkiverse.amazon.common.runtime;

import java.util.Optional;

import org.jboss.logging.Logger;

import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.SdkHttpConfigurationOption;
import software.amazon.awssdk.http.async.SdkAsyncHttpClient;
import software.amazon.awssdk.http.crt.AwsCrtAsyncHttpClient;
import software.amazon.awssdk.http.crt.AwsCrtHttpClient;
import software.amazon.awssdk.http.crt.ConnectionHealthConfiguration;
import software.amazon.awssdk.http.crt.ProxyConfiguration;
import software.amazon.awssdk.http.crt.TcpKeepAliveConfiguration;
import software.amazon.awssdk.http.crt.TlsVersion;
import software.amazon.awssdk.utils.AttributeMap;

public class AmazonClientAwsCrtTransportConfigurator extends AbstractAmazonClientTransportConfigurator {

    private static final Logger LOG = Logger.getLogger(AmazonClientAwsCrtTransportConfigurator.class);

    @SuppressWarnings("rawtypes")
    @Override
    public SdkAsyncHttpClient.Builder configureAsync(String clientName, AsyncHttpClientConfig asyncConfig) {

        AwsCrtAsyncHttpClient.Builder builder = AwsCrtAsyncHttpClient.builder();
        CrtHttpClientConfig crt = asyncConfig.crt();
        int maxConcurrency = asyncConfig.configuredMaxConcurrency().or(crt::maxConcurrency)
                .orElseGet(asyncConfig::maxConcurrency);
        validateAwsCrtClientConfig(clientName, asyncConfig, maxConcurrency);
        warnUnsupportedAsyncOptions(clientName, asyncConfig);

        builder.connectionMaxIdleTime(asyncConfig.configuredConnectionMaxIdleTime().or(crt::connectionMaxIdleTime)
                .orElseGet(asyncConfig::connectionMaxIdleTime));
        builder.connectionTimeout(asyncConfig.connectionTimeout());
        builder.maxConcurrency(maxConcurrency);
        builder.protocol(asyncConfig.protocol());

        asyncConfig.configuredMaxPendingConnectionAcquires().ifPresent(builder::maxPendingConnectionAcquires);
        asyncConfig.configuredConnectionAcquisitionTimeout().or(crt::connectionAcquisitionTimeout)
                .ifPresent(builder::connectionAcquisitionTimeout);
        crt.readBufferSizeInBytes().ifPresent(builder::readBufferSizeInBytes);
        crt.numEventLoopThreads().ifPresent(builder::numEventLoopThreads);
        asyncConfig.tlsNegotiationTimeout().or(crt::tlsNegotiationTimeout).ifPresent(builder::tlsNegotiationTimeout);
        crt.postQuantumTlsEnabled().ifPresent(builder::postQuantumTlsEnabled);
        crt.minTlsVersion().map(version -> TlsVersion.valueOf(version.name())).ifPresent(builder::minTlsVersion);
        connectionHealthConfiguration(crt).ifPresent(builder::connectionHealthConfiguration);

        var tcpKeepAlive = crt.tcpKeepAlive();
        if (asyncConfig.configuredTcpKeepAlive().orElseGet(tcpKeepAlive::enabled)) {
            builder.tcpKeepAliveConfiguration(tcpKeepAliveConfiguration(tcpKeepAlive));
        }

        if (crt.proxy().enabled()) {
            builder.proxyConfiguration(crtProxyConfiguration(crt.proxy()));
        } else if (asyncConfig.proxy().enabled()) {
            var proxy = asyncConfig.proxy();
            ProxyConfiguration.Builder proxyBuilder = ProxyConfiguration.builder();
            proxy.endpoint().ifPresent(endpoint -> {
                proxyBuilder.scheme(endpoint.getScheme()).host(endpoint.getHost());
                if (endpoint.getPort() != -1) {
                    proxyBuilder.port(endpoint.getPort());
                }
            });
            proxy.scheme().ifPresent(proxyBuilder::scheme);
            proxy.username().ifPresent(proxyBuilder::username);
            proxy.password().ifPresent(proxyBuilder::password);
            proxy.nonProxyHosts().ifPresent(hosts -> hosts.forEach(proxyBuilder::addNonProxyHost));
            proxy.useSystemPropertyValues().ifPresent(proxyBuilder::useSystemPropertyValues);
            proxy.useEnvironmentVariableValues().ifPresent(proxyBuilder::useEnvironmentVariableValues);
            builder.proxyConfiguration(proxyBuilder.build());
        }

        var trustManagers = asyncConfig.tlsTrustManagersProvider();
        builder.useTrustStoreSystemProperties(useTrustStoreSystemProperties(trustManagers));
        return isTrustAll(trustManagers) ? new TrustAllAsyncBuilder(builder) : builder;
    }

    private void validateAwsCrtClientConfig(String extension, AsyncHttpClientConfig config, int maxConcurrency) {
        validateCrtConfig(extension, config.crt(), "async");
        if (maxConcurrency <= 0) {
            throw new RuntimeConfigurationError(
                    String.format("quarkus.%s.async-client.max-concurrency may not be negative or zero.", extension));
        }
        if (config.configuredMaxPendingConnectionAcquires().filter(value -> value <= 0).isPresent()) {
            throw new RuntimeConfigurationError(
                    String.format("quarkus.%s.async-client.max-pending-connection-acquires must be positive.", extension));
        }

        if (!config.crt().proxy().enabled() && config.proxy().enabled()) {
            config.proxy().endpoint().ifPresent(uri -> validateProxyEndpoint(extension, uri, "async"));
            if (config.proxy().proxyAuthScheme().isPresent()) {
                throw new RuntimeConfigurationError(String.format(
                        "quarkus.%s.async-client.proxy.proxy-auth-scheme is only supported by the Netty transport.",
                        extension));
            }
        }
    }

    @Override
    public SdkHttpClient.Builder<?> configureSync(String clientName, SyncHttpClientConfig syncConfig) {
        var builder = syncBuilder(clientName, syncConfig);
        String prefix = "quarkus." + clientName + ".sync-client";
        warnIfConfigured(prefix, "socket-timeout", syncConfig.configuredSocketTimeout().isPresent());
        warnUnsupportedTlsOptions(prefix, syncConfig.tlsKeyManagersProvider(), syncConfig.tlsTrustManagersProvider());
        return withTrustAll(builder, syncConfig);
    }

    public SdkHttpClient.Builder<?> configureSyncWithDedicatedEventLoop(String clientName, SyncHttpClientConfig syncConfig) {
        return withTrustAll(syncBuilder(clientName, syncConfig)
                .numEventLoopThreads(syncConfig.crt().numEventLoopThreads().orElse(2)), syncConfig);
    }

    private static SdkHttpClient.Builder<?> withTrustAll(AwsCrtHttpClient.Builder builder, SyncHttpClientConfig syncConfig) {
        return isTrustAll(syncConfig.tlsTrustManagersProvider()) ? new TrustAllSyncBuilder(builder) : builder;
    }

    private AwsCrtHttpClient.Builder syncBuilder(String clientName, SyncHttpClientConfig syncConfig) {

        AwsCrtHttpClient.Builder builder = AwsCrtHttpClient.builder();
        validateAwsCrtClientConfig(clientName, syncConfig);

        builder.connectionTimeout(syncConfig.connectionTimeout());
        syncConfig.crt().connectionMaxIdleTime().ifPresent(builder::connectionMaxIdleTime);
        syncConfig.crt().maxConcurrency().ifPresent(builder::maxConcurrency);
        syncConfig.crt().connectionAcquisitionTimeout().ifPresent(builder::connectionAcquisitionTimeout);
        syncConfig.crt().readBufferSizeInBytes().ifPresent(builder::readBufferSizeInBytes);
        syncConfig.crt().numEventLoopThreads().ifPresent(builder::numEventLoopThreads);
        syncConfig.crt().tlsNegotiationTimeout().ifPresent(builder::tlsNegotiationTimeout);
        syncConfig.crt().postQuantumTlsEnabled().ifPresent(builder::postQuantumTlsEnabled);
        syncConfig.crt().minTlsVersion().map(version -> TlsVersion.valueOf(version.name())).ifPresent(builder::minTlsVersion);
        connectionHealthConfiguration(syncConfig.crt()).ifPresent(builder::connectionHealthConfiguration);

        var tcpKeepAlive = syncConfig.crt().tcpKeepAlive();
        if (tcpKeepAlive.enabled()) {
            builder.tcpKeepAliveConfiguration(tcpKeepAliveConfiguration(tcpKeepAlive));
        }

        if (syncConfig.crt().proxy().enabled()) {
            builder.proxyConfiguration(crtProxyConfiguration(syncConfig.crt().proxy()));
        }

        builder.useTrustStoreSystemProperties(useTrustStoreSystemProperties(syncConfig.tlsTrustManagersProvider()));
        return builder;
    }

    private void validateAwsCrtClientConfig(String extension, SyncHttpClientConfig config) {
        validateCrtConfig(extension, config.crt(), "sync");
        if (config.crt().maxConcurrency().filter(value -> value <= 0).isPresent()) {
            throw new RuntimeConfigurationError(
                    String.format("quarkus.%s.sync-client.crt.max-concurrency must be positive.", extension));
        }
    }

    private static TcpKeepAliveConfiguration tcpKeepAliveConfiguration(CrtHttpClientConfig.TcpKeepAliveConfiguration config) {
        return TcpKeepAliveConfiguration.builder()
                .keepAliveInterval(config.keepAliveInterval())
                .keepAliveProbes(config.keepAliveProbes())
                .keepAliveTimeout(config.keepAliveTimeout())
                .build();
    }

    private static void warnUnsupportedAsyncOptions(String clientName, AsyncHttpClientConfig config) {
        if (!LOG.isEnabled(Logger.Level.WARN)) {
            return;
        }

        String prefix = "quarkus." + clientName + ".async-client";
        warnIfConfigured(prefix, "read-timeout", config.configuredReadTimeout().isPresent());
        warnIfConfigured(prefix, "write-timeout", config.configuredWriteTimeout().isPresent());
        warnIfConfigured(prefix, "connection-time-to-live", config.connectionTimeToLive().isPresent());
        warnIfConfigured(prefix, "use-idle-connection-reaper", config.configuredUseIdleConnectionReaper().isPresent());
        warnIfConfigured(prefix, "protocol-negotiation", config.protocolNegotiation().isPresent());
        warnIfConfigured(prefix, "use-non-blocking-dns-resolver", config.useNonBlockingDnsResolver().isPresent());
        warnIfConfigured(prefix, "ssl-provider", config.sslProvider().isPresent());
        var http2 = config.http2();
        warnIfConfigured(prefix, "http2", http2.maxStreams().isPresent() || http2.initialWindowSize().isPresent()
                || http2.healthCheckPingPeriod().isPresent());
        var eventLoop = config.eventLoop();
        warnIfConfigured(prefix, "event-loop", eventLoop.override().isPresent() || eventLoop.numberOfThreads().isPresent()
                || eventLoop.threadNamePrefix().isPresent());
        warnUnsupportedTlsOptions(prefix, config.tlsKeyManagersProvider(), config.tlsTrustManagersProvider());
    }

    private static void warnUnsupportedTlsOptions(String prefix, TlsKeyManagersProviderConfig keyManagers,
            TlsTrustManagersProviderConfig trustManagers) {
        warnIfConfigured(prefix, "tls-key-managers-provider",
                keyManagers.configuredType().filter(type -> type != TlsKeyManagersProviderType.NONE).isPresent()
                        || isConfigured(keyManagers.fileStore()));
        warnIfConfigured(prefix, "tls-trust-managers-provider.file-store",
                trustManagers.type() == TlsTrustManagersProviderType.FILE_STORE || isConfigured(trustManagers.fileStore()));
    }

    private static boolean isTrustAll(TlsTrustManagersProviderConfig config) {
        return config.type() == TlsTrustManagersProviderType.TRUST_ALL;
    }

    private static boolean useTrustStoreSystemProperties(TlsTrustManagersProviderConfig config) {
        // Opt-in only: when the type is unset, the CRT keeps using the operating system trust store.
        return config.configuredType().filter(type -> type == TlsTrustManagersProviderType.SYSTEM_PROPERTY).isPresent();
    }

    private static boolean isConfigured(FileStoreTlsManagersProviderConfig store) {
        return store.path().isPresent() || store.type().isPresent() || store.password().isPresent();
    }

    private static void warnIfConfigured(String prefix, String setting, boolean configured) {
        if (configured) {
            LOG.warnf("The aws-crt transport for `%s` ignores the configured `%s` setting.", prefix, setting);
        }
    }

    private void validateCrtConfig(String extension, CrtHttpClientConfig config, String clientType) {
        if (config.readBufferSizeInBytes().filter(value -> value <= 0).isPresent()) {
            throw new RuntimeConfigurationError(String.format(
                    "quarkus.%s.%s-client.crt.read-buffer-size-in-bytes must be positive.",
                    extension, clientType));
        }
        if (config.numEventLoopThreads().filter(value -> value <= 1).isPresent()) {
            throw new RuntimeConfigurationError(String.format(
                    "quarkus.%s.%s-client.crt.num-event-loop-threads must be greater than one.", extension, clientType));
        }
        var health = config.connectionHealthConfiguration();
        if (health.minimumThroughputInBps().isPresent() != health.minimumThroughputTimeout().isPresent()
                || health.minimumThroughputInBps().filter(value -> value < 0).isPresent()
                || health.minimumThroughputTimeout().filter(value -> value.getSeconds() < 2).isPresent()) {
            throw new RuntimeConfigurationError(String.format(
                    "quarkus.%s.%s-client.crt.connection-health-configuration requires both a non-negative minimum-throughput-in-bps and a minimum-throughput-timeout of at least 2 seconds.",
                    extension, clientType));
        }
        if (config.proxy().enabled()) {
            config.proxy().endpoint().ifPresent(uri -> validateProxyEndpoint(extension, uri, clientType));
        }
    }

    private ProxyConfiguration crtProxyConfiguration(CrtHttpClientConfig.HttpClientProxyConfiguration proxy) {
        ProxyConfiguration.Builder builder = ProxyConfiguration.builder();
        proxy.endpoint().ifPresent(endpoint -> {
            builder.scheme(endpoint.getScheme()).host(endpoint.getHost());
            if (endpoint.getPort() != -1) {
                builder.port(endpoint.getPort());
            }
        });
        proxy.scheme().ifPresent(builder::scheme);
        proxy.username().ifPresent(builder::username);
        proxy.password().ifPresent(builder::password);
        proxy.nonProxyHosts().ifPresent(hosts -> hosts.forEach(builder::addNonProxyHost));
        proxy.useSystemPropertyValues().ifPresent(builder::useSystemPropertyValues);
        proxy.useEnvironmentVariableValues().ifPresent(builder::useEnvironmentVariableValues);
        return builder.build();
    }

    private Optional<ConnectionHealthConfiguration> connectionHealthConfiguration(CrtHttpClientConfig config) {
        var health = config.connectionHealthConfiguration();
        if (health.minimumThroughputInBps().isEmpty() && health.minimumThroughputTimeout().isEmpty()) {
            return Optional.empty();
        }
        ConnectionHealthConfiguration.Builder builder = ConnectionHealthConfiguration.builder();
        health.minimumThroughputInBps().ifPresent(builder::minimumThroughputInBps);
        health.minimumThroughputTimeout().ifPresent(builder::minimumThroughputTimeout);
        return Optional.of(builder.build());
    }

    // The CRT builders have no trust-all setter: the SDK only reads this option from the defaults given at build time.
    private static AttributeMap trustAll(AttributeMap defaults) {
        return defaults.toBuilder().put(SdkHttpConfigurationOption.TRUST_ALL_CERTIFICATES, true).build();
    }

    private record TrustAllSyncBuilder(AwsCrtHttpClient.Builder delegate)
            implements
                SdkHttpClient.Builder<TrustAllSyncBuilder> {
        @Override
        public SdkHttpClient buildWithDefaults(AttributeMap defaults) {
            return delegate.buildWithDefaults(trustAll(defaults));
        }
    }

    private record TrustAllAsyncBuilder(AwsCrtAsyncHttpClient.Builder delegate)
            implements
                SdkAsyncHttpClient.Builder<TrustAllAsyncBuilder> {
        @Override
        public SdkAsyncHttpClient buildWithDefaults(AttributeMap defaults) {
            return delegate.buildWithDefaults(trustAll(defaults));
        }
    }
}
