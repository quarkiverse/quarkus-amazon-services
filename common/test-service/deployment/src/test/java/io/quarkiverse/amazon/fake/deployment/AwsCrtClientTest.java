package io.quarkiverse.amazon.fake.deployment;

import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.field;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientBuilder;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientName;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientOption;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.AWS_CRT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.runtime.AbstractAmazonClientTransportConfigurator;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.RuntimeConfigurationError;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig;
import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.common.MapBackedConfigSource;
import software.amazon.awssdk.core.SdkClient;
import software.amazon.awssdk.http.Protocol;
import software.amazon.awssdk.http.SdkHttpConfigurationOption;
import software.amazon.awssdk.services.fake.FakeAsyncClient;
import software.amazon.awssdk.services.fake.FakeClient;
import software.amazon.awssdk.utils.AttributeMap;

public class AwsCrtClientTest {

    @Inject
    FakeClient sync;

    @Inject
    FakeAsyncClient async;

    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .setForcedDependencies(SdkHttpClients.of(AWS_CRT))
            .withApplicationRoot((jar) -> jar.addClasses(SdkHttpClients.class, FakeClientInspector.class)
                    .addAsResource("crt-http-config.properties", "application.properties"))
            .overrideConfigKey("quarkus.fake-service.devservices.enabled", "false")
            .overrideConfigKey("quarkus.fake-service.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.fake-service.sync-client.type", "aws-crt")
            .overrideConfigKey("quarkus.fake-service.async-client.type", "aws-crt")
            .overrideConfigKey("quarkus.fake-service.sync-client.tls-key-managers-provider.type", "none")
            .setLogRecordPredicate(r -> r.getMessage().contains("ignores the configured"))
            .assertLogRecords(records -> assertTrue(records.isEmpty()));

    @Test
    public void test() {
        assertEquals("AwsCommonRuntime", httpClientName(sync));
        assertEquals("AwsCommonRuntime", httpClientName(async));
        for (SdkClient client : new SdkClient[] { sync, async }) {
            Object builder = httpClientBuilder(client);
            assertEquals(65536L, field(builder, "readBufferSize"));
            assertEquals(2, field(builder, "numEventLoopThreads"));
            assertEquals(false, field(builder, "postQuantumTlsEnabled"));
            assertEquals("SYSTEM_DEFAULT", field(builder, "minTlsVersion").toString());
            Object health = field(builder, "connectionHealthConfiguration");
            assertEquals(128L, field(health, "minimumThroughputInBps"));
            assertEquals(Duration.ofSeconds(9), field(health, "minimumThroughputTimeout"));
            Object proxy = field(builder, "proxyConfiguration");
            assertEquals("crt-user", field(proxy, "username"));
            assertEquals("crt-password", field(proxy, "password"));
            assertEquals(Set.of("localhost"), field(proxy, "nonProxyHosts"));
            assertEquals(false, field(proxy, "useSystemPropertyValues"));
            assertEquals(false, field(proxy, "useEnvironmentVariableValues"));
        }
        assertEquals(Duration.ofSeconds(7), httpClientOption(sync, SdkHttpConfigurationOption.TLS_NEGOTIATION_TIMEOUT));
        assertEquals(Duration.ofSeconds(6), httpClientOption(async, SdkHttpConfigurationOption.TLS_NEGOTIATION_TIMEOUT));
        assertEquals(Duration.ofSeconds(8), httpClientOption(async, SdkHttpConfigurationOption.CONNECTION_ACQUIRE_TIMEOUT));
        assertEquals(17, httpClientOption(async, SdkHttpConfigurationOption.MAX_CONNECTIONS));
        assertEquals(Duration.ofSeconds(11), httpClientOption(async, SdkHttpConfigurationOption.CONNECTION_MAX_IDLE_TIMEOUT));
        assertEquals(61, field(httpClientBuilder(async), "maxPendingConnectionAcquires"));
        assertNull(field(httpClientBuilder(async), "tcpKeepAliveConfiguration"));
        assertEquals(Protocol.HTTP1_1, httpClientOption(async, SdkHttpConfigurationOption.PROTOCOL));
    }

