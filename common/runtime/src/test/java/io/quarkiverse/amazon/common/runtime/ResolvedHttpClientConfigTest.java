package io.quarkiverse.amazon.common.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.common.MapBackedConfigSource;

/** Transport settings resolve service > aws > default, with proxy and TLS manager groups selected as a whole. */
class ResolvedHttpClientConfigTest {
    @ConfigMapping(prefix = "quarkus.test-service")
    interface ServiceTransportConfig {
        SyncHttpClientConfig syncClient();

        AsyncHttpClientConfig asyncClient();
    }

    @Test
    void settingsFallBackOneByOne() {
        var config = config(Map.of(
                "quarkus.aws.sync-client.connection-timeout", "3s",
                "quarkus.aws.sync-client.apache.max-connections", "20",
                "quarkus.test-service.sync-client.connection-timeout", "4s",
                "quarkus.test-service.sync-client.socket-timeout", "5s",
                "quarkus.aws.async-client.advanced.vertx-context-propagation", "false"));
        var sync = sync(config);
        assertEquals(Duration.ofSeconds(4), sync.connectionTimeout());
        assertEquals(Duration.ofSeconds(5), sync.socketTimeout());
        assertEquals(20, sync.apache().maxConnections());
        assertEquals(Duration.ofSeconds(10), sync.apache().connectionAcquisitionTimeout());
        var async = async(config);
        assertFalse(async.advanced().vertxContextPropagation());
        assertTrue(async.advanced().useFutureCompletionThreadPool());
        assertEquals(50, async.maxConcurrency());
    }

    @Test
    void proxyIsSelectedAsAGroup() {
        var config = config(Map.of(
                "quarkus.aws.sync-client.apache.proxy.enabled", "true",
                "quarkus.aws.sync-client.apache.proxy.endpoint", "http://global-proxy:3128",
                "quarkus.aws.sync-client.apache.proxy.username", "global-user",
                "quarkus.aws.async-client.proxy.enabled", "true",
                "quarkus.aws.async-client.proxy.endpoint", "http://global-proxy:3128",
                "quarkus.test-service.sync-client.apache.proxy.endpoint", "http://service-proxy:3128"));
        var proxy = sync(config).apache().proxy();
        assertEquals(URI.create("http://service-proxy:3128"), proxy.endpoint().orElseThrow());
        assertFalse(proxy.enabled());
        assertTrue(proxy.username().isEmpty());
        var asyncProxy = async(config).proxy();
        assertTrue(asyncProxy.enabled());
        assertEquals(URI.create("http://global-proxy:3128"), asyncProxy.endpoint().orElseThrow());
    }

    @Test
    void tlsManagersAreSelectedAsAGroup() {
        var config = config(Map.of(
                "quarkus.aws.sync-client.tls-trust-managers-provider.type", "file-store",
                "quarkus.aws.sync-client.tls-trust-managers-provider.file-store.path", "/global/trust.p12",
                "quarkus.test-service.async-client.tls-trust-managers-provider.type", "trust-all"));
        var syncTrust = sync(config).tlsTrustManagersProvider();
        assertEquals(TlsTrustManagersProviderType.FILE_STORE, syncTrust.type());
        assertEquals("/global/trust.p12", syncTrust.fileStore().path().orElseThrow().toString());
        var asyncTrust = async(config).tlsTrustManagersProvider();
        assertEquals(TlsTrustManagersProviderType.TRUST_ALL, asyncTrust.type());
        assertTrue(asyncTrust.fileStore().path().isEmpty());
    }

    private static SyncHttpClientConfig sync(SmallRyeConfig config) {
        return ResolvedHttpClientConfig.sync(config.getConfigMapping(ServiceTransportConfig.class).syncClient(),
                config.getConfigMapping(AmazonSdkConfig.class).syncClient());
    }

    private static AsyncHttpClientConfig async(SmallRyeConfig config) {
        return ResolvedHttpClientConfig.async(config.getConfigMapping(ServiceTransportConfig.class).asyncClient(),
                config.getConfigMapping(AmazonSdkConfig.class).asyncClient());
    }

    private static SmallRyeConfig config(Map<String, String> properties) {
        return new SmallRyeConfigBuilder().addDefaultInterceptors().withMapping(ServiceTransportConfig.class)
                .withMapping(AmazonSdkConfig.class).withSources(new MapBackedConfigSource("test", properties) {
                }).build();
    }
}
