package io.quarkiverse.amazon.common.runtime;

import java.util.HashSet;
import java.util.Optional;
import java.util.OptionalInt;

import org.jboss.logging.Logger;

import io.netty.handler.ssl.SslProvider;
import software.amazon.awssdk.http.TlsTrustManagersProvider;
import software.amazon.awssdk.http.async.SdkAsyncHttpClient;
import software.amazon.awssdk.http.nio.netty.Http2Configuration;
import software.amazon.awssdk.http.nio.netty.NettyNioAsyncHttpClient;

public class AmazonClientNettyTransportConfigurator extends AbstractAmazonClientTransportConfigurator {

    private static final Logger log = Logger.getLogger(AmazonClientNettyTransportConfigurator.class);

    @SuppressWarnings("rawtypes")
    @Override
    public SdkAsyncHttpClient.Builder configureAsync(String clientName, AsyncHttpClientConfig asyncConfig) {
        NettyNioAsyncHttpClient.Builder builder = NettyNioAsyncHttpClient.builder();
        validateNettyClientConfig(clientName, asyncConfig);

        builder.connectionAcquisitionTimeout(asyncConfig.connectionAcquisitionTimeout());
        builder.connectionMaxIdleTime(asyncConfig.connectionMaxIdleTime());
        builder.connectionTimeout(asyncConfig.connectionTimeout());
        asyncConfig.connectionTimeToLive().ifPresent(builder::connectionTimeToLive);
        builder.maxConcurrency(asyncConfig.maxConcurrency());
        builder.maxPendingConnectionAcquires(asyncConfig.maxPendingConnectionAcquires());
        builder.protocol(asyncConfig.protocol());
        asyncConfig.protocolNegotiation().ifPresent(builder::protocolNegotiation);
        asyncConfig.tlsNegotiationTimeout().ifPresent(builder::tlsNegotiationTimeout);
        asyncConfig.useNonBlockingDnsResolver().ifPresent(builder::useNonBlockingDnsResolver);
        builder.readTimeout(asyncConfig.readTimeout());
        builder.writeTimeout(asyncConfig.writeTimeout());
        builder.tcpKeepAlive(asyncConfig.tcpKeepAlive());
        asyncConfig.sslProvider().map(this::map).map(SslProviderTypeNetty::create).ifPresent(builder::sslProvider);
        builder.useIdleConnectionReaper(asyncConfig.useIdleConnectionReaper());

        if (asyncConfig.http2().initialWindowSize().isPresent() || asyncConfig.http2().maxStreams().isPresent()
                || asyncConfig.http2().healthCheckPingPeriod().isPresent()) {
            Http2Configuration.Builder http2Builder = Http2Configuration.builder();
            asyncConfig.http2().initialWindowSize().ifPresent(http2Builder::initialWindowSize);
            asyncConfig.http2().maxStreams().ifPresent(http2Builder::maxStreams);
            asyncConfig.http2().healthCheckPingPeriod().ifPresent(http2Builder::healthCheckPingPeriod);
            builder.http2Configuration(http2Builder.build());
        }

        if (asyncConfig.proxy().enabled()) {
            software.amazon.awssdk.http.nio.netty.ProxyConfiguration.Builder proxyBuilder = software.amazon.awssdk.http.nio.netty.ProxyConfiguration
                    .builder();

            asyncConfig.proxy().endpoint().ifPresent(endpoint -> {
                proxyBuilder.scheme(endpoint.getScheme()).host(endpoint.getHost());
                if (endpoint.getPort() != -1) {
                    proxyBuilder.port(endpoint.getPort());
                }
            });
            asyncConfig.proxy().scheme().ifPresent(proxyBuilder::scheme);
            asyncConfig.proxy().nonProxyHosts().ifPresent(hosts -> proxyBuilder.nonProxyHosts(new HashSet<>(hosts)));
            asyncConfig.proxy().username().ifPresent(proxyBuilder::username);
            asyncConfig.proxy().password().ifPresent(proxyBuilder::password);
            asyncConfig.proxy().proxyAuthScheme().ifPresent(proxyBuilder::proxyAuthScheme);
            asyncConfig.proxy().useSystemPropertyValues().ifPresent(proxyBuilder::useSystemPropertyValues);
            asyncConfig.proxy().useEnvironmentVariableValues().ifPresent(proxyBuilder::useEnvironmentVariableValues);
            builder.proxyConfiguration(proxyBuilder.build());
        }

        builder.tlsKeyManagersProvider(getTlsKeyManagersProvider(asyncConfig.tlsKeyManagersProvider()));
        TlsTrustManagersProvider tlsTrustManagerProvider = getTlsTrustManagersProvider(asyncConfig.tlsTrustManagersProvider());
        if (tlsTrustManagerProvider != null) {
            builder.tlsTrustManagersProvider(tlsTrustManagerProvider);
        }

        return builder;
    }

