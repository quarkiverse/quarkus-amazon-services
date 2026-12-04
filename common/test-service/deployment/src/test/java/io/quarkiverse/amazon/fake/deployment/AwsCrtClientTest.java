package io.quarkiverse.amazon.fake.deployment;

import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.field;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientBuilder;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientName;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientOption;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.AWS_CRT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.runtime.AbstractAmazonClientTransportRecorder;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.RuntimeConfigurationError;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig;
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.common.MapBackedConfigSource;
import software.amazon.awssdk.core.SdkClient;
import software.amazon.awssdk.http.Protocol;
import software.amazon.awssdk.http.SdkHttpConfigurationOption;
import software.amazon.awssdk.services.fake.FakeAsyncClient;
import software.amazon.awssdk.services.fake.FakeClient;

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
            .overrideConfigKey("quarkus.fake-service.async-client.type", "aws-crt");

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
        assertEquals(Duration.ofSeconds(7), httpClientOption(async, SdkHttpConfigurationOption.TLS_NEGOTIATION_TIMEOUT));
        assertEquals(23, httpClientOption(async, SdkHttpConfigurationOption.MAX_CONNECTIONS));
        assertEquals(Duration.ofSeconds(13), httpClientOption(async, SdkHttpConfigurationOption.CONNECTION_MAX_IDLE_TIMEOUT));
        assertEquals(Protocol.HTTP1_1, httpClientOption(async, SdkHttpConfigurationOption.PROTOCOL));
    }

    @Test
    void connectionHealthTimeoutMatchesNativeBoundary() throws Exception {
        // The conditional CRT recorder is available at runtime, not on this test module's compile classpath.
        var recorder = Class.forName("io.quarkiverse.amazon.common.runtime.AmazonClientAwsCrtTransportRecorder")
                .asSubclass(AbstractAmazonClientTransportRecorder.class).getConstructor().newInstance();
        for (String timeout : new String[] { "1ms", "1s", "1999ms" }) {
            var syncError = assertThrows(RuntimeConfigurationError.class,
                    () -> recorder.configureSync("test", healthConfig(SyncHttpClientConfig.class, timeout)));
            var asyncError = assertThrows(RuntimeConfigurationError.class,
                    () -> recorder.configureAsync("test", healthConfig(AsyncHttpClientConfig.class, timeout)));
            assertTrue(syncError.getMessage().contains("minimum-throughput-timeout of at least 2 seconds"));
            assertTrue(asyncError.getMessage().contains("minimum-throughput-timeout of at least 2 seconds"));
        }
        for (String timeout : new String[] { "2s", "2500ms" }) {
            try (var syncHttp = recorder.configureSync("test", healthConfig(SyncHttpClientConfig.class, timeout))
                    .getValue().build();
                    var asyncHttp = recorder.configureAsync("test", healthConfig(AsyncHttpClientConfig.class, timeout))
                            .getValue().build()) {
                assertEquals("AwsCommonRuntime", syncHttp.clientName());
                assertEquals("AwsCommonRuntime", asyncHttp.clientName());
            }
        }
    }

    private <T> RuntimeValue<T> healthConfig(Class<T> type, String timeout) {
        return new RuntimeValue<>(new SmallRyeConfigBuilder().withMapping(type, "test")
                .withSources(new MapBackedConfigSource("test", Map.of(
                        "test.crt.num-event-loop-threads", "2",
                        "test.crt.connection-health-configuration.minimum-throughput-in-bps", "128",
                        "test.crt.connection-health-configuration.minimum-throughput-timeout", timeout)) {
                }).build().getConfigMapping(type, "test"));
    }
}
