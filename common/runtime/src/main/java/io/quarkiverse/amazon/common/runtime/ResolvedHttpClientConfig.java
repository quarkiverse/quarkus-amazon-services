package io.quarkiverse.amazon.common.runtime;

import java.net.InetAddress;
import java.time.Duration;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;

import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig.Advanced;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig.Http2Config;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig.NettyProxyConfiguration;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig.SdkEventLoopGroupConfig;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig.SslProviderType;
import io.quarkiverse.amazon.common.runtime.CrtHttpClientConfig.ConnectionHealthConfiguration;
import io.quarkiverse.amazon.common.runtime.CrtHttpClientConfig.TcpKeepAliveConfiguration;
import io.quarkiverse.amazon.common.runtime.CrtHttpClientConfig.TlsVersion;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig.ApacheHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig.UrlConnectionHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig.UrlConnectionProxyConfiguration;
import software.amazon.awssdk.http.Protocol;
import software.amazon.awssdk.http.ProtocolNegotiation;

/**
 * Transport settings of a service resolved over the shared {@code quarkus.aws} ones: {@code service > aws > default}.
 * <p>
 * Each setting falls back on its own, except proxy and TLS manager groups: like credentials, they are selected as a
 * whole from the first level configuring any of their settings, so endpoints and secrets are never mixed.
 */
public final class ResolvedHttpClientConfig {
    private ResolvedHttpClientConfig() {
    }

    private static boolean any(Optional<?>... values) {
        return Stream.of(values).anyMatch(Optional::isPresent);
    }

    private static OptionalInt or(OptionalInt service, OptionalInt global) {
        return service.isPresent() ? service : global;
    }

    public static SyncHttpClientConfig sync(SyncHttpClientConfig service, SyncHttpClientConfig global) {
        return new SyncHttpClientConfig() {
            @Override
            public Optional<Duration> configuredConnectionTimeout() {
                return service.configuredConnectionTimeout().or(global::configuredConnectionTimeout);
            }

            @Override
            public Optional<Duration> configuredSocketTimeout() {
                return service.configuredSocketTimeout().or(global::configuredSocketTimeout);
            }

            @Override
            public TlsKeyManagersProviderConfig tlsKeyManagersProvider() {
                return keyManagers(service.tlsKeyManagersProvider(), global.tlsKeyManagersProvider());
            }

            @Override
            public TlsTrustManagersProviderConfig tlsTrustManagersProvider() {
                return trustManagers(service.tlsTrustManagersProvider(), global.tlsTrustManagersProvider());
            }

            @Override
            public ApacheHttpClientConfig apache() {
                return ResolvedHttpClientConfig.apache(service.apache(), global.apache());
            }

            @Override
            public CrtHttpClientConfig crt() {
                return ResolvedHttpClientConfig.crt(service.crt(), global.crt());
            }

            @Override
            public UrlConnectionHttpClientConfig urlConnection() {
                UrlConnectionProxyConfiguration proxy = configured(service.urlConnection().proxy())
                        ? service.urlConnection().proxy()
                        : global.urlConnection().proxy();
                return () -> proxy;
            }
        };
    }

