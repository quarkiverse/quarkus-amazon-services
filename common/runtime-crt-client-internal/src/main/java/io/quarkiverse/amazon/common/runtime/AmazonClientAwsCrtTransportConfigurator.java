package io.quarkiverse.amazon.common.runtime;

import java.util.Optional;

import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.async.SdkAsyncHttpClient;
import software.amazon.awssdk.http.crt.AwsCrtAsyncHttpClient;
import software.amazon.awssdk.http.crt.AwsCrtHttpClient;
import software.amazon.awssdk.http.crt.ConnectionHealthConfiguration;
import software.amazon.awssdk.http.crt.ProxyConfiguration;
import software.amazon.awssdk.http.crt.TcpKeepAliveConfiguration;
import software.amazon.awssdk.http.crt.TlsVersion;

public class AmazonClientAwsCrtTransportConfigurator extends AbstractAmazonClientTransportConfigurator {

    @SuppressWarnings("rawtypes")
    @Override
    public SdkAsyncHttpClient.Builder configureAsync(String clientName, AsyncHttpClientConfig asyncConfig) {

        AwsCrtAsyncHttpClient.Builder builder = AwsCrtAsyncHttpClient.builder();
        validateAwsCrtClientConfig(clientName, asyncConfig);

        builder.connectionMaxIdleTime(asyncConfig.crt().connectionMaxIdleTime().orElse(asyncConfig.connectionMaxIdleTime()));
        builder.connectionTimeout(asyncConfig.connectionTimeout());
        builder.maxConcurrency(asyncConfig.crt().maxConcurrency().orElse(asyncConfig.maxConcurrency()));
        builder.protocol(asyncConfig.protocol());

        asyncConfig.crt().connectionAcquisitionTimeout().ifPresent(builder::connectionAcquisitionTimeout);
        asyncConfig.crt().readBufferSizeInBytes().ifPresent(builder::readBufferSizeInBytes);
        asyncConfig.crt().numEventLoopThreads().ifPresent(builder::numEventLoopThreads);
        asyncConfig.crt().tlsNegotiationTimeout().ifPresent(builder::tlsNegotiationTimeout);
        asyncConfig.crt().postQuantumTlsEnabled().ifPresent(builder::postQuantumTlsEnabled);
        asyncConfig.crt().minTlsVersion().map(version -> TlsVersion.valueOf(version.name())).ifPresent(builder::minTlsVersion);
        connectionHealthConfiguration(asyncConfig.crt()).ifPresent(builder::connectionHealthConfiguration);

        if (asyncConfig.crt().tcpKeepAlive().enabled()) {
            TcpKeepAliveConfiguration.Builder tcpKeepAliveBuilder = TcpKeepAliveConfiguration.builder()
                    .keepAliveInterval(asyncConfig.crt().tcpKeepAlive().keepAliveInterval())
                    .keepAliveProbes(asyncConfig.crt().tcpKeepAlive().keepAliveProbes())
                    .keepAliveTimeout(asyncConfig.crt().tcpKeepAlive().keepAliveTimeout());

            builder.tcpKeepAliveConfiguration(tcpKeepAliveBuilder.build());
        }

        if (asyncConfig.crt().proxy().enabled()) {
            builder.proxyConfiguration(crtProxyConfiguration(asyncConfig.crt().proxy()));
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

        return builder;
    }

    private void validateAwsCrtClientConfig(String extension, AsyncHttpClientConfig config) {
        validateCrtConfig(extension, config.crt(), "async");
        if (config.crt().maxConcurrency().orElse(config.maxConcurrency()) <= 0) {
            throw new RuntimeConfigurationError(
                    String.format("quarkus.%s.async-client.max-concurrency may not be negative or zero.", extension));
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
        return syncBuilder(clientName, syncConfig);
    }

    public SdkHttpClient.Builder<?> configureSyncWithDedicatedEventLoop(String clientName, SyncHttpClientConfig syncConfig) {
        return syncBuilder(clientName, syncConfig).numEventLoopThreads(syncConfig.crt().numEventLoopThreads().orElse(2));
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

        if (syncConfig.crt().tcpKeepAlive().enabled()) {
            TcpKeepAliveConfiguration.Builder tcpKeepAliveBuilder = TcpKeepAliveConfiguration.builder()
                    .keepAliveInterval(syncConfig.crt().tcpKeepAlive().keepAliveInterval())
                    .keepAliveProbes(syncConfig.crt().tcpKeepAlive().keepAliveProbes())
                    .keepAliveTimeout(syncConfig.crt().tcpKeepAlive().keepAliveTimeout());

            builder.tcpKeepAliveConfiguration(tcpKeepAliveBuilder.build());
        }

        if (syncConfig.crt().proxy().enabled()) {
            builder.proxyConfiguration(crtProxyConfiguration(syncConfig.crt().proxy()));
        }

        return builder;
    }

    private void validateAwsCrtClientConfig(String extension, SyncHttpClientConfig config) {
        validateCrtConfig(extension, config.crt(), "sync");
    }

    private void validateCrtConfig(String extension, CrtHttpClientConfig config, String clientType) {
        if (config.maxConcurrency().filter(value -> value <= 0).isPresent()
                || config.readBufferSizeInBytes().filter(value -> value <= 0).isPresent()) {
            throw new RuntimeConfigurationError(String.format(
                    "quarkus.%s.%s-client.crt max-concurrency and read-buffer-size-in-bytes must be positive.",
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
}
