package io.quarkiverse.amazon.fake.deployment;

import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.field;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientBuilder;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientName;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientOption;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.APACHE;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.AWS_CRT;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.InetAddress;
import java.time.Duration;
import java.util.Set;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.http.SdkHttpConfigurationOption;
import software.amazon.awssdk.services.fake.FakeAsyncClient;
import software.amazon.awssdk.services.fake.FakeClient;

public class ApacheAndAwsCrtClientTest {

    @Inject
    FakeClient sync;

    @Inject
    FakeAsyncClient async;

    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .setForcedDependencies(SdkHttpClients.of(APACHE, AWS_CRT))
            .withApplicationRoot((jar) -> jar
                    .addClasses(SdkHttpClients.class, FakeClientInspector.class)
                    .addAsResource("apache-awscrt-full-config.properties", "application.properties"));

    @Test
    public void test() throws Exception {
        assertEquals("Apache", httpClientName(sync));
        assertEquals("AwsCommonRuntime", httpClientName(async));
        assertEquals(InetAddress.getByName("127.0.0.1"), field(httpClientBuilder(sync), "localAddress"));
        Object apacheProxy = field(httpClientBuilder(sync), "proxyConfiguration");
        assertEquals("http", field(apacheProxy, "scheme"));
        assertEquals(false, field(apacheProxy, "useSystemPropertyValues"));
        assertEquals(false, field(apacheProxy, "useEnvironmentVariablesValues"));
        Object crtProxy = field(httpClientBuilder(async), "proxyConfiguration");
        assertEquals("shared-user", field(crtProxy, "username"));
        assertEquals("shared-password", field(crtProxy, "password"));
        assertEquals(Set.of("localhost"), field(crtProxy, "nonProxyHosts"));
        assertEquals(false, field(crtProxy, "useSystemPropertyValues"));
        assertEquals(false, field(crtProxy, "useEnvironmentVariableValues"));
        assertEquals(10, httpClientOption(async, SdkHttpConfigurationOption.MAX_CONNECTIONS));
        assertEquals(Duration.ofMillis(10), httpClientOption(async, SdkHttpConfigurationOption.CONNECTION_MAX_IDLE_TIMEOUT));
    }
}