    public static AsyncHttpClientConfig async(AsyncHttpClientConfig service, AsyncHttpClientConfig global) {
        return new AsyncHttpClientConfig() {
            @Override
            public Optional<Integer> configuredMaxConcurrency() {
                return service.configuredMaxConcurrency().or(global::configuredMaxConcurrency);
            }

            @Override
            public Optional<Integer> configuredMaxPendingConnectionAcquires() {
                return service.configuredMaxPendingConnectionAcquires().or(global::configuredMaxPendingConnectionAcquires);
            }

            @Override
            public Optional<Duration> configuredReadTimeout() {
                return service.configuredReadTimeout().or(global::configuredReadTimeout);
            }

            @Override
            public Optional<Duration> configuredWriteTimeout() {
                return service.configuredWriteTimeout().or(global::configuredWriteTimeout);
            }

            @Override
            public Optional<Duration> configuredConnectionTimeout() {
                return service.configuredConnectionTimeout().or(global::configuredConnectionTimeout);
            }

            @Override
            public Optional<Duration> configuredConnectionAcquisitionTimeout() {
                return service.configuredConnectionAcquisitionTimeout().or(global::configuredConnectionAcquisitionTimeout);
            }

            @Override
            public Optional<Duration> connectionTimeToLive() {
                return service.connectionTimeToLive().or(global::connectionTimeToLive);
            }

            @Override
            public Optional<Duration> configuredConnectionMaxIdleTime() {
                return service.configuredConnectionMaxIdleTime().or(global::configuredConnectionMaxIdleTime);
            }

            @Override
            public Optional<Boolean> configuredUseIdleConnectionReaper() {
                return service.configuredUseIdleConnectionReaper().or(global::configuredUseIdleConnectionReaper);
            }

            @Override
            public Optional<Boolean> configuredTcpKeepAlive() {
                return service.configuredTcpKeepAlive().or(global::configuredTcpKeepAlive);
            }

            @Override
            public AsyncCrtHttpClientConfig crt() {
                return ResolvedHttpClientConfig.crt(service.crt(), global.crt());
            }

            @Override
            public Optional<Protocol> configuredProtocol() {
                return service.configuredProtocol().or(global::configuredProtocol);
            }

            @Override
            public Optional<ProtocolNegotiation> protocolNegotiation() {
                return service.protocolNegotiation().or(global::protocolNegotiation);
            }

            @Override
            public Optional<Duration> tlsNegotiationTimeout() {
                return service.tlsNegotiationTimeout().or(global::tlsNegotiationTimeout);
            }

            @Override
            public Optional<Boolean> useNonBlockingDnsResolver() {
                return service.useNonBlockingDnsResolver().or(global::useNonBlockingDnsResolver);
            }

            @Override
            public Optional<SslProviderType> sslProvider() {
                return service.sslProvider().or(global::sslProvider);
            }

            @Override
            public Http2Config http2() {
                Http2Config s = service.http2();
                Http2Config g = global.http2();
                return new Http2Config() {
                    @Override
                    public Optional<Long> maxStreams() {
                        return s.maxStreams().or(g::maxStreams);
                    }

                    @Override
                    public OptionalInt initialWindowSize() {
                        return or(s.initialWindowSize(), g.initialWindowSize());
                    }

                    @Override
                    public Optional<Duration> healthCheckPingPeriod() {
                        return s.healthCheckPingPeriod().or(g::healthCheckPingPeriod);
                    }
                };
            }

            @Override
            public NettyProxyConfiguration proxy() {
                NettyProxyConfiguration s = service.proxy();
                return any(s.configuredEnabled(), s.endpoint(), s.username(), s.password(), s.proxyAuthScheme(), s.scheme(),
                        s.useSystemPropertyValues(), s.useEnvironmentVariableValues(), s.nonProxyHosts()) ? s : global.proxy();
            }

            @Override
            public TlsKeyManagersProviderConfig tlsKeyManagersProvider() {
                return keyManagers(service.tlsKeyManagersProvider(), global.tlsKeyManagersProvider());
            }

            @Override
            public TlsTrustManagersProviderConfig tlsTrustManagersProvider() {
                return trustManagers(service.tlsTrustManagersProvider(), global.tlsTrustManagersProvider());
            }

            @Override
            public SdkEventLoopGroupConfig eventLoop() {
                SdkEventLoopGroupConfig s = service.eventLoop();
                SdkEventLoopGroupConfig g = global.eventLoop();
                return new SdkEventLoopGroupConfig() {
                    @Override
                    public Optional<Boolean> override() {
                        return s.override().or(g::override);
                    }

                    @Override
                    public OptionalInt numberOfThreads() {
                        return or(s.numberOfThreads(), g.numberOfThreads());
                    }

                    @Override
                    public Optional<String> threadNamePrefix() {
                        return s.threadNamePrefix().or(g::threadNamePrefix);
                    }
                };
            }

            @Override
            public Advanced advanced() {
                Advanced s = service.advanced();
                Advanced g = global.advanced();
                return new Advanced() {
                    @Override
                    public Optional<Boolean> configuredUseFutureCompletionThreadPool() {
                        return s.configuredUseFutureCompletionThreadPool().or(g::configuredUseFutureCompletionThreadPool);
                    }

                    @Override
                    public Optional<Boolean> configuredVertxContextPropagation() {
                        return s.configuredVertxContextPropagation().or(g::configuredVertxContextPropagation);
                    }
                };
            }
        };
    }

    private static ApacheHttpClientConfig apache(ApacheHttpClientConfig service, ApacheHttpClientConfig global) {
        return new ApacheHttpClientConfig() {
            @Override
            public Optional<InetAddress> localAddress() {
                return service.localAddress().or(global::localAddress);
            }

            @Override
            public Optional<Duration> configuredConnectionAcquisitionTimeout() {
                return service.configuredConnectionAcquisitionTimeout().or(global::configuredConnectionAcquisitionTimeout);
            }

            @Override
            public Optional<Duration> configuredConnectionMaxIdleTime() {
                return service.configuredConnectionMaxIdleTime().or(global::configuredConnectionMaxIdleTime);
            }

            @Override
            public Optional<Duration> connectionTimeToLive() {
                return service.connectionTimeToLive().or(global::connectionTimeToLive);
            }

            @Override
            public Optional<Integer> configuredMaxConnections() {
                return service.configuredMaxConnections().or(global::configuredMaxConnections);
            }

            @Override
            public Optional<Boolean> configuredExpectContinueEnabled() {
                return service.configuredExpectContinueEnabled().or(global::configuredExpectContinueEnabled);
            }

            @Override
            public Optional<Boolean> configuredUseIdleConnectionReaper() {
                return service.configuredUseIdleConnectionReaper().or(global::configuredUseIdleConnectionReaper);
            }

            @Override
            public Optional<Boolean> configuredTcpKeepAlive() {
                return service.configuredTcpKeepAlive().or(global::configuredTcpKeepAlive);
            }

            @Override
            public HttpClientProxyConfiguration proxy() {
                HttpClientProxyConfiguration s = service.proxy();
                return any(s.configuredEnabled(), s.endpoint(), s.scheme(), s.useSystemPropertyValues(),
                        s.useEnvironmentVariableValues(), s.username(), s.password(), s.ntlmDomain(), s.ntlmWorkstation(),
                        s.preemptiveBasicAuthenticationEnabled(), s.nonProxyHosts()) ? s : global.proxy();
            }
        };
    }