    /**
     * Configures the Netty transport of an extension, taking its event loop group from the groups shared by all clients.
     */
    @SuppressWarnings("rawtypes")
    public SdkAsyncHttpClient.Builder configureNettyAsync(String configName, AsyncHttpClientConfig asyncConfig,
            AmazonClientNettyEventLoopGroups eventLoopGroups) {
        NettyNioAsyncHttpClient.Builder builder = (NettyNioAsyncHttpClient.Builder) configureAsync(configName, asyncConfig);
        Optional<Boolean> override = asyncConfig.eventLoop().override();
        if (override.isPresent() && !override.get()) {
            log.warnf(
                    "The AWS SDK Client cannot reuse the Quarkus Netty Event Loops when using Quarkus 4/Netty 4.2 - Ignoring `quarkus.%s.async-client.event-loop.override`",
                    configName);
        }
        OptionalInt numberOfThreads = asyncConfig.eventLoop().numberOfThreads();
        if (numberOfThreads.isPresent() && numberOfThreads.getAsInt() <= 0) {
            throw new RuntimeConfigurationError(
                    String.format("quarkus.%s.async-client.event-loop.number-of-threads may not be negative or zero.",
                            configName));
        }
        builder.eventLoopGroup(eventLoopGroups.get(numberOfThreads, asyncConfig.eventLoop().threadNamePrefix()));

        return builder;
    }

    private void validateNettyClientConfig(String extension, AsyncHttpClientConfig config) {
        if (config.maxConcurrency() <= 0) {
            throw new RuntimeConfigurationError(
                    String.format("quarkus.%s.async-client.max-concurrency may not be negative or zero.", extension));
        }

        if (config.http2().maxStreams().isPresent() && config.http2().maxStreams().get() <= 0) {
            throw new RuntimeConfigurationError(
                    String.format("quarkus.%s.async-client.http2.max-streams may not be negative.", extension));
        }

        if (config.http2().initialWindowSize().isPresent() && config.http2().initialWindowSize().getAsInt() <= 0) {
            throw new RuntimeConfigurationError(
                    String.format("quarkus.%s.async-client.http2.initial-window-size may not be negative.", extension));
        }

        if (config.maxPendingConnectionAcquires() <= 0) {
            throw new RuntimeConfigurationError(
                    String.format("quarkus.%s.async-client.max-pending-connection-acquires may not be negative or zero.",
                            extension));
        }
        if (config.proxy().enabled()) {
            config.proxy().endpoint().ifPresent(uri -> validateProxyEndpoint(extension, uri, "async"));
        }

        validateTlsKeyManagersProvider(extension, config.tlsKeyManagersProvider(), "async");
        validateTlsTrustManagersProvider(extension, config.tlsTrustManagersProvider(), "async");
    }

    public SslProviderTypeNetty map(AsyncHttpClientConfig.SslProviderType sslProviderType) {
        switch (sslProviderType) {
            case JDK:
                return SslProviderTypeNetty.JDK;
            case OPENSSL:
                return SslProviderTypeNetty.OPENSSL;
            case OPENSSL_REFCNT:
                return SslProviderTypeNetty.OPENSSL_REFCNT;
            default:
                return SslProviderTypeNetty.JDK;
        }
    }

    public enum SslProviderTypeNetty {

        JDK {
            @Override
            SslProvider create() {
                return io.netty.handler.ssl.SslProvider.JDK;
            }
        },
        OPENSSL {
            @Override
            SslProvider create() {
                return io.netty.handler.ssl.SslProvider.OPENSSL;
            }
        },
        OPENSSL_REFCNT {
            @Override
            SslProvider create() {
                return io.netty.handler.ssl.SslProvider.OPENSSL_REFCNT;
            }
        };

        abstract SslProvider create();
    }
}
