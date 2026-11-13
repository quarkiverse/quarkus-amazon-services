package io.quarkiverse.amazon.fake.deployment;

import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.field;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientBuilder;
import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientOption;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.NETTY;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.URL_CONNECTION;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.Set;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.core.SdkClient;
import software.amazon.awssdk.http.ProtocolNegotiation;
import software.amazon.awssdk.http.ProxyAuthScheme;
import software.amazon.awssdk.http.SdkHttpConfigurationOption;
import software.amazon.awssdk.services.fake.FakeAsyncClient;
import software.amazon.awssdk.services.fake.FakeClient;

class UrlConnectionAndNettyOptionsTest {
    @Inject
    FakeClient sync;

    @Inject
    FakeAsyncClient async;

    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .setForcedDependencies(SdkHttpClients.of(URL_CONNECTION, NETTY))
            .withApplicationRoot(jar -> jar.addClasses(SdkHttpClients.class, FakeClientInspector.class)
                    .addAsResource("urlconnection-netty-http-config.properties", "application.properties"));

    @Test
    void transportOptionsReachSdkBuilders() {
        for (SdkClient client : new SdkClient[] { sync, async }) {
            Object proxy = field(httpClientBuilder(client), "proxyConfiguration");
            assertEquals("proxy-user", field(proxy, "username"));
            assertEquals("proxy-password", field(proxy, "password"));
            assertEquals("https", field(proxy, "scheme"));
            assertEquals(Set.of("localhost"), field(proxy, "nonProxyHosts"));
            assertEquals(false, field(proxy, "useSystemPropertyValues"));
            assertEquals(false, field(proxy, "useEnvironmentVariablesValues"));
        }
        Object builder = httpClientBuilder(async);
        assertEquals(ProtocolNegotiation.ALPN, field(builder, "protocolNegotiation"));
        assertEquals(true, field(builder, "useNonBlockingDnsResolver"));
        assertEquals(ProxyAuthScheme.BASIC, field(field(builder, "proxyConfiguration"), "proxyAuthScheme"));
        assertEquals(Duration.ofSeconds(7), httpClientOption(async, SdkHttpConfigurationOption.TLS_NEGOTIATION_TIMEOUT));
        // No other HTTP/2 option is present: a ping-only configuration must still be installed.
        assertEquals(Duration.ofSeconds(19), field(field(builder, "http2Configuration"), "healthCheckPingPeriod"));
    }
}