    // The async type only adds deprecations, so it serves both transports.
    @SuppressWarnings("removal")
    private static AsyncCrtHttpClientConfig crt(CrtHttpClientConfig service, CrtHttpClientConfig global) {
        return new AsyncCrtHttpClientConfig() {
            @Override
            public Optional<Duration> connectionMaxIdleTime() {
                return service.connectionMaxIdleTime().or(global::connectionMaxIdleTime);
            }

            @Override
            public Optional<Integer> maxConcurrency() {
                return service.maxConcurrency().or(global::maxConcurrency);
            }

            @Override
            public Optional<Duration> connectionAcquisitionTimeout() {
                return service.connectionAcquisitionTimeout().or(global::connectionAcquisitionTimeout);
            }

            @Override
            public Optional<Long> readBufferSizeInBytes() {
                return service.readBufferSizeInBytes().or(global::readBufferSizeInBytes);
            }

            @Override
            public Optional<Integer> numEventLoopThreads() {
                return service.numEventLoopThreads().or(global::numEventLoopThreads);
            }

            @Override
            public Optional<Duration> tlsNegotiationTimeout() {
                return service.tlsNegotiationTimeout().or(global::tlsNegotiationTimeout);
            }

            @Override
            public Optional<Boolean> postQuantumTlsEnabled() {
                return service.postQuantumTlsEnabled().or(global::postQuantumTlsEnabled);
            }

            @Override
            public Optional<TlsVersion> minTlsVersion() {
                return service.minTlsVersion().or(global::minTlsVersion);
            }

            @Override
            public ConnectionHealthConfiguration connectionHealthConfiguration() {
                ConnectionHealthConfiguration s = service.connectionHealthConfiguration();
                ConnectionHealthConfiguration g = global.connectionHealthConfiguration();
                return new ConnectionHealthConfiguration() {
                    @Override
                    public Optional<Long> minimumThroughputInBps() {
                        return s.minimumThroughputInBps().or(g::minimumThroughputInBps);
                    }

                    @Override
                    public Optional<Duration> minimumThroughputTimeout() {
                        return s.minimumThroughputTimeout().or(g::minimumThroughputTimeout);
                    }
                };
            }

            @Override
            public HttpClientProxyConfiguration proxy() {
                HttpClientProxyConfiguration s = service.proxy();
                return any(s.configuredEnabled(), s.endpoint(), s.username(), s.password(), s.nonProxyHosts(), s.scheme(),
                        s.useSystemPropertyValues(), s.useEnvironmentVariableValues()) ? s : global.proxy();
            }

            @Override
            public AsyncTcpKeepAliveConfiguration tcpKeepAlive() {
                TcpKeepAliveConfiguration s = service.tcpKeepAlive();
                TcpKeepAliveConfiguration g = global.tcpKeepAlive();
                return new AsyncTcpKeepAliveConfiguration() {
                    @Override
                    public Optional<Boolean> configuredEnabled() {
                        return s.configuredEnabled().or(g::configuredEnabled);
                    }

                    @Override
                    public Optional<Duration> configuredKeepAliveInterval() {
                        return s.configuredKeepAliveInterval().or(g::configuredKeepAliveInterval);
                    }

                    @Override
                    public Optional<Duration> configuredKeepAliveTimeout() {
                        return s.configuredKeepAliveTimeout().or(g::configuredKeepAliveTimeout);
                    }

                    @Override
                    public Optional<Integer> configuredKeepAliveProbes() {
                        return s.configuredKeepAliveProbes().or(g::configuredKeepAliveProbes);
                    }
                };
            }
        };
    }

    private static boolean configured(UrlConnectionProxyConfiguration proxy) {
        return any(proxy.configuredEnabled(), proxy.endpoint(), proxy.username(), proxy.password(), proxy.nonProxyHosts(),
                proxy.scheme(), proxy.useSystemPropertyValues(), proxy.useEnvironmentVariableValues());
    }

    private static boolean configured(FileStoreTlsManagersProviderConfig store) {
        return any(store.path(), store.type(), store.password());
    }

    private static TlsKeyManagersProviderConfig keyManagers(TlsKeyManagersProviderConfig service,
            TlsKeyManagersProviderConfig global) {
        return service.configuredType().isPresent() || configured(service.fileStore()) ? service : global;
    }

    private static TlsTrustManagersProviderConfig trustManagers(TlsTrustManagersProviderConfig service,
            TlsTrustManagersProviderConfig global) {
        return service.configuredType().isPresent() || configured(service.fileStore()) ? service : global;
    }
}