    @Test
    void crtSpecificOptionsRemainFallbacks() throws Exception {
        var config = transportConfig(AsyncHttpClientConfig.class, Map.of(
                "test.crt.max-concurrency", "23",
                "test.crt.connection-max-idle-time", "13s",
                "test.crt.connection-acquisition-timeout", "9s",
                "test.crt.tls-negotiation-timeout", "7s",
                "test.crt.tcp-keep-alive.enabled", "true"));
        var builder = crtConfigurator().configureAsync("test", config);
        var options = ((AttributeMap.Builder) field(builder, "standardOptions")).build();
        assertEquals(23, options.get(SdkHttpConfigurationOption.MAX_CONNECTIONS));
        assertEquals(Duration.ofSeconds(13), options.get(SdkHttpConfigurationOption.CONNECTION_MAX_IDLE_TIMEOUT));
        assertEquals(Duration.ofSeconds(9), options.get(SdkHttpConfigurationOption.CONNECTION_ACQUIRE_TIMEOUT));
        assertEquals(Duration.ofSeconds(7), options.get(SdkHttpConfigurationOption.TLS_NEGOTIATION_TIMEOUT));
        assertNotNull(field(builder, "tcpKeepAliveConfiguration"));
        assertNull(field(builder, "maxPendingConnectionAcquires"));
    }

    @Test
    void connectionHealthTimeoutMatchesNativeBoundary() throws Exception {
        var configurator = crtConfigurator();
        for (String timeout : new String[] { "1ms", "1s", "1999ms" }) {
            var syncError = assertThrows(RuntimeConfigurationError.class,
                    () -> configurator.configureSync("test", healthConfig(SyncHttpClientConfig.class, timeout)));
            var asyncError = assertThrows(RuntimeConfigurationError.class,
                    () -> configurator.configureAsync("test", healthConfig(AsyncHttpClientConfig.class, timeout)));
            assertTrue(syncError.getMessage().contains("minimum-throughput-timeout of at least 2 seconds"));
            assertTrue(asyncError.getMessage().contains("minimum-throughput-timeout of at least 2 seconds"));
        }
        for (String timeout : new String[] { "2s", "2500ms" }) {
            try (var syncHttp = configurator.configureSync("test", healthConfig(SyncHttpClientConfig.class, timeout))
                    .build();
                    var asyncHttp = configurator.configureAsync("test", healthConfig(AsyncHttpClientConfig.class, timeout))
                            .build()) {
                assertEquals("AwsCommonRuntime", syncHttp.clientName());
                assertEquals("AwsCommonRuntime", asyncHttp.clientName());
            }
        }
    }

    private <T> T healthConfig(Class<T> type, String timeout) {
        return transportConfig(type, Map.of(
                "test.crt.num-event-loop-threads", "2",
                "test.crt.connection-health-configuration.minimum-throughput-in-bps", "128",
                "test.crt.connection-health-configuration.minimum-throughput-timeout", timeout));
    }

    private static <T> T transportConfig(Class<T> type, Map<String, String> properties) {
        return new SmallRyeConfigBuilder().withMapping(type, "test")
                .withSources(new MapBackedConfigSource("test", properties) {
                }).build().getConfigMapping(type, "test");
    }

    private static AbstractAmazonClientTransportConfigurator crtConfigurator() throws ReflectiveOperationException {
        // The conditional CRT configurator is available at runtime, not on this test module's compile classpath.
        return Class.forName("io.quarkiverse.amazon.common.runtime.AmazonClientAwsCrtTransportConfigurator")
                .asSubclass(AbstractAmazonClientTransportConfigurator.class).getConstructor().newInstance();
    }
}
