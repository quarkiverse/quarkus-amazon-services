package io.quarkiverse.amazon.fake.deployment;

import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.field;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientBuilder;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientName;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.APACHE5;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.NETTY;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.InetAddress;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.fake.FakeAsyncClient;
import software.amazon.awssdk.services.fake.FakeClient;

public class Apache5ClientTest {

    @Inject
    FakeClient sync;

    @Inject
    FakeAsyncClient async;

    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .setForcedDependencies(SdkHttpClients.of(APACHE5, NETTY))
            .withApplicationRoot((jar) -> jar.addClasses(SdkHttpClients.class, FakeClientInspector.class))
            .overrideConfigKey("quarkus.fake-service.devservices.enabled", "false")
            .overrideConfigKey("quarkus.fake-service.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.fake-service.sync-client.type", "apache5")
            .overrideConfigKey("quarkus.fake-service.sync-client.apache.max-connections", "10")
            .overrideConfigKey("quarkus.fake-service.sync-client.apache.proxy.enabled", "true")
            .overrideConfigKey("quarkus.fake-service.sync-client.apache.local-address", "127.0.0.1")
            .overrideConfigKey("quarkus.fake-service.sync-client.apache.proxy.scheme", "https")
            .overrideConfigKey("quarkus.fake-service.sync-client.apache.proxy.use-system-property-values", "false")
            .overrideConfigKey("quarkus.fake-service.sync-client.apache.proxy.use-environment-variable-values", "false");

    @Test
    public void test() throws Exception {
        assertEquals("Apache5", httpClientName(sync));
        // netty is the default async client
        assertEquals("NettyNio", httpClientName(async));
        assertEquals(InetAddress.getByName("127.0.0.1"), field(httpClientBuilder(sync), "localAddress"));
        Object proxy = field(httpClientBuilder(sync), "proxyConfiguration");
        assertEquals("https", field(proxy, "scheme"));
        assertEquals(false, field(proxy, "useSystemPropertyValues"));
        assertEquals(false, field(proxy, "useEnvironmentVariablesValues"));
    }
}
