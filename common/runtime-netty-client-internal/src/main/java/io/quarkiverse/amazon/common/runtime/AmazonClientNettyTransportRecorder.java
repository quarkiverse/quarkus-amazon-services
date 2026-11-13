package io.quarkiverse.amazon.common.runtime;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;

import org.jboss.logging.Logger;

import io.netty.channel.EventLoopGroup;
import io.netty.handler.ssl.SslProvider;
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.runtime.ShutdownContext;
import io.quarkus.runtime.annotations.Recorder;
import software.amazon.awssdk.http.TlsTrustManagersProvider;
import software.amazon.awssdk.http.async.SdkAsyncHttpClient;
import software.amazon.awssdk.http.nio.netty.Http2Configuration;
import software.amazon.awssdk.http.nio.netty.NettyNioAsyncHttpClient;
import software.amazon.awssdk.http.nio.netty.SdkEventLoopGroup;
import software.amazon.awssdk.utils.ThreadFactoryBuilder;

@Recorder
public class AmazonClientNettyTransportRecorder extends AbstractAmazonClientTransportRecorder {

    private static final Logger log = Logger.getLogger(AmazonClientNettyTransportRecorder.class);

    // one recorder instance per application start, so dev-mode restarts never see groups closed at the previous shutdown
    private final Map<EventLoopKey, SdkEventLoopGroup> sharedEventLoopGroups = new HashMap<>();

    private record EventLoopKey(OptionalInt numberOfThreads, Optional<String> threadNamePrefix) {
    }

    @SuppressWarnings("rawtypes")
    @Override
    public RuntimeValue<SdkAsyncHttpClient.Builder> configureAsync(String clientName,
            RuntimeValue<AsyncHttpClientConfig> asyncConfigRuntime) {
        NettyNioAsyncHttpClient.Builder builder = NettyNioAsyncHttpClient.builder();
        AsyncHttpClientConfig asyncConfig = asyncConfigRuntime.getValue();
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

        return new RuntimeValue<>(builder);
    }

    public RuntimeValue<SdkAsyncHttpClient.Builder> configureNettyAsync(RuntimeValue<SdkAsyncHttpClient.Builder> builderRuntime,
            String configName,
            Supplier<EventLoopGroup> eventLoopSupplier, RuntimeValue<AsyncHttpClientConfig> asyncConfigRuntime,
            boolean isNetty42, ShutdownContext shutdownContext) {
        AsyncHttpClientConfig asyncConfig = asyncConfigRuntime.getValue();
        NettyNioAsyncHttpClient.Builder builder = (NettyNioAsyncHttpClient.Builder) builderRuntime.getValue();
        Optional<Boolean> override = asyncConfig.eventLoop().override();
        if (override.orElse(false) || isNetty42) {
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
            Optional<String> threadNamePrefix = asyncConfig.eventLoop().threadNamePrefix();
            // Clients with the same event loop settings share one group instead of each spawning its own pool.
            // The SDK does not close a group passed via eventLoopGroup(), so we close it at shutdown.
            SdkEventLoopGroup eventLoopGroup = sharedEventLoopGroups.computeIfAbsent(
                    new EventLoopKey(numberOfThreads, threadNamePrefix), key -> {
                        SdkEventLoopGroup.Builder eventLoopBuilder = SdkEventLoopGroup.builder();
                        numberOfThreads.ifPresent(eventLoopBuilder::numberOfThreads);
                        threadNamePrefix.ifPresent(prefix -> eventLoopBuilder.threadFactory(
                                new ThreadFactoryBuilder().threadNamePrefix(prefix).build()));
                        SdkEventLoopGroup group = eventLoopBuilder.build();
                        // last task: runs after the clients have been closed
                        shutdownContext.addLastShutdownTask(() -> group.eventLoopGroup().shutdownGracefully());
                        return group;
                    });
            builder.eventLoopGroup(eventLoopGroup);
        } else {
            var eventLoopGroup = SdkEventLoopGroup.create(eventLoopSupplier.get());
            builder.eventLoopGroup(eventLoopGroup);
        }

        return new RuntimeValue<>(builder);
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
